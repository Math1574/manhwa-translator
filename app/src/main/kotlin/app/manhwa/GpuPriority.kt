package app.manhwa

import android.content.Context
import dalvik.system.BaseDexClassLoader

/**
 * Priorité du modèle de traduction sur le GPU : basse, pour que l'écran passe devant lui.
 *
 * Le modèle (Gemma, LiteRT-LM) calcule sur le GPU qui dessine aussi l'écran de l'application. À priorité égale, le GPU sert les demandes dans l'ordre d'arrivée : pendant
 * qu'il lit le texte d'une page (un gros lot de calcul, plusieurs secondes), les images de l'écran attendent derrière, et tout saccade, la page comme la mascotte ; puis il
 * écrit sa réponse en petits pas et l'écran respire, jusqu'à la page suivante. L'interface du système (barre d'état) dessine en priorité haute : elle reste fluide.
 * LiteRT-LM sait donner au modèle une priorité basse « pour garder l'interface fluide » mais son API Android ne permet pas de le demander : le calque OpenCL de
 * l'application (app/native/gpuprio) le fait à la création du contexte GPU du modèle. Mêmes calculs, même résultat ; l'écran passe devant, et quand l'écran ne dessine
 * rien, le modèle a tout le GPU comme avant.
 *
 * Mis en place une fois par lancement, avant le premier moteur (voir GemmaTranslator), seulement si toutes les vérifications de la sonde passent ; sinon rien ne change.
 */
object GpuPriority {
    /** État pour le journal et les réglages : « basse », « normale (essai) », « absente », « indisponible : raison », « coupée… ». */
    @Volatile var status: String = "pas encore mise en place"
        private set
    /** Vrai si le calque est en place (le prochain moteur GPU en profite). */
    @Volatile var active: Boolean = false
        private set
    /** Mesures comparées (extra « mt_gpuprio normal ») : calque en place mais priorité laissée telle que le moteur la demande. */
    @Volatile var wantLow: Boolean = true
    private var tried = false

    /** Met le calque en place si ce n'est déjà fait ; [allowed] faux : coupé pour cette version après un plantage pendant son premier essai. */
    @Synchronized fun install(ctx: Context, allowed: Boolean): String {
        if (tried) return status
        tried = true
        if (!allowed) { status = "coupée pour cette version (plantage pendant son premier essai)"; return status }
        status = try {
            System.loadLibrary("mtclprobe")
            val path = (ctx.classLoader as? BaseDexClassLoader)?.findLibrary("mtcl") ?: "libmtcl.so"
            val r = mtclInstall(path, wantLow)
            active = r == "ok"
            if (active) (if (wantLow) "basse" else "normale (essai)") else "indisponible : $r"
        } catch (_: UnsatisfiedLinkError) { "absente" } catch (t: Throwable) { "indisponible : ${t.javaClass.simpleName} ${t.message ?: ""}".trim() }
        return status
    }

    /**
     * Pour le journal : l'état, et s'il est en place, ce que le calque a fait (contextes créés / passés en priorité basse, priorité que le moteur demandait,
     * contextes recréés sans elle après un refus du pilote, files de calcul passées en priorité basse).
     */
    fun summary(): String {
        if (!active) return status
        val v = try { mtclStats().trim().split(' ').mapNotNull { it.toLongOrNull() } } catch (_: Throwable) { emptyList() }
        if (v.size < 8) return status
        val asked = when (v[4]) { 0x40CBL -> "normale"; 0x40CAL -> "haute"; 0x40CCL -> "basse"; 0L -> "aucune"; else -> "0x" + v[4].toString(16) }
        return "$status (contextes ${v[1]}/${v[0]}, demandée $asked" + (if (v[2] > 0) ", refusée ${v[2]}" else "") + (if (v[3] > 0) ", sans priorité ${v[3]}" else "") +
            ", files ${v[6]}/${v[5]})"
    }
}

private external fun mtclInstall(path: String, low: Boolean): String
private external fun mtclStats(): String
