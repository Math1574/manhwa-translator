/*
 * Calque OpenCL de l'application : bibliothèque « libmtcl.so » dont le nom interne (SONAME) est « libOpenCL.so » et qui dépend du vrai pilote par son chemin complet.
 *
 * Pourquoi : le modèle de traduction (Gemma, via LiteRT-LM) calcule sur le GPU, qui dessine aussi l'écran de l'application. À priorité égale, le GPU traite les demandes
 * dans l'ordre d'arrivée : quand le modèle lui envoie un gros lot (lecture du texte d'une page), les images de l'écran attendent derrière, et tout saccade (page web,
 * mascotte). L'interface du système (barre d'état) a une priorité haute : elle reste fluide. LiteRT-LM sait donner au modèle une priorité basse, « pour garder l'interface
 * fluide » (réglage gpu_context_low_priority), mais son API Android ne permet pas de le demander. Ce calque fait la même chose au même endroit : à la création du contexte
 * et de la file de calcul, la priorité « normale » que l'accélérateur demande au pilote devient « basse ». L'écran passe alors devant le modèle ; quand l'écran ne
 * dessine rien, le modèle a tout le GPU, comme avant. Rien d'autre ne change : mêmes calculs, même résultat.
 *
 * Comment : la sonde (mtcl_probe.c) charge ce calque avant le moteur. L'accélérateur demande ensuite « libOpenCL.so » : le système lui donne la bibliothèque déjà chargée
 * sous ce nom, ce calque. Il y cherche chaque fonction OpenCL : les trois fonctions de création ci-dessous sont celles du calque, toutes les autres sont trouvées dans le
 * vrai pilote (dépendance du calque), exactement comme sans lui. La sonde vérifie tout cela avant de garder le calque ; au moindre écart, elle le retire.
 */
#include <android/log.h>
#include <dlfcn.h>
#include <stdatomic.h>
#include <stddef.h>
#include <stdint.h>

#include "mtcl_props.h"

#define EXPORT __attribute__((visibility("default")))
#define TAG "mt-gpu"

typedef int32_t cl_int;
typedef uint32_t cl_uint;
typedef struct _cl_context* cl_context;
typedef struct _cl_device_id* cl_device_id;
typedef struct _cl_command_queue* cl_command_queue;
typedef void (*mt_notify)(const char*, const void*, size_t, void*);

#define MT_CL_INVALID_OPERATION (-59)

typedef cl_context (*create_ctx_fn)(const intptr_t*, cl_uint, const cl_device_id*, mt_notify, void*, cl_int*);
typedef cl_context (*create_ctx_type_fn)(const intptr_t*, uint64_t, mt_notify, void*, cl_int*);
typedef cl_command_queue (*create_queue_fn)(cl_context, cl_device_id, const uint64_t*, cl_int*);

static create_ctx_fn r_ctx;
static create_ctx_type_fn r_ctx_type;
static create_queue_fn r_queue;
static atomic_int g_low;

/* Mesures pour le journal : voir mtcl_get_stats. */
enum { ST_CTX, ST_CTX_LOW, ST_CTX_RETRY, ST_CTX_NOHINT, ST_CTX_ORIG, ST_QUEUE, ST_QUEUE_LOW, ST_QUEUE_RETRY, ST_N };
static atomic_long g_st[ST_N];

/* Appelée une fois par la sonde avec le vrai pilote : retient ses trois fonctions de création. 0 si toutes existent. */
EXPORT int mtcl_init(void* real) {
    if (real == NULL) return -1;
    r_ctx = (create_ctx_fn)dlsym(real, "clCreateContext");
    r_ctx_type = (create_ctx_type_fn)dlsym(real, "clCreateContextFromType");
    r_queue = (create_queue_fn)dlsym(real, "clCreateCommandQueueWithProperties");
    return (r_ctx != NULL && r_ctx_type != NULL && r_queue != NULL) ? 0 : -1;
}

/* 1 : priorité basse demandée au pilote ; 0 : listes transmises telles quelles (mesures comparées). */
EXPORT void mtcl_set_low(int low) { atomic_store(&g_low, low ? 1 : 0); }

/* Recopie les mesures (au plus n) : contextes créés, passés en priorité basse, recréés sans elle après un refus du pilote, sans propriété de priorité,
 * dernière priorité demandée par le moteur, files créées, passées en priorité basse, recréées sans elle. Renvoie le nombre de valeurs. */
EXPORT int mtcl_get_stats(long* out, int n) {
    if (out == NULL) return 0;
    int k = n < ST_N ? n : ST_N;
    for (int i = 0; i < k; i++) out[i] = atomic_load(&g_st[i]);
    return k;
}

static void note_ctx(int changed, intptr_t orig) {
    atomic_fetch_add(&g_st[ST_CTX], 1);
    atomic_store(&g_st[ST_CTX_ORIG], (long)orig);
    if (orig == 0) atomic_fetch_add(&g_st[ST_CTX_NOHINT], 1);
    else if (!changed) atomic_fetch_add(&g_st[ST_CTX_LOW], 1); /* déjà basse */
}

EXPORT cl_context clCreateContext(const intptr_t* props, cl_uint num_devices, const cl_device_id* devices, mt_notify notify, void* user_data, cl_int* errcode) {
    create_ctx_fn f = r_ctx;
    if (f == NULL) { if (errcode) *errcode = MT_CL_INVALID_OPERATION; return NULL; }
    if (atomic_load(&g_low)) {
        intptr_t buf[MT_MAX_PROPS];
        intptr_t orig = 0;
        int changed = mt_lower_ctx(props, buf, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig);
        note_ctx(changed, orig);
        if (changed) {
            cl_int e = 0;
            cl_context c = f(buf, num_devices, devices, notify, user_data, &e);
            if (c != NULL) {
                atomic_fetch_add(&g_st[ST_CTX_LOW], 1);
                if (errcode) *errcode = e;
                __android_log_print(ANDROID_LOG_INFO, TAG, "contexte GPU du modèle en priorité basse (demandée : 0x%lx)", (long)orig);
                return c;
            }
            /* le pilote refuse la priorité basse : contexte créé comme le moteur l'a demandé */
            atomic_fetch_add(&g_st[ST_CTX_RETRY], 1);
            __android_log_print(ANDROID_LOG_WARN, TAG, "priorité basse refusée (%d) : contexte normal", (int)e);
        }
    } else {
        atomic_fetch_add(&g_st[ST_CTX], 1);
    }
    return f(props, num_devices, devices, notify, user_data, errcode);
}

EXPORT cl_context clCreateContextFromType(const intptr_t* props, uint64_t device_type, mt_notify notify, void* user_data, cl_int* errcode) {
    create_ctx_type_fn f = r_ctx_type;
    if (f == NULL) { if (errcode) *errcode = MT_CL_INVALID_OPERATION; return NULL; }
    if (atomic_load(&g_low)) {
        intptr_t buf[MT_MAX_PROPS];
        intptr_t orig = 0;
        int changed = mt_lower_ctx(props, buf, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig);
        note_ctx(changed, orig);
        if (changed) {
            cl_int e = 0;
            cl_context c = f(buf, device_type, notify, user_data, &e);
            if (c != NULL) {
                atomic_fetch_add(&g_st[ST_CTX_LOW], 1);
                if (errcode) *errcode = e;
                return c;
            }
            atomic_fetch_add(&g_st[ST_CTX_RETRY], 1);
        }
    } else {
        atomic_fetch_add(&g_st[ST_CTX], 1);
    }
    return f(props, device_type, notify, user_data, errcode);
}

EXPORT cl_command_queue clCreateCommandQueueWithProperties(cl_context context, cl_device_id device, const uint64_t* props, cl_int* errcode) {
    create_queue_fn f = r_queue;
    if (f == NULL) { if (errcode) *errcode = MT_CL_INVALID_OPERATION; return NULL; }
    atomic_fetch_add(&g_st[ST_QUEUE], 1);
    if (atomic_load(&g_low)) {
        uint64_t buf[MT_MAX_PROPS];
        uint64_t orig = 0;
        int changed = mt_lower_queue(props, buf, MT_MAX_PROPS, MT_CL_QUEUE_PRIORITY_KHR, MT_CL_QUEUE_PRIORITY_LOW_KHR, &orig);
        if (orig != 0 && !changed) atomic_fetch_add(&g_st[ST_QUEUE_LOW], 1);
        if (changed) {
            cl_int e = 0;
            cl_command_queue q = f(context, device, buf, &e);
            if (q != NULL) {
                atomic_fetch_add(&g_st[ST_QUEUE_LOW], 1);
                if (errcode) *errcode = e;
                return q;
            }
            atomic_fetch_add(&g_st[ST_QUEUE_RETRY], 1);
        }
    }
    return f(context, device, props, errcode);
}
