/*
 * Réécriture des listes de propriétés OpenCL (sans rien d'Android : testée sur l'ordinateur, voir props_test.c).
 *
 * Une liste de propriétés OpenCL est une suite de paires (nom, valeur) terminée par un nom nul. Le moteur de traduction (accélérateur GPU de LiteRT-LM) y met déjà
 * la priorité de son contexte (CL_CONTEXT_PRIORITY_HINT_QCOM sur Adreno) et de sa file (CL_QUEUE_PRIORITY_KHR ailleurs) : « normale » par défaut, « basse »
 * dans son mode prévu pour garder l'interface fluide, que l'API Android ne permet pas de choisir. On recopie la liste avec la valeur « basse » à la place.
 * Rien n'est ajouté : une propriété absente veut dire que le pilote ne la connaît pas.
 */
#ifndef MTCL_PROPS_H
#define MTCL_PROPS_H

#include <stdint.h>
#include <string.h>

/* cl_qcom_priority_hint (Adreno) et cl_khr_priority_hints : valeurs relevées dans l'accélérateur GPU de LiteRT-LM 0.19.1. */
#define MT_CL_CONTEXT_PRIORITY_HINT_QCOM 0x40C9
#define MT_CL_PRIORITY_HINT_HIGH_QCOM 0x40CA
#define MT_CL_PRIORITY_HINT_NORMAL_QCOM 0x40CB
#define MT_CL_PRIORITY_HINT_LOW_QCOM 0x40CC
#define MT_CL_QUEUE_PRIORITY_KHR 0x1096
#define MT_CL_QUEUE_PRIORITY_LOW_KHR 4

/* Place réservée à une copie (entrées, terminateur compris) : bien plus que les quelques propriétés que le moteur donne. */
#define MT_MAX_PROPS 64

/*
 * Recopie la liste « in » dans « out » (au plus « cap » entrées) avec la valeur de la propriété « key » mise à « low ».
 * Renvoie 1 si la copie diffère de « in » (propriété présente avec une autre valeur) ; 0 sinon (liste nulle, propriété absente, déjà basse, liste trop longue) :
 * l'appelant garde alors « in » telle quelle. « *orig » reçoit la valeur trouvée (0 si la propriété est absente).
 */
#define MT_DEFINE_LOWER(NAME, T)                                                                         \
    static int NAME(const T* in, T* out, int cap, T key, T low, T* orig) {                              \
        *orig = 0;                                                                                       \
        if (in == NULL || out == NULL || cap < 1) return 0;                                              \
        int n = 0;                                                                                       \
        while (in[n] != 0) {                                                                             \
            if (n + 2 >= cap) return 0; /* trop longue pour la copie : on n'y touche pas */              \
            n += 2;                                                                                      \
        }                                                                                                \
        int at = -1;                                                                                     \
        for (int i = 0; i < n; i += 2) if (in[i] == key) { at = i; break; }                              \
        if (at < 0) return 0;                                                                            \
        *orig = in[at + 1];                                                                              \
        if (in[at + 1] == low) return 0;                                                                 \
        memcpy(out, in, (size_t)(n + 1) * sizeof(T));                                                    \
        out[at + 1] = low;                                                                               \
        return 1;                                                                                        \
    }

MT_DEFINE_LOWER(mt_lower_ctx, intptr_t)
MT_DEFINE_LOWER(mt_lower_queue, uint64_t)

#endif
