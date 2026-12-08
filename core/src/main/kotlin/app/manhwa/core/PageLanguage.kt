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

    /** Vrai si la page est en français (voir la description de l'objet). */
    fun isFrench(s: Signals): Boolean {
        val declared = listOf(s.lang, s.ogLocale, s.contentLanguage).map { it.trim().lowercase() }.firstOrNull { it.isNotEmpty() } ?: ""
        val (fr, en) = counts(s.text)
        return when {
            // site déclaré en français : il l'est, sauf si son texte est franchement anglais (modèle de site mal réglé)
            declared.startsWith("fr") -> !(en >= 40 && en > fr * 3)
            // déclaré dans une autre langue : seul un texte nettement français le contredit (thème laissé en « en-US » sur un site français)
            declared.isNotEmpty() -> fr >= 25 && fr > en * 2
            else -> {
                val hint = LibraryView.fold(s.title + " " + s.url.substringAfter("://", s.url).substringAfter('/', "")).split(' ').any { it in hintWords }
                (fr >= 12 && fr * 2 > en * 3) || (hint && fr >= 4 && fr > en)
            }
        }
    }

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
