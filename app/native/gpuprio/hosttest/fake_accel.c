/* Faux accélérateur : charge « libOpenCL.so » par son nom et crée un contexte et une file comme LiteRT-LM (priorité normale demandée). */
#include <dlfcn.h>
#include <stdint.h>
#include <stdio.h>
int accel_run(void) {
  void* h = dlopen("libOpenCL.so", RTLD_NOW | RTLD_LOCAL);
  if (!h) { printf("accel: dlopen %s\n", dlerror()); return -1; }
  void* (*ctx)(const intptr_t*, unsigned, void*, void*, void*, int*) = (void* (*)(const intptr_t*, unsigned, void*, void*, void*, int*))dlsym(h, "clCreateContext");
  void* (*q)(void*, void*, const uint64_t*, int*) = (void* (*)(void*, void*, const uint64_t*, int*))dlsym(h, "clCreateCommandQueueWithProperties");
  void* buf = dlsym(h, "clCreateBuffer");
  void* missing = dlsym(h, "clImportMemoryARM");
  if (!ctx || !q || !buf) { printf("accel: fonction manquante\n"); return -2; }
  if (missing) { printf("accel: fonction absente du pilote trouvée quand même\n"); return -3; }
  intptr_t props[] = {0x40C2, 0x40C3, 0x40C9, 0x40CB, 0};
  int e = 1;
  void* c = ctx(props, 1, 0, 0, 0, &e);
  if (!c || e != 0) { printf("accel: contexte %p err %d\n", c, e); return -4; }
  uint64_t qp[] = {0x1093, 0, 0x1096, 2, 0};
  void* qq = q(c, 0, qp, &e);
  if (!qq) return -5;
  return 0;
}
