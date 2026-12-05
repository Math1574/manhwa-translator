/* Essai sur l'ordinateur : sonde, puis faux accélérateur ; vérifie la priorité reçue par le faux pilote. Usage : driver <calque> <mode> */
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
int mtcl_install_core(const char* path, int low, char* msg, size_t cap);
void mtcl_stats_core(char* out, size_t cap);
int main(int argc, char** argv) {
  const char* mode = argc > 2 ? argv[2] : "low";
  if (!strcmp(mode, "preloaded")) { void* r = dlopen(getenv("REAL"), RTLD_NOW | RTLD_LOCAL); if (!r) { printf("préchargement : %s\n", dlerror()); return 2; } }
  char msg[320];
  int ok = mtcl_install_core(argv[1], strcmp(mode, "normal") ? 1 : 0, msg, sizeof msg);
  printf("sonde : %s\n", ok ? "ok" : msg);
  void* a = dlopen(getenv("ACCEL"), RTLD_NOW | RTLD_LOCAL);
  if (!a) { printf("accel : %s\n", dlerror()); return 2; }
  int (*run)(void) = (int (*)(void))dlsym(a, "accel_run");
  int r = run();
  void* real = dlopen(getenv("REAL"), RTLD_NOW | RTLD_NOLOAD);
  if (!real) { printf("accel=%d pilote jamais chargé\n", r); return 0; }
  long (*lp)(void) = (long (*)(void))dlsym(real, "fake_last_prio");
  long (*qp)(void) = (long (*)(void))dlsym(real, "fake_queue_prio");
  long (*cc)(void) = (long (*)(void))dlsym(real, "fake_ctx_calls");
  char st[200]; mtcl_stats_core(st, sizeof st);
  printf("accel=%d installé=%d priorité=0x%lx file=%ld appels=%ld mesures=[%s]\n", r, ok, lp(), qp(), cc(), st);
  return 0;
}
