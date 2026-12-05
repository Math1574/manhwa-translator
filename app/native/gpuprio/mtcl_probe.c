/*
 * Sonde de la priorité du GPU (bibliothèque JNI « libmtclprobe.so ») : met en place le calque OpenCL (mtcl_shim.c) avant que le moteur de traduction ne charge OpenCL,
 * et seulement si tout se passe exactement comme prévu ; sinon elle le retire et rien ne change (le moteur charge le vrai pilote, comme avant).
 *
 * Contrôles, dans l'ordre : le calque se charge (avec le vrai pilote comme dépendance) ; « libOpenCL.so », demandé comme le fera l'accélérateur, désigne bien le calque ;
 * chaque fonction OpenCL que l'accélérateur va chercher (liste relevée dans LiteRT-LM 0.19.1) est trouvée à la même adresse que dans le vrai pilote, ou absente des deux,
 * sauf les trois fonctions de création du calque, qui doivent exister dans le pilote ; le calque retrouve ces trois fonctions.
 */
#include <dlfcn.h>
#ifndef MTCL_NO_JNI
#include <jni.h>
#endif
#include <stdio.h>
#include <string.h>

#ifndef MTCL_REAL
#error "MTCL_REAL : chemin du vrai pilote OpenCL"
#endif

static void* g_shim; /* calque gardé chargé pour toute la vie du processus, une fois en place */

static const char* const NAMES[] = {
    "clBuildProgram", "clCommandNDRangeKernelKHR", "clCompileProgram", "clCreateBuffer", "clCreateBufferWithProperties", "clCreateCommandBufferKHR",
    "clCreateCommandQueue", "clCreateCommandQueueWithProperties", "clCreateContext", "clCreateContextFromType", "clCreateEventFromEGLSyncKHR",
    "clCreateFromEGLImageKHR", "clCreateFromGLBuffer", "clCreateFromGLTexture", "clCreateImage", "clCreateImage2D", "clCreateImage3D",
    "clCreateImageWithProperties", "clCreateKernel", "clCreateKernelsInProgram", "clCreatePipe", "clCreateProgramWithBinary",
    "clCreateProgramWithBuiltInKernels", "clCreateProgramWithSource", "clCreateSampler", "clCreateSamplerWithProperties",
    "clCreateSemaphoreWithPropertiesKHR", "clCreateSubBuffer", "clCreateSubDevices", "clCreateUserEvent", "clEndRecordingQCOM",
    "clEnqueueAcquireEGLObjectsKHR", "clEnqueueAcquireGLObjects", "clEnqueueBarrier", "clEnqueueBarrierWithWaitList", "clEnqueueCommandBufferKHR",
    "clEnqueueCopyBuffer", "clEnqueueCopyBufferRect", "clEnqueueCopyBufferToImage", "clEnqueueCopyImage", "clEnqueueCopyImageToBuffer",
    "clEnqueueFillBuffer", "clEnqueueFillImage", "clEnqueueMapBuffer", "clEnqueueMapImage", "clEnqueueMarker", "clEnqueueMarkerWithWaitList",
    "clEnqueueMigrateMemObjects", "clEnqueueNDRangeKernel", "clEnqueueNativeKernel", "clEnqueueReadBuffer", "clEnqueueReadBufferRect",
    "clEnqueueReadImage", "clEnqueueRecordingQCOM", "clEnqueueReleaseEGLObjectsKHR", "clEnqueueReleaseGLObjects", "clEnqueueSVMFree",
    "clEnqueueSVMMap", "clEnqueueSVMMemFill", "clEnqueueSVMMemcpy", "clEnqueueSVMUnmap", "clEnqueueSignalSemaphoresKHR", "clEnqueueTask",
    "clEnqueueUnmapMemObject", "clEnqueueWaitForEvents", "clEnqueueWaitSemaphoresKHR", "clEnqueueWriteBuffer", "clEnqueueWriteBufferRect",
    "clEnqueueWriteImage", "clFinalizeCommandBufferKHR", "clFinish", "clFlush", "clGetCommandBufferInfoKHR", "clGetCommandQueueInfo",
    "clGetContextInfo", "clGetDeviceIDs", "clGetDeviceInfo", "clGetEventInfo", "clGetEventProfilingInfo", "clGetExtensionFunctionAddress",
    "clGetExtensionFunctionAddressForPlatform", "clGetImageInfo", "clGetKernelArgInfo", "clGetKernelInfo", "clGetKernelWorkGroupInfo",
    "clGetMemObjectInfo", "clGetPipeInfo", "clGetPlatformIDs", "clGetPlatformInfo", "clGetProgramBuildInfo", "clGetProgramInfo", "clGetSamplerInfo",
    "clGetSupportedImageFormats", "clImportMemoryARM", "clLinkProgram", "clNewRecordingQCOM", "clReleaseCommandBufferKHR", "clReleaseCommandQueue",
    "clReleaseContext", "clReleaseDevice", "clReleaseEvent", "clReleaseKernel", "clReleaseMemObject", "clReleaseProgram", "clReleaseRecordingQCOM",
    "clReleaseSampler", "clRetainCommandBufferKHR", "clRetainCommandQueue", "clRetainContext", "clRetainDevice", "clRetainEvent", "clRetainKernel",
    "clRetainMemObject", "clRetainProgram", "clRetainSampler", "clSVMAlloc", "clSVMFree", "clSetEventCallback", "clSetKernelArg",
    "clSetKernelArgSVMPointer", "clSetKernelExecInfo", "clSetMemObjectDestructorCallback", "clSetPerfHintQCOM", "clSetUserEventStatus",
    "clUnloadCompiler", "clUnloadPlatformCompiler", "clWaitForEvents",
};

static int wrapped(const char* n) {
    return strcmp(n, "clCreateContext") == 0 || strcmp(n, "clCreateContextFromType") == 0 || strcmp(n, "clCreateCommandQueueWithProperties") == 0;
}

static const char* err(void) { const char* e = dlerror(); return e ? e : "?"; }

/* Met le calque en place (chemin [path] du calque dans l'application) : 1 si c'est fait, 0 sinon avec la raison dans [msg]. */
int mtcl_install_core(const char* path, int low, char* msg, size_t cap) {
    msg[0] = 0;
    if (g_shim != NULL) {
        void (*set_low)(int) = (void (*)(int))dlsym(g_shim, "mtcl_set_low");
        if (set_low) set_low(low ? 1 : 0);
        return 1;
    }
    void* shim = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    if (shim == NULL) { snprintf(msg, cap, "chargement : %s", err()); return 0; }
    void* h = dlopen("libOpenCL.so", RTLD_NOW | RTLD_LOCAL);
    if (h != shim) {
        if (h != NULL) dlclose(h);
        dlclose(shim);
        snprintf(msg, cap, "%s", h != NULL ? "le pilote est déjà chargé sous son nom" : "nom libOpenCL.so introuvable");
        return 0;
    }
    void* real = dlopen(MTCL_REAL, RTLD_NOW | RTLD_NOLOAD);
    if (real == NULL) {
        snprintf(msg, cap, "pilote d'origine : %s", err());
        dlclose(h);
        dlclose(shim);
        return 0;
    }
    int present = 0;
    for (size_t i = 0; i < sizeof NAMES / sizeof NAMES[0] && msg[0] == 0; i++) {
        void* a = dlsym(h, NAMES[i]);
        void* b = dlsym(real, NAMES[i]);
        if (b != NULL) present++;
        if (wrapped(NAMES[i]) ? (a == NULL || b == NULL) : (a != b)) snprintf(msg, cap, "fonction %s", NAMES[i]);
    }
    if (msg[0] == 0 && present < 20) snprintf(msg, cap, "pilote incomplet (%d fonctions)", present);
    int (*init)(void*) = (int (*)(void*))dlsym(shim, "mtcl_init");
    void (*set_low)(int) = (void (*)(int))dlsym(shim, "mtcl_set_low");
    if (msg[0] == 0 && (init == NULL || set_low == NULL || init(real) != 0)) snprintf(msg, cap, "calque incomplet");
    dlclose(real); /* le calque garde le pilote chargé (dépendance) */
    dlclose(h);
    if (msg[0] != 0) { dlclose(shim); return 0; }
    set_low(low ? 1 : 0);
    g_shim = shim;
    return 1;
}

/* Mesures du calque, séparées par des espaces (voir mtcl_get_stats) ; vide s'il n'est pas en place. */
void mtcl_stats_core(char* out, size_t cap) {
    out[0] = 0;
    if (g_shim == NULL) return;
    int (*get)(long*, int) = (int (*)(long*, int))dlsym(g_shim, "mtcl_get_stats");
    long v[8] = {0};
    int n = get ? get(v, 8) : 0;
    size_t len = 0;
    for (int i = 0; i < n && len + 24 < cap; i++) len += (size_t)snprintf(out + len, cap - len, i ? " %ld" : "%ld", v[i]);
}

#ifndef MTCL_NO_JNI
JNIEXPORT jstring JNICALL Java_app_manhwa_GpuPriorityKt_mtclInstall(JNIEnv* env, jclass cls, jstring jpath, jboolean low) {
    (void)cls;
    char msg[320];
    const char* path = (*env)->GetStringUTFChars(env, jpath, NULL);
    if (path == NULL) return (*env)->NewStringUTF(env, "chemin illisible");
    int ok = mtcl_install_core(path, low ? 1 : 0, msg, sizeof msg);
    (*env)->ReleaseStringUTFChars(env, jpath, path);
    return (*env)->NewStringUTF(env, ok ? "ok" : msg);
}

JNIEXPORT jstring JNICALL Java_app_manhwa_GpuPriorityKt_mtclStats(JNIEnv* env, jclass cls) {
    (void)cls;
    char out[200];
    mtcl_stats_core(out, sizeof out);
    return (*env)->NewStringUTF(env, out);
}
#endif
