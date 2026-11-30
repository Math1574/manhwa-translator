package app.manhwa

import ai.onnxruntime.OrtSession

/**
 * Réglages communs des modèles ONNX : lecture du texte (PaddleOCR), détecteur de bulles, effacement par IA, lecture du japonais vertical.
 *
 * Entre deux calculs, les fils d'ONNX Runtime attendent par défaut en tournant à vide (« spinning ») pour repartir un peu plus vite. Plusieurs modèles tournent ici en
 * même temps (lecture, détecteur, effacement d'une autre page), chacun avec ses quatre fils : ces attentes actives occupaient tous les cœurs sans rien calculer,
 * faisaient chauffer le téléphone (qui bride alors son processeur) et privaient l'écran de processeur pendant le travail. Les fils s'endorment désormais entre deux
 * calculs : mêmes calculs, mêmes résultats.
 */
object OrtTuning {
    /** Attente active d'ONNX Runtime (comportement d'avant) : tests de comparaison seulement (extra « mt_spin »). */
    @Volatile var spin = false

    fun options(threads: Int = 4): OrtSession.SessionOptions = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        if (!spin) addConfigEntry("session.intra_op.allow_spinning", "0")
    }
}
