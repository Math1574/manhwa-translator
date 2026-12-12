package app.manhwa.core

import java.util.Properties

enum class SourceLang(val code: String) { AUTO("auto"), JA("ja"), KO("ko"), ZH_HANS("zh-Hans"), ZH_HANT("zh-Hant"), EN("en") }
enum class TargetLang(val code: String) { FR("fr"), EN("en"), ES("es"), DE("de") }
enum class QualityMode { FAST, ENHANCED }

/** Valeurs permises pour l'apparence (une valeur inconnue retombe sur la valeur par défaut). */
object ThemeChoices {
    val accents = listOf("violet", "indigo", "rose", "emeraude", "ambre")
    val backgrounds = listOf("crepuscule", "nuit", "noir")
    val mascots = listOf("mochi", "gelee")
    /** Mouvement de l'interface : vivant (ressorts, élasticité, inclinaisons), sobre (fondus courts, sans rebond ni déformation), aucun (rien ne s'anime). */
    val motions = listOf("vivant", "sobre", "aucun")
}

data class AppSettings(
    val source: SourceLang = SourceLang.AUTO,
    val target: TargetLang = TargetLang.FR,
    val textScale: Float = 1.0f,
    val autoTranslate: Boolean = true,
    val mode: QualityMode = QualityMode.FAST,
    val maxPrefetchPages: Int = 3,
    val engine: TranslationEngineChoice = TranslationEngineChoice.MLKIT,
    val useGpu: Boolean = false,
    val diagnostic: Boolean = false,
    /** Second moteur de lecture (PaddleOCR) : repère le texte stylisé ou hors bulles que ML Kit rate. */
    val enhancedOcr: Boolean = true,
    /** Relecture par le modèle (qualité maximale, environ deux fois plus lent). */
    val refinePass: Boolean = false,
    /** Blocage des publicités, fenêtres intempestives et redirections dans le navigateur. */
    val blockAds: Boolean = true,
    /** Relecture automatique des textes douteux par Gemma (modèle de vision) quand elle a été validée par le test. */
    val autoReread: Boolean = true,
    /** Traduire aussi les onomatopées (bruitages). Désactivé : elles restent telles quelles dans l'image. */
    val translateSfx: Boolean = false,
    /**
     * Traduire pendant la lecture (bouton Original | Traduit) : activé, les pages de chapitre sont traduites dès leur ouverture et pendant le défilement ;
     * les autres pages du site (accueil, listes d'œuvres) ne le sont pas. Mémorisé entre les lancements.
     */
    val readTranslate: Boolean = false,
    /** Masque la barre d'adresse et la barre d'onglets quand on lit en descendant ; elles reviennent en remontant ou d'un appui sur la page. */
    val hideBarsWhileReading: Boolean = true,
    /** Apparence : couleur d'accent (violet, indigo, rose, emeraude, ambre), fond (crepuscule, nuit, noir) ; mouvement (voir [ThemeChoices.motions]) ; mascotte dans les en-têtes (celle de la barre d'onglets reste toujours). */
    val themeAccent: String = "violet",
    val themeBackground: String = "crepuscule",
    val motion: String = "vivant",
    val showMascot: Boolean = true,
    /** Forme de la mascotte (barre d'onglets et en-têtes) : mochi ou gelée (les anciennes mascottes retombent sur le mochi). */
    val themeMascot: String = "mochi",
    /** Sites (domaines enregistrables, séparés par des virgules) sur lesquels le bloqueur est désactivé, et sites vers lesquels une page peut renvoyer sans confirmation. */
    val adAllowSites: String = "",
    val adAllowTargets: String = "",
    /** Tri de la bibliothèque (identifiant d'un [SeriesSort]) : mémorisé entre les lancements. */
    val librarySort: String = "recent",
    /** Accueil : sites épinglés (adresses d'accueil séparées par des espaces) et sites retirés de l'accueil (clés séparées par des virgules). */
    val homeSites: String = "",
    val homeHidden: String = "",
    /** Illustrations des œuvres : si la page de l'œuvre sur le site n'en donne pas, on la cherche dans un annuaire public (AniList) d'après le titre de l'œuvre, seul envoyé. */
    val coversOnline: Boolean = true,
    /** Synopsis des œuvres traduits en français (une fois par œuvre, sur le téléphone, par le moteur de traduction choisi) : l'original reste lisible d'un appui. */
    val synopsisFr: Boolean = true,
    /** Effacement par IA (module LaMa téléchargé) : le dessin sous un texte posé sur une image est reconstruit par le modèle. Sans effet tant que le module n'est pas téléchargé. */
    val aiErase: Boolean = true,
    /** Mode collecte (provisoire) : les chapitres sont traduits sans rien afficher ni effacer, pour remplir le journal de traduction (voir TranslationController). */
    val collectOnly: Boolean = false,
    /** Mode collecte, texte seulement : seul le texte anglais lu sur les images est noté au journal, sans traduction (plus rapide, moins de chauffe). */
    val collectOcrOnly: Boolean = false,
    /** Mascotte de la barre d'onglets : énergie gardée à chaque rebond contre les bords de l'écran quand on la lance (0,2 souple … 0,9 élastique). */
    val mascotBounce: Float = 0.62f,
    /**
     * Choix faits à la main dans le menu du lecteur (domaines enregistrables, séparés par des virgules) : [vfSites] sont des sites de scans en français (jamais traduits),
     * [notVfSites] n'en sont pas (traduits même si la page semble en français). Sans choix, la langue de la page décide (voir [PageLanguage]).
     */
    val vfSites: String = "",
    val notVfSites: String = "",
    /**
     * Journal de bug : collecte très détaillée, à part du journal de traduction (pages, erreurs des sites, bloqueur, appuis et barres, clavier, fenêtres des sites,
     * taille de la vue…), pour comprendre un problème du navigateur ou de l'application. Désactivé par défaut : il ne se remplit que le temps de reproduire un problème.
     */
    val bugJournal: Boolean = false,
) {
    val vfSiteSet: Set<String> get() = siteSet(vfSites)
    val notVfSiteSet: Set<String> get() = siteSet(notVfSites)

    private fun siteSet(v: String): Set<String> = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Choix fait à la main pour le site [site] (domaine enregistrable) : vrai « VF », faux « pas VF », nul : aucun. */
    fun vfChoice(site: String): Boolean? = when (site) { in vfSiteSet -> true; in notVfSiteSet -> false; else -> null }

    /** Marque le site [site] comme VF (vrai), pas VF (faux) ou rend la décision à la langue de la page (nul). */
    fun withVfChoice(site: String, vf: Boolean?): AppSettings {
        val a = vfSiteSet - site; val b = notVfSiteSet - site
        return copy(
            vfSites = (if (vf == true) a + site else a).sorted().joinToString(","),
            notVfSites = (if (vf == false) b + site else b).sorted().joinToString(","),
        )
    }
    val adAllowSiteSet: Set<String> get() = adAllowSites.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val adAllowTargetSet: Set<String> get() = adAllowTargets.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    /** Animations réduites (mouvement sobre ou aucun) : la mascotte se tient calme, la page n'a ni fondus ni glissements. */
    val reducedMotion: Boolean get() = motion != "vivant"
    /** Ramène les valeurs dans des bornes valides. */
    fun sanitized() = copy(
        textScale = textScale.coerceIn(0.5f, 2.0f),
        maxPrefetchPages = maxPrefetchPages.coerceIn(0, 10),
        mascotBounce = mascotBounce.coerceIn(0.2f, 0.9f),
    )

    fun serialize(): String = Properties().also {
        it["source"] = source.name; it["target"] = target.name; it["textScale"] = textScale.toString()
        it["autoTranslate"] = autoTranslate.toString(); it["mode"] = mode.name
        it["maxPrefetchPages"] = maxPrefetchPages.toString()
        it["schema"] = "2"; it["engine"] = engine.name; it["useGpu"] = useGpu.toString(); it["diagnostic"] = diagnostic.toString(); it["enhancedOcr"] = enhancedOcr.toString(); it["refinePass"] = refinePass.toString(); it["blockAds"] = blockAds.toString(); it["autoReread"] = autoReread.toString(); it["translateSfx"] = translateSfx.toString()
        it["themeAccent"] = themeAccent; it["themeBackground"] = themeBackground; it["motion"] = motion; it["reducedMotion"] = reducedMotion.toString(); it["showMascot"] = showMascot.toString(); it["themeMascot"] = themeMascot; it["adAllowSites"] = adAllowSites; it["adAllowTargets"] = adAllowTargets
        it["readTranslate"] = readTranslate.toString(); it["hideBarsWhileReading"] = hideBarsWhileReading.toString(); it["librarySort"] = librarySort; it["homeSites"] = homeSites; it["homeHidden"] = homeHidden; it["coversOnline"] = coversOnline.toString(); it["synopsisFr"] = synopsisFr.toString(); it["aiErase"] = aiErase.toString(); it["collectOnly"] = collectOnly.toString(); it["collectOcrOnly"] = collectOcrOnly.toString(); it["mascotBounce"] = mascotBounce.toString()
        it["vfSites"] = vfSites; it["notVfSites"] = notVfSites; it["bugJournal"] = bugJournal.toString()
    }.let { p -> java.io.StringWriter().also { w -> p.store(w, null) }.toString() }

    /**
     * Réglages dont dépend le dessin d'une page (clé de [RenderCache]) : tous, sauf ceux qui ne regardent que l'interface, la navigation ou la bibliothèque.
     * Un réglage ajouté plus tard compte d'office (il ne peut que redessiner une page pour rien, jamais reprendre un dessin périmé). Sans date ni ordre variable.
     */
    fun renderSignature(): String = serialize().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") && it.substringBefore('=') !in UI_ONLY }
        .sorted().joinToString("\n")

    companion object {
        /** Réglages sans effet sur le dessin des pages (voir [renderSignature]). */
        private val UI_ONLY = setOf(
            "autoTranslate", "maxPrefetchPages", "blockAds", "themeAccent", "themeBackground", "motion", "reducedMotion", "showMascot", "themeMascot",
            "adAllowSites", "adAllowTargets", "readTranslate", "hideBarsWhileReading", "librarySort", "homeSites", "homeHidden", "coversOnline", "synopsisFr",
            "collectOnly", "collectOcrOnly", "mascotBounce", "vfSites", "notVfSites", "bugJournal",
        )

        /** Tolérant : une valeur absente ou invalide retombe sur la valeur par défaut. */
        fun parse(data: String?): AppSettings {
            val d = AppSettings()
            if (data.isNullOrBlank()) return d
            val p = Properties().apply { try { load(data.reader()) } catch (e: Exception) { return d } }
            fun <T : Enum<T>> en(name: String, all: Array<T>, def: T) = all.firstOrNull { it.name == p.getProperty(name) } ?: def
            return AppSettings(
                en("source", SourceLang.values(), d.source), en("target", TargetLang.values(), d.target),
                p.getProperty("textScale")?.toFloatOrNull() ?: d.textScale,
                if (p.getProperty("schema") == "2") (p.getProperty("autoTranslate")?.toBooleanStrictOrNull() ?: d.autoTranslate) else true, // anciens réglages : lecture sans interaction par défaut
                en("mode", QualityMode.values(), d.mode),
                p.getProperty("maxPrefetchPages")?.toIntOrNull() ?: d.maxPrefetchPages,
                en("engine", TranslationEngineChoice.values(), d.engine),
                p.getProperty("useGpu")?.toBooleanStrictOrNull() ?: d.useGpu,
                p.getProperty("diagnostic")?.toBooleanStrictOrNull() ?: d.diagnostic,
                p.getProperty("enhancedOcr")?.toBooleanStrictOrNull() ?: d.enhancedOcr,
                p.getProperty("refinePass")?.toBooleanStrictOrNull() ?: d.refinePass,
                p.getProperty("blockAds")?.toBooleanStrictOrNull() ?: d.blockAds,
                p.getProperty("autoReread")?.toBooleanStrictOrNull() ?: d.autoReread,
                p.getProperty("translateSfx")?.toBooleanStrictOrNull() ?: d.translateSfx,
                p.getProperty("readTranslate")?.toBooleanStrictOrNull() ?: d.readTranslate,
                p.getProperty("hideBarsWhileReading")?.toBooleanStrictOrNull() ?: d.hideBarsWhileReading,
                p.getProperty("themeAccent")?.takeIf { it in ThemeChoices.accents } ?: d.themeAccent,
                p.getProperty("themeBackground")?.takeIf { it in ThemeChoices.backgrounds } ?: d.themeBackground,
                // ancien réglage « animations réduites » (oui/non) : repris en mouvement sobre
                p.getProperty("motion")?.takeIf { it in ThemeChoices.motions } ?: (if (p.getProperty("reducedMotion")?.toBooleanStrictOrNull() == true) "sobre" else d.motion),
                p.getProperty("showMascot")?.toBooleanStrictOrNull() ?: d.showMascot,
                p.getProperty("themeMascot")?.takeIf { it in ThemeChoices.mascots } ?: d.themeMascot,
                p.getProperty("adAllowSites") ?: d.adAllowSites,
                p.getProperty("adAllowTargets") ?: d.adAllowTargets,
                p.getProperty("librarySort")?.takeIf { v -> SeriesSort.values().any { it.id == v } } ?: d.librarySort,
                p.getProperty("homeSites") ?: d.homeSites,
                p.getProperty("homeHidden") ?: d.homeHidden,
                p.getProperty("coversOnline")?.toBooleanStrictOrNull() ?: d.coversOnline,
                p.getProperty("synopsisFr")?.toBooleanStrictOrNull() ?: d.synopsisFr,
                p.getProperty("aiErase")?.toBooleanStrictOrNull() ?: d.aiErase,
                p.getProperty("collectOnly")?.toBooleanStrictOrNull() ?: d.collectOnly,
                p.getProperty("collectOcrOnly")?.toBooleanStrictOrNull() ?: d.collectOcrOnly,
                p.getProperty("mascotBounce")?.toFloatOrNull()?.takeIf { !it.isNaN() } ?: d.mascotBounce,
                p.getProperty("vfSites") ?: d.vfSites,
                p.getProperty("notVfSites") ?: d.notVfSites,
                p.getProperty("bugJournal")?.toBooleanStrictOrNull() ?: d.bugJournal,
            ).sanitized()
        }
    }
}
