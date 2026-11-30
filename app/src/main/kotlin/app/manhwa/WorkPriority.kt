package app.manhwa

import android.os.Process

/**
 * Priorité des fils de travail lourds : téléchargement et dessin des pages, lecture du texte (ML Kit, PaddleOCR, détecteur), préchargement des modèles.
 *
 * Ils passent juste sous la priorité normale (« arrière-plan + 1 », valeur 9) : quand l'écran a besoin du processeur (défilement, page qui se dessine,
 * fil de l'application, processus de la page web), il l'obtient d'abord ; le reste du temps, le travail a tout le processeur, comme avant. Ce n'est pas la priorité
 * « arrière-plan » (10) : Android y range le fil dans le groupe des tâches de fond (cœurs lents, fréquence bridée), ce qui ralentirait la traduction.
 *
 * Les fils de calcul des modèles (ONNX Runtime, moteur de langage) naissent avec la priorité du fil qui charge le modèle : le préchargement, qui le faisait souvent,
 * tournait en priorité « arrière-plan » (Thread.NORM_PRIORITY - 1) et pouvait ainsi ranger ces fils parmi les tâches de fond pour toute la session.
 */
object WorkPriority {
    /** Mesures comparées : priorités d'avant (extra « mt_prio legacy »). */
    @Volatile var legacy = false

    /** À appeler au début d'un fil de travail lourd (sur ce fil). */
    fun worker() {
        if (legacy) return
        try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND + Process.THREAD_PRIORITY_MORE_FAVORABLE) } catch (_: Throwable) {}
    }

    /** Fil de préchargement des modèles : [worker], ou l'ancienne priorité « arrière-plan » pour les mesures comparées. */
    fun warmUp(t: Thread): Thread { if (legacy) t.priority = Thread.NORM_PRIORITY - 1; return t }
}
