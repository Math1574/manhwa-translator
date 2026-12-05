/* Faux pilote OpenCL pour l'essai sur l'ordinateur : retient la priorité demandée ; FAKE_REFUSE_LOW refuse la priorité basse (essai de la reprise). */
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
static long last_prio = -1, ctx_calls = 0, queue_prio = -1;
long fake_last_prio(void) { return last_prio; }
long fake_ctx_calls(void) { return ctx_calls; }
long fake_queue_prio(void) { return queue_prio; }
static long find(const intptr_t* p, intptr_t key) { for (int i = 0; p && p[i]; i += 2) if (p[i] == key) return p[i + 1]; return -1; }
void* clCreateContext(const intptr_t* props, unsigned n, void* devs, void* fn, void* ud, int* err) {
  (void)n; (void)devs; (void)fn; (void)ud; ctx_calls++;
  long pr = find(props, 0x40C9);
  if (getenv("FAKE_REFUSE_LOW") && pr == 0x40CC) { if (err) *err = -64; return NULL; }
  last_prio = pr;
  if (err) *err = 0;
  return (void*)0x1234;
}
void* clCreateContextFromType(const intptr_t* props, uint64_t t, void* fn, void* ud, int* err) { (void)t; return clCreateContext(props, 0, 0, fn, ud, err); }
void* clCreateCommandQueueWithProperties(void* c, void* d, const uint64_t* props, int* err) {
  (void)c; (void)d; queue_prio = -1; for (int i = 0; props && props[i]; i += 2) if (props[i] == 0x1096) queue_prio = (long)props[i + 1];
  if (err) *err = 0;
  return (void*)0x5678;
}
#define F(name) int name(void) { return 0; }
F(clGetPlatformIDs) F(clGetDeviceIDs) F(clGetDeviceInfo) F(clCreateBuffer) F(clReleaseMemObject) F(clCreateProgramWithSource) F(clBuildProgram)
F(clCreateKernel) F(clSetKernelArg) F(clEnqueueNDRangeKernel) F(clFinish) F(clFlush) F(clEnqueueReadBuffer) F(clEnqueueWriteBuffer) F(clReleaseKernel)
F(clReleaseProgram) F(clReleaseContext) F(clReleaseCommandQueue) F(clGetPlatformInfo) F(clCreateImage) F(clGetProgramBuildInfo) F(clWaitForEvents)
F(clReleaseEvent) F(clGetExtensionFunctionAddressForPlatform) F(clCreateCommandQueue)
