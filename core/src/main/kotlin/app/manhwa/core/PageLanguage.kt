package app.manhwa.core

/**
 * Langue d'une page de lecture : un site de scans français (chapitres déjà en VF) n'a pas à être traduit, et ses chapitres se rangent dans la bibliothèque comme « VF ».
 * On regarde la langue que le site déclare (attribut lang de la page, og:locale, Content-Language) et les mots de son texte (menus, boutons, commentaires : « Chapitre
 * suivant », « Accueil »… contre « Next chapter », « Home »…). Les images ne comptent pas : c'est le site qui est en français, pas forcément son texte dessiné.
 */
object PageLanguage {
    /** Ce que la page dit d'elle-même : langue déclarée, titre, adresse et un extrait de son texte visible. */
    data class Signals(val lang: String = "", val ogLocale: String = "", val contentLanguage: String = "", val title: String = "", val url: String = "", val text: String = "")

    /** Mots courants du français (pliés, voir [LibraryView.fold]) qui n'existent pas en anglais : « a », « on », « son », « plus », « en »… sont écartés. */
    private val frWords = setOf(
        "le", "la", "les", "des", "du", "une", "et", "est", "sont", "pas", "pour", "dans", "sur", "avec", "vous", "nous", "ils", "elles", "qui", "que", "mais", "ou", "donc",
        "ce", "cette", "ces", "sa", "ses", "leur", "leurs", "au", "aux", "par", "tout", "tous", "toutes", "tres", "sans", "votre", "vos", "notre", "nos", "je", "tu", "il", "elle",
        "chapitre", "chapitres", "suivant", "precedent", "accueil", "commentaire", "commentaires", "lire", "connexion", "inscription", "rechercher", "recherche", "derniers",
        "dernier", "nouveaux", "nouveau", "mise", "jour", "populaires", "liste", "signaler", "partager", "retour", "haut", "aucun", "aucune", "etre", "avoir", "fait",
        "ajouter", "favoris", "termine", "terminee", "cours", "parution", "auteur", "dessinateur", "resume", "tome", "droits", "reserves", "legales",
    )

    /** Mots courants de l'anglais qui n'existent pas en français. */
    private val enWords = setOf(
        "the", "and", "of", "to", "is", "are", "for", "with", "you", "we", "they", "this", "that", "what", "but", "not", "by", "from", "all", "new", "next", "previous", "home",
        "comment", "comments", "read", "reading", "chapter", "chapters", "login", "sign", "search", "latest", "update", "updated", "your", "my", "have", "has", "will", "can",
        "be", "was", "it", "its", "in", "at", "if", "more", "about", "bookmark", "bookmarks", "popular", "share", "report", "back",
        "rights", "reserved", "privacy", "policy", "terms", "ongoing", "completed", "status", "author", "artist", "summary", "first", "last", "prev",
    )

    private val hintWords = setOf("vf", "vostfr", "chapitre")

    /** Compte des mots français et anglais du texte. */
    fun counts(text: String): Pair<Int, Int> {
        var fr = 0; var en = 0
        for (w in LibraryView.fold(text.take(MAX_TEXT)).split(' ')) {
            if (w in frWords) fr++ else if (w in enWords) en++
        }
        return fr to en
    }

    /** Ce que la page dit de sa langue : sûrement en français, sûrement pas, ou trop peu d'indices (page pas encore remplie par son script, page presque vide). */
    enum class Verdict { FRENCH, OTHER, UNSURE }

    /**
     * Verdict sur la langue de la page :
     *  - langue déclarée française : en français, sauf texte franchement anglais (modèle de site mal réglé) ;
     *  - déclarée dans une autre langue : en français seulement si le texte l'est nettement (thème laissé en « en-US » sur un site français), ou un peu avec un indice
     *    (« VF », « chapitre » dans l'adresse ou le titre) ; trop peu de texte : incertain (la page n'est peut-être pas encore remplie) ;
     *  - rien de déclaré : d'après le texte et les indices ; incertain quand il y en a trop peu.
     */
    fun verdict(s: Signals): Verdict {
        val declared = listOf(s.lang, s.ogLocale, s.contentLanguage).map { it.trim().lowercase() }.firstOrNull { it.isNotEmpty() } ?: ""
        val (fr, en) = counts(s.text)
        val hint = LibraryView.fold(s.title + " " + s.url.substringAfter("://", s.url).substringAfter('/', "")).split(' ').any { it in hintWords }
        return when {
            declared.startsWith("fr") -> if (en >= 40 && en > fr * 3) Verdict.OTHER else Verdict.FRENCH
            declared.isNotEmpty() -> when {
                (fr >= 15 && fr > en * 2) || (hint && fr >= 6 && fr > en) -> Verdict.FRENCH
                fr + en < 8 -> Verdict.UNSURE
                else -> Verdict.OTHER
            }
            (fr >= 10 && fr * 2 > en * 3) || (hint && fr >= 3 && fr > en) -> Verdict.FRENCH
            en >= 10 && en > fr * 2 -> Verdict.OTHER
            else -> Verdict.UNSURE
        }
    }

    /** Vrai si la page est sûrement en français (voir [verdict]). */
    fun isFrench(s: Signals): Boolean = verdict(s) == Verdict.FRENCH

    /** Mots des bulles en français (dialogue : pronoms, élisions « c' », « j' », « qu' »…), en plus de ceux des menus ; aucun n'est un mot anglais courant. */
    private val frTalk = frWords + setOf(
        "de", "un", "ne", "moi", "toi", "lui", "mon", "ton", "mes", "tes", "ici", "rien", "comme", "quand", "alors", "aussi", "encore", "deja", "jamais", "toujours", "peut", "faut",
        "suis", "es", "sommes", "etes", "ont", "avez", "avons", "dit", "oui", "quoi", "pourquoi", "cet", "ca", "cela", "personne", "quelqu", "vraiment", "maintenant", "bien",
        "merci", "vers", "chez", "etait", "etais", "avait", "sera", "va", "vais", "vas", "allez", "allons", "te", "se", "ta", "qu", "c", "j", "l", "n", "parce", "veux", "veut",
    )

    /** Mots des bulles en anglais. */
    private val enTalk = enWords + setOf(
        "i", "me", "my", "he", "she", "him", "her", "them", "why", "how", "who", "where", "when", "don", "won", "isn", "aren", "didn", "doesn", "just", "now", "here", "there",
        "these", "those", "so", "do", "did", "does", "am", "were", "been", "would", "could", "should", "get", "got", "go", "going", "come", "know", "think", "want", "let",
        "yes", "okay", "yeah", "really", "never", "nothing", "please", "sorry", "thank", "kill", "die", "dead", "damn",
    )

    /** Compte des mots français et anglais du texte des bulles (lu sur les images). */
    fun talkCounts(text: String): Pair<Int, Int> {
        var fr = 0; var en = 0
        for (w in LibraryView.fold(text).split(' ')) {
            if (w in frTalk) fr++ else if (w in enTalk) en++
        }
        return fr to en
    }

    /**
     * Le texte lu sur les images d'un chapitre ([fr], [en] : mots comptés par [talkCounts], cumulés sur ses pages) est du français : le chapitre est en VF, quoi que dise
     * le site. Il en faut assez (une bulle isolée ne suffit pas) et nettement plus que d'anglais.
     */
    fun imagesFrench(fr: Int, en: Int): Boolean = fr >= 8 && fr >= en * 3 + 2

    /** Longueur du texte regardé (le début de la page : menus, titre, boutons). */
    const val MAX_TEXT = 4000

    /**
     * Script lancé dans la page : renvoie, en JSON, la langue déclarée, le titre et le début du texte visible (lus par l'application, rien n'est envoyé ailleurs).
     * Champs : lang, og, cl, title, text.
     */
    val PROBE_JS = "(function(){try{var d=document,h=d.documentElement,q=function(s){var e=d.querySelector(s);return e?(e.getAttribute('content')||''):''};" +
        "return JSON.stringify({lang:(h&&h.getAttribute('lang'))||'',og:q('meta[property=\"og:locale\"]'),cl:q('meta[http-equiv=\"content-language\" i]'),title:d.title||''," +
        "text:((d.body&&d.body.innerText)||'').slice(0,$MAX_TEXT)})}catch(e){return ''}})()"
}
