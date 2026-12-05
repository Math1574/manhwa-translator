/* Tests de la réécriture des propriétés (sur l'ordinateur : cc props_test.c && ./a.out). */
#include <stdio.h>

#include "mtcl_props.h"

static int fails;
#define OK(c, what) do { if (!(c)) { fails++; printf("ÉCHEC : %s\n", what); } else printf("ok : %s\n", what); } while (0)

int main(void) {
    intptr_t out[MT_MAX_PROPS];
    intptr_t orig;

    /* contexte tel que l'accélérateur le demande sur Adreno : indication de performance, priorité normale, fin */
    intptr_t ctx[] = {0x40C2, 0x40C3, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_NORMAL_QCOM, 0};
    OK(mt_lower_ctx(ctx, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 1, "priorité normale : copie modifiée");
    OK(orig == MT_CL_PRIORITY_HINT_NORMAL_QCOM, "valeur d'origine retenue");
    OK(out[0] == 0x40C2 && out[1] == 0x40C3 && out[2] == MT_CL_CONTEXT_PRIORITY_HINT_QCOM && out[3] == MT_CL_PRIORITY_HINT_LOW_QCOM && out[4] == 0, "seule la priorité change, terminateur recopié");
    OK(ctx[3] == MT_CL_PRIORITY_HINT_NORMAL_QCOM, "liste d'origine intacte");

    /* priorité haute (si un jour le moteur la demande) : basse aussi */
    intptr_t hi[] = {MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_HIGH_QCOM, 0};
    OK(mt_lower_ctx(hi, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 1 && out[1] == MT_CL_PRIORITY_HINT_LOW_QCOM, "priorité haute : basse");

    /* déjà basse : rien à faire */
    intptr_t low[] = {MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, 0};
    OK(mt_lower_ctx(low, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 0 && orig == MT_CL_PRIORITY_HINT_LOW_QCOM, "déjà basse : inchangée");

    /* propriété absente (pilote sans cl_qcom_priority_hint) : rien n'est ajouté */
    intptr_t none[] = {0x1084, 0x1234, 0};
    OK(mt_lower_ctx(none, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 0 && orig == 0, "absente : rien d'ajouté");

    /* une VALEUR égale au nom de la propriété ne doit pas être prise pour la propriété (lecture par paires) */
    intptr_t tricky[] = {0x1084, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, 0};
    OK(mt_lower_ctx(tricky, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 0 && orig == 0, "lecture par paires");

    /* liste nulle, liste vide */
    OK(mt_lower_ctx(NULL, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 0, "liste nulle");
    intptr_t empty[] = {0};
    OK(mt_lower_ctx(empty, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 0, "liste vide");

    /* liste trop longue pour la copie : on n'y touche pas (jamais d'écriture hors de la copie) */
    intptr_t longl[MT_MAX_PROPS + 3];
    for (int i = 0; i < MT_MAX_PROPS + 2; i += 2) { longl[i] = 0x2000 + i; longl[i + 1] = 1; }
    longl[MT_MAX_PROPS - 2] = MT_CL_CONTEXT_PRIORITY_HINT_QCOM;
    longl[MT_MAX_PROPS + 2] = 0;
    OK(mt_lower_ctx(longl, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 0, "trop longue : inchangée");
    /* juste à la limite : 31 paires + terminateur = 63 entrées */
    intptr_t edge[MT_MAX_PROPS];
    for (int i = 0; i < MT_MAX_PROPS - 2; i += 2) { edge[i] = 0x2000 + i; edge[i + 1] = 1; }
    edge[MT_MAX_PROPS - 4] = MT_CL_CONTEXT_PRIORITY_HINT_QCOM; edge[MT_MAX_PROPS - 3] = MT_CL_PRIORITY_HINT_NORMAL_QCOM;
    edge[MT_MAX_PROPS - 2] = 0;
    OK(mt_lower_ctx(edge, out, MT_MAX_PROPS, MT_CL_CONTEXT_PRIORITY_HINT_QCOM, MT_CL_PRIORITY_HINT_LOW_QCOM, &orig) == 1 && out[MT_MAX_PROPS - 3] == MT_CL_PRIORITY_HINT_LOW_QCOM && out[MT_MAX_PROPS - 2] == 0, "à la limite : modifiée");

    /* file de calcul : propriétés 64 bits, priorité moyenne (2) → basse (4) */
    uint64_t qout[MT_MAX_PROPS];
    uint64_t qorig;
    uint64_t q[] = {0x1093, 0, MT_CL_QUEUE_PRIORITY_KHR, 2, 0};
    OK(mt_lower_queue(q, qout, MT_MAX_PROPS, MT_CL_QUEUE_PRIORITY_KHR, MT_CL_QUEUE_PRIORITY_LOW_KHR, &qorig) == 1 && qorig == 2 && qout[3] == 4 && qout[0] == 0x1093 && qout[4] == 0, "file : priorité basse");
    uint64_t q2[] = {0x1093, 0, 0};
    OK(mt_lower_queue(q2, qout, MT_MAX_PROPS, MT_CL_QUEUE_PRIORITY_KHR, MT_CL_QUEUE_PRIORITY_LOW_KHR, &qorig) == 0 && qorig == 0, "file sans priorité : inchangée");

    printf(fails ? "%d échec(s)\n" : "tout est bon\n", fails);
    return fails ? 1 : 0;
}
