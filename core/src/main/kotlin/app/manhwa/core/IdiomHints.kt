package app.manhwa.core

/**
 * Expressions toutes faites, verbes à particule, titres d'arts martiaux et faux amis de l'anglais : un petit modèle les traduit volontiers mot à mot
 * (« kill two birds with one stone » → « tuer deux oiseaux », « get away » → « se lever », « scum » → « écume »).
 *
 * Deux usages :
 *  - [find] repère ces expressions dans les lignes à traduire ; le prompt donne alors au modèle leur équivalent français ;
 *  - [calques] repère, dans une traduction déjà faite, le rendu mot à mot de l'une d'elles : la ligne est refaite avec l'équivalent.
 *
 * Format de la table (une expression par ligne) : `expression anglaise | équivalent français | [rendu fautif en français, expression régulière]`.
 * Dans l'expression : `~verbe` (toutes les formes : « ~get » = get, gets, got, gotten, getting), `*` (zéro à trois mots quelconques), `?` (zéro ou un mot), `a/b/c` (l'un de ces mots), `@be` (une forme du verbe être),
 * `^` en premier (début du texte) et `$` en dernier (fin du texte), `_` (un tiret qui coupe la phrase : « WHAT THE-?! »).
 */
object IdiomHints {
    /** Une expression repérée dans la ligne [line] (à partir de 1) : [matched] est le texte de la ligne, [french] ce qu'il faut dire. */
    data class Hit(val line: Int, val matched: String, val french: String)

    private class Entry(val phrase: String, val french: String, val bad: Regex?, val pattern: Regex, val words: Int)

    /** Au plus [maxPerLine] expressions par ligne et [maxTotal] par demande : le prompt reste court. */
    fun find(texts: List<String>, maxTotal: Int = 10, maxPerLine: Int = 3): List<Hit> {
        val out = ArrayList<Hit>()
        for ((i, raw) in texts.withIndex()) {
            if (out.size >= maxTotal) break
            val s = normalize(raw)
            if (s.length < MIN_NORMALIZED) continue
            for (h in matches(s).take(maxPerLine)) { if (out.size >= maxTotal) break; out.add(Hit(i + 1, h.second, h.first.french)) }
        }
        return out
    }

    /** Expressions de [src] dont la traduction [tr] est le rendu mot à mot connu. */
    fun calques(src: String, tr: String): List<Hit> {
        val s = normalize(src)
        if (s.length < MIN_NORMALIZED) return emptyList()
        val low = tr.lowercase()
        return matches(s).filter { (e, _) -> e.bad != null && e.bad.containsMatchIn(low) }.map { (e, m) -> Hit(1, m, e.french) }
    }

    // ---------- plusieurs équivalents proposés (prompt 8) ----------

    /**
     * Les équivalents d'une entrée sont séparés par des virgules (« c'est fini, tout est fini ») : le modèle les mettait parfois bout à bout (« MAIS C'EST FINI, TOUT EST FINI. »,
     * « TAIS-TOI DONC, LA FERME À LA FIN », banc et journal du 12/12 : des mots en trop). Pour le prompt 8 ils sont présentés comme un choix : « « a » or « b » », l'explication
     * entre parenthèses et ce qui suit le premier « ; » (autres sens, exemples) restent tels quels.
     */
    fun choices(french: String): String {
        val (head, rest) = splitHead(french)
        val (prefix, body) = senseLead(head)
        val alts = topLevel(body, ',').map { it.trim() }.filter { it.isNotEmpty() }
        if (alts.size < 2) return french
        val notes = ArrayList<String>()
        val bare = alts.map { a -> val (t, n) = trailingNote(a); if (n != null) notes.add(n); t }
        if (bare.any { it.isEmpty() }) return french
        val list = bare.joinToString(" or ") { "« $it »" }
        return prefix + list + (if (notes.isEmpty()) "" else " " + notes.joinToString(" ")) + (if (rest.isEmpty()) "" else " ; $rest")
    }

    /** Les équivalents (sans explication ni exemple) d'une entrée : ceux d'avant le premier « ; », séparés par des virgules. */
    internal fun alternatives(french: String): List<String> {
        val (head, _) = splitHead(french)
        val (_, body) = senseLead(head)
        return topLevel(body, ',').map { trailingNote(it.trim()).first.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * Deux équivalents de la même expression mis bout à bout par le modèle (« C'EST FINI, TOUT EST FINI », « rien qu'en regardant, d'un simple coup d'œil ») : le second est retiré.
     * Seulement des équivalents d'au moins deux mots chacun, côte à côte, séparés par une virgule : « PITIÉ, ÉPARGNE-MOI » (un cri, deux mots différents) reste tel quel.
     */
    fun unstack(src: String, tr: String): String {
        var out = tr
        for (h in find(listOf(src), maxTotal = 4, maxPerLine = 4)) {
            val alts = alternatives(h.french).filter { it.split(' ').count { w -> w.isNotBlank() } >= 2 && it.none { c -> c == '«' || c == '…' } }
            if (alts.size < 2) continue
            loop@ for (a in alts) for (b in alts) {
                if (a == b) continue
                val rx = Regex("(?iu)(?<![\\p{L}])(" + Regex.escape(a) + ")\\s*,\\s*" + Regex.escape(b) + "(?![\\p{L}])")
                val m = rx.find(out) ?: continue
                out = out.substring(0, m.range.first) + m.groupValues[1] + out.substring(m.range.last + 1)
                break@loop
            }
        }
        return out
    }

    /** Coupe au premier « ; » hors « » et parenthèses : (équivalents, reste). */
    private fun splitHead(french: String): Pair<String, String> {
        val parts = topLevel(french, ';')
        return parts.first().trim() to parts.drop(1).joinToString(";").trim()
    }

    /** « selon le sens : a, b » → (« selon le sens : », « a, b »). */
    private fun senseLead(head: String): Pair<String, String> {
        val m = Regex("^((?:selon [^:,;«»()]{1,24}|\\([^)]{1,40}\\)|en fin de phrase|parlant de soi)\\s*:?\\s*)").find(head) ?: return "" to head
        return m.value to head.substring(m.value.length)
    }

    /** « technique (« his skills » = …) » → (« technique », « (« his skills » = …) »). */
    private fun trailingNote(a: String): Pair<String, String?> {
        val t = a.trim()
        if (!t.endsWith(")")) return t to null
        var depth = 0
        for (i in t.indices.reversed()) {
            when (t[i]) { ')' -> depth++; '(' -> { depth--; if (depth == 0) return t.substring(0, i).trim() to t.substring(i) } }
        }
        return t to null
    }

    /** Découpe sur [sep] hors « » et parenthèses. */
    private fun topLevel(s: String, sep: Char): List<String> {
        val out = ArrayList<String>(); val cur = StringBuilder(); var guil = 0; var par = 0
        for (c in s) {
            when (c) { '«' -> guil++; '»' -> guil = maxOf(0, guil - 1); '(' -> par++; ')' -> par = maxOf(0, par - 1) }
            if (c == sep && guil == 0 && par == 0) { out.add(cur.toString()); cur.clear() } else cur.append(c)
        }
        out.add(cur.toString())
        return out
    }

    // ---------- mise en correspondance ----------

    /** Texte normalisé le plus court qui vaille d'être cherché : « die » seul (" die ") en fait cinq. */
    private const val MIN_NORMALIZED = 5
    /** Un tiret qui coupe la phrase (« WHAT THE-?! », « I—», « WAIT-- ») : il devient le mot « _ », que la table peut viser (« what the _ »). */
    private val cutDash = Regex("(?<=[A-Za-z])\\s?[-–—]+(?=\\s*(?:[?!.…]|$))")

    private fun normalize(raw: String): String {
        val sb = StringBuilder(" ")
        for (ch in cutDash.replace(raw, " _ ").lowercase()) sb.append(if (ch in 'a'..'z' || ch in '0'..'9' || ch == '\'' || ch == '_') ch else if (ch == '’') '\'' else ' ')
        return sb.toString().replace(Regex(" +"), " ").let { if (it.endsWith(" ")) it else "$it " }
    }

    /** Expressions présentes dans [s] (texte normalisé), les plus longues d'abord ; une expression contenue dans une autre déjà retenue est écartée. */
    private fun matches(s: String): List<Pair<Entry, String>> {
        val found = ArrayList<Triple<Entry, IntRange, String>>()
        for (e in entries) {
            val m = e.pattern.find(s) ?: continue
            found.add(Triple(e, m.range, m.value.trim()))
        }
        found.sortWith(compareByDescending<Triple<Entry, IntRange, String>> { it.second.last - it.second.first }.thenBy { it.second.first })
        val kept = ArrayList<Triple<Entry, IntRange, String>>()
        for (f in found) {
            if (kept.any { k -> f.second.first >= k.second.first && f.second.last <= k.second.last }) continue
            kept.add(f)
        }
        return kept.sortedBy { it.second.first }.map { it.first to it.third }
    }

    // ---------- lecture de la table ----------

    private val irregular: Map<String, List<String>> = listOf(
        "get got gotten getting", "take took taken taking", "go goes went gone going", "come came coming", "give gave given giving", "make made making",
        "run ran running", "break broke broken breaking", "hold held holding", "let letting", "put putting", "keep kept keeping", "bring brought bringing",
        "fall fell fallen falling", "stand stood standing", "see saw seen seeing", "cut cutting", "hit hitting", "set setting", "shut shutting", "sit sat sitting",
        "speak spoke spoken speaking", "tell told telling", "think thought thinking", "throw threw thrown throwing", "wake woke woken waking", "lose lost losing",
        "pay paid paying", "bite bit bitten biting", "beat beaten beating", "feel felt feeling", "leave left leaving", "mean meant meaning", "find found finding",
        "fight fought fighting", "know knew known knowing", "say said saying", "send sent sending", "shoot shot shooting", "sleep slept sleeping", "swear swore sworn swearing",
        "swing swung swinging", "teach taught teaching", "tear tore torn tearing", "understand understood", "win won winning", "draw drew drawn drawing", "drive drove driven driving",
        "eat ate eaten eating", "fly flew flown flying", "forget forgot forgotten forgetting", "hide hid hidden hiding", "lay laid laying", "lend lent lending", "read reading",
        "ride rode ridden riding", "rise rose risen rising", "seek sought seeking", "sell sold selling", "spend spent spending", "strike struck striking", "stick stuck sticking",
        "wear wore worn wearing", "have has had having", "do does did done doing", "bleed bled", "burn burnt burned", "dig dug digging", "hang hung hanging", "shake shook shaken shaking", "slip slipped slipping", "sneak snuck sneaked", "become became becoming",
    ).associate { l -> val p = l.split(" "); p[0] to (p + (p[0] + "s")).distinct() }

    private fun forms(v: String): List<String> {
        irregular[v]?.let { return it }
        val out = LinkedHashSet<String>(); out.add(v)
        val e = v.endsWith("e")
        out.add(if (v.endsWith("s") || v.endsWith("x") || v.endsWith("z") || v.endsWith("ch") || v.endsWith("sh")) v + "es" else if (v.endsWith("y") && v.length > 2 && v[v.length - 2] !in "aeiou") v.dropLast(1) + "ies" else v + "s")
        out.add(if (e) v + "d" else if (v.endsWith("y") && v.length > 2 && v[v.length - 2] !in "aeiou") v.dropLast(1) + "ied" else v + "ed")
        out.add(if (e) v.dropLast(1) + "ing" else v + "ing")
        if (!e && v.length >= 3) { out.add(v + v.last() + "ed"); out.add(v + v.last() + "ing") }   // « stop » → « stopped », « stopping »
        return out.toList()
    }

    private fun compile(phrase: String): Regex {
        val toks = phrase.trim().split(Regex("\\s+")).toMutableList()
        val atStart = toks.firstOrNull() == "^"; if (atStart) toks.removeAt(0)
        val atEnd = toks.lastOrNull() == "$"; if (atEnd) toks.removeAt(toks.size - 1)
        val sb = StringBuilder(if (atStart) "(?<=^ )" else "(?<= )")
        for ((i, t) in toks.withIndex()) {
            val last = i == toks.size - 1
            when {
                t == "*" -> sb.append("(?:[a-z0-9']+ ){0,3}?")
                t == "?" -> sb.append("(?:[a-z0-9']+ )?")
                t == "@be" -> sb.append("(?:be|is|am|are|was|were|been|being|i'm|you're|he's|she's|we're|they're|it's|that's|i've|you've|we've|they've)").append(if (last) "" else " ")
                t.startsWith("~") -> sb.append("(?:").append(forms(t.substring(1)).joinToString("|") { Regex.escape(it) }).append(")").append(if (last) "" else " ")
                t.contains('/') -> sb.append("(?:").append(t.split('/').joinToString("|") { Regex.escape(it) }).append(")").append(if (last) "" else " ")
                else -> sb.append(Regex.escape(t)).append(if (last) "" else " ")
            }
        }
        sb.append(if (atEnd) "(?= \$)" else "(?= )")
        return Regex(sb.toString())
    }

    private const val WORD = "\\p{L}\\p{N}_"

    /**
     * Motif écrit avec \w, \W et \b rendu identique sur la JVM (où ces classes sont ASCII : « é » n'y est pas une lettre) et sur Android (ICU, où elles sont Unicode) :
     * classes de lettres Unicode explicites. Le drapeau en ligne « U » ferait la même chose sur la JVM mais n'est pas compris d'Android (erreur de syntaxe à la compilation du motif).
     */
    internal fun portable(p: String): String {
        val sb = StringBuilder(); var inClass = false; var i = 0
        while (i < p.length) {
            val c = p[i]
            if (c == '\\' && i + 1 < p.length) {
                val n = p[i + 1]
                when {
                    n == 'w' -> sb.append(if (inClass) WORD else "[$WORD]")
                    n == 'W' && !inClass -> sb.append("[^$WORD]")
                    n == 'b' && !inClass -> sb.append("(?:(?<=[$WORD])(?![$WORD])|(?<![$WORD])(?=[$WORD]))")
                    else -> sb.append(c).append(n)
                }
                i += 2; continue
            }
            if (c == '[' && !inClass) inClass = true else if (c == ']' && inClass) inClass = false
            sb.append(c); i++
        }
        return sb.toString()
    }

    private val entries: List<Entry> by lazy {
        TABLE.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.mapNotNull { line ->
            val p = line.split(" | ").map { it.trim() }
            if (p.size < 2) return@mapNotNull null
            // \w, \W et \b réécrits avec des classes Unicode : « expir\w* » doit couvrir « expiré » partout (le drapeau en ligne « U » n'existe pas sur Android, où toute la traduction échouait)
            Entry(p[0], p[1], p.getOrNull(2)?.takeIf { it.isNotEmpty() }?.let { Regex(portable(it)) }, compile(p[0]), p[0].split(" ").size)
        }
    }

    /** Nombre d'expressions de la table (sert aux tests). */
    internal fun size(): Int = entries.size
    internal fun phrases(): List<String> = entries.map { it.phrase }

    // ---------- la table ----------

    private val TABLE = """
# ===== verbes à particule : « get » =====
~get away | s'enfuir, s'échapper ; « get away from » = s'éloigner de, s'écarter de
~get away with | s'en tirer sans être puni, s'en sortir impunément
~get over here/there | viens ici, approche (ici, « get over » ne veut pas dire se remettre)
~get over | se remettre de, surmonter, passer à autre chose
~get in the way | gêner, se mettre en travers du chemin
~get * on * side | rallier à sa cause, mettre de son côté
~get * out of * sight | hors de ma vue ! (disparais de ma vue) ; si c'est « get him out of my sight » : ôtez-le de ma vue
~get a grip | ressaisis-toi, reprends-toi
~get your/my/his/her/our/their/yourself/yourselves/myself/himself/herself/it * together | se ressaisir, se reprendre (« get your act together », « get your s*** together » = ressaisis-toi, reprends-toi) | réunis|rassembl
~get together | se retrouver, se réunir
~get even with | se venger de, rendre la pareille à
~get through | traverser, venir à bout de, survivre à
~get ? wrong | se tromper ; « don't get me wrong » = ne te méprends pas, ne le prends pas mal
~get the better of | l'emporter sur, prendre le dessus sur
~get hold of | mettre la main sur, se procurer ; « get hold of yourself » = ressaisis-toi
# ===== « take », « put » =====
~take down | abattre, vaincre
~take it easy | du calme, vas-y doucement
~take * revenge | se venger
~take it out on | passer ses nerfs sur
~take * life | tuer, ôter la vie
~take kindly to | apprécier, bien prendre
~put up with | supporter, tolérer
~put me/you/him/her/us/them/everyone through | faire subir, faire endurer, infliger (« put me through this » = m'infliger ça)
~put * in his/her/their/your/my place | remettre à sa place
~put * in * shoes | se mettre à la place de
# ===== « go », « come » =====
~go ? wrong | mal tourner ; « where did I go wrong » = où me suis-je trompé
~come up with | trouver, imaginer
~come to think of it | à bien y réfléchir, maintenant que j'y pense
# ===== « give », « turn », « look », « run » =====
~give * away | trahir, révéler ; offrir
~turn against | se retourner contre
~turn * against | monter contre, dresser contre | transform\w* .{0,30}contre
~look the other way | fermer les yeux, détourner le regard
~run * mouth | l'ouvrir, jacasser, dire n'importe quoi
~run wild | se déchaîner
# ===== « break », « hold », « let », « make » =====
~break down | s'effondrer, craquer, tomber en panne ; « break down a door/wall » = enfoncer, abattre
~hold * ground | tenir bon, ne pas reculer
~hand over | remettre, livrer, rendre
~hand * over | remettre, livrer
~let ? down | décevoir
~let ? off | épargner, laisser partir
~let * know | faire savoir, prévenir
~let * slide | laisser passer, fermer les yeux
~make sense | avoir du sens, être logique, tenir debout (« ça n'a aucun sens », « ça ne tient pas debout ») ; « can't make sense of » = ne rien comprendre à | fai(t|s|sai[ts]?|ront|rait|ent)\w* du sens
~make up * mind | se décider
~make up for | compenser, se rattraper
~make a scene | faire un scandale
# ===== autres verbes à particule =====
~pull off | réussir, réaliser (un coup) ; si c'est un objet : retirer, arracher
~pass away | décéder, mourir
~give birth to | mettre au monde, donner le jour à (« en le mettant au monde », « en lui donnant le jour » ; jamais « en le donnant naissance ») | \b(le|la|les) donn\w+ naissance
~show off | frimer, se vanter
~stand by and watch | rester les bras croisés, regarder sans rien faire (jamais « rester à disposition ») | (à|a) disposition
~stand by | selon le sens : attendre, se tenir prêt, rester en retrait ; « stand by someone » = soutenir (jamais « rester à disposition » pour quelqu'un qui regarde sans agir) | (à|a) disposition
~fall for | tomber amoureux de ; se laisser berner par
~back down | céder, battre en retraite
~sit * right with | plaire (« it doesn't sit right with me » = ça ne me plaît pas)
~lash out | s'emporter, s'en prendre à
~throw * away | jeter, gâcher (« throw away a chance » = laisser passer une occasion)
~play dumb | faire l'innocent
~pretend | faire semblant de | prétend
# ===== expressions toutes faites (proverbes, images) =====
~kill two birds with one stone | faire d'une pierre deux coups | oiseau
@be * piece of cake | un jeu d'enfant, fastoche | gâteau
~rain cats and dogs | pleuvoir des cordes | chats et
~spill the beans | vendre la mèche, tout déballer | haricot
~let the cat out of the bag | vendre la mèche | chat (hors|sort)
under the weather | patraque, pas dans son assiette | sous le temps
~cost an arm and a leg | coûter les yeux de la tête | bras et
~bite the bullet | serrer les dents, s'y résoudre | balle
when pigs fly | quand les poules auront des dents | cochon
the last straw | la goutte d'eau qui fait déborder le vase | dernière paille
~beat around the bush | tourner autour du pot | buisson
~hit the nail on the head | mettre le doigt dessus, faire mouche | clou
~cry over spilled milk | pleurer sur le passé, ce qui est fait est fait | lait renversé
~bark up the wrong tree | se tromper de cible, faire fausse route | mauvais arbre
~add insult to injury | en rajouter une couche | insulte à la blessure
a blessing in disguise | un mal pour un bien | bénédiction déguisée
once in a blue moon | tous les trente-six du mois, très rarement | lune bleue
on the same page | sur la même longueur d'onde | même page
no pain no gain | on n'a rien sans rien | pas de douleur
~speak of the devil | quand on parle du loup | diable
~ring a bell | ça me dit quelque chose | cloche
~let sleeping dogs lie | ne pas réveiller le chat qui dort
off the hook | tiré d'affaire, tranquille
through thick and thin | contre vents et marées, pour le meilleur et pour le pire
to make a long story short | bref, pour faire court
water under the bridge | c'est du passé, ce qui est fait est fait
the tables have turned | les rôles sont inversés
the tip of the iceberg | la partie émergée de l'iceberg
cold feet | la trouille, se dégonfler | pieds froids
out of the blue | à l'improviste, sans prévenir | bleu
on thin ice | en terrain glissant, en situation risquée | glace mince
~cut corners | bâcler, rogner sur les moyens
~cut to the chase | aller droit au but | chasse
~call it a day | s'arrêter là, en rester là
~face the music | assumer les conséquences | musique
~jump the gun | agir trop vite, précipiter les choses
~miss the boat | rater le coche, laisser passer sa chance | bateau
~pull my/your leg | faire marcher
~see eye to eye | être du même avis
~throw in the towel | jeter l'éponge | serviette
~walk on eggshells | marcher sur des œufs | coquilles d'œuf
~play it by ear | improviser | oreille
~sleep on it | la nuit porte conseil
~bury the hatchet | enterrer la hache de guerre
~burn bridges | couper les ponts
~steal * thunder | voler la vedette | tonnerre
~give * a piece of * mind | dire ses quatre vérités
~give * the slip | semer
~hold * tongue | tenir sa langue, se taire
~turn a blind eye | fermer les yeux sur
~turn * blind eye | fermer les yeux sur
~bat an eye | sourciller, ciller
~lose * mind | perdre la tête
~hit the jackpot | décrocher le gros lot
~come clean | avouer, dire la vérité
~hang in there | tiens bon, accroche-toi
~hold a grudge | garder rancune
~think twice | réfléchir à deux fois
needless to say | inutile de le dire, cela va sans dire
to say the least | c'est le moins qu'on puisse dire
rule of thumb | règle générale
a pain in the neck | un casse-pieds, une plaie
take it with a grain of salt | à prendre avec des pincettes | grain de sel
the whole nine yards | le grand jeu, tout le tralala | neuf mètres|neuf yards
the writing on the wall | c'était écrit, les signes ne trompent pas
in the nick of time | juste à temps, de justesse
~touch a ? hair | toucher à un cheveu de (« il ne m'a pas touché un cheveu »)
~lay a finger on | toucher, lever la main sur | poser un doigt|mettre un doigt|poser le doigt
~bite off more than * can chew | voir trop grand, viser trop haut
# ===== formules de dialogue =====
not a chance | pas question, jamais de la vie | pas une chance
over my dead body | il faudra me passer sur le corps
leave it to me | laisse-moi faire, je m'en occupe
mind your own business | occupe-toi de tes affaires
none of your business | ça ne te regarde pas
you'd better not | ne t'avise pas de (menace), tu ferais mieux de ne pas (conseil) | fais attention à ne pas
you'd better | tu ferais mieux de
i'd better | je ferais mieux de
had better | ferait mieux de
what the hell | mais qu'est-ce que, bon sang
who the hell | mais qui diable, qui donc, qui es-tu, bon sang
how the hell | comment diable
i owe you one | je te dois une fière chandelle
hold your horses | du calme, doucement
@be fed up | en avoir assez, en avoir marre
what are you up to | qu'est-ce que tu manigances
in heat | en chaleur | période de chaleur
on edge | sur les nerfs
no matter what | quoi qu'il arrive, coûte que coûte ; « no matter what X » = peu importe ce que X | peu importe quoi
no wonder | pas étonnant que
# ===== phrases coupées, ironie, ordres, bégaiements =====
what the _ | mais qu'est-ce que… ?! (juron coupé par un tiret : ne le complète pas et n'écris pas « quoi-ch… ») | quoi.ch
what the $ | mais qu'est-ce que… ?! (juron coupé : ne le complète pas et n'écris pas « quoi-ch… ») | quoi.ch
who the _ | mais qui… ?! (juron coupé par un tiret : ne le complète pas)
^ die | meurs ! (crié à quelqu'un : impératif, jamais « morte » ni « mort ») ; « die, you scum » = crève, ordure | \bmorte?s?\b
i said | j'ai dit (c'est celui qui parle : jamais « il a dit ») ; « I said, stop! » = j'ai dit : arrête ! | ^\W*(il|elle) a dit\b
of all things | en plus de ça, comble de l'ironie, justement (« a demon of all things » = un démon, par-dessus le marché ; jamais « de toutes choses ») | de toutes (les )?choses
of all people | et justement lui, elle ou toi (ironie ; jamais « de tous les gens ») | de tous les gens
of all places | et justement là, justement ici (ironie ; jamais « de tous les endroits ») | de tous les endroits
of all times | et au pire moment (ironie ; jamais « de tous les temps ») | de tous les temps
only to be/find/discover/realize/learn/end/lose/die/wake/become | pour finalement, avant de, et voilà que (mauvaise surprise : « I lived well, only to be reborn as a demon » = j'ai bien vécu, et voilà que je me réincarne en démon ; jamais « seulement pour ») | seulement pour|uniquement pour
~find out | apprendre, découvrir (« if the church finds out, we're done » = si l'Église l'apprend, on est finis ; jamais « trouver dehors ») | trouv\w* dehors
every last one of | jusqu'au dernier de (« every last one of us » = jusqu'au dernier d'entre nous)
y you | « Y-You… » = « T-Toi… » (le bégaiement se garde : la lettre répétée est la première du mot français ; jamais l'anglais recopié) | \by-you
b but | « B-But… » = « M-Mais… » | \bb-but
w what | « W-What… » = « Q-Quoi… » | \bw-what
w wait | « W-Wait… » = « A-Attends… » | \bw-wait
# ===== faux amis et mots piégeux =====
~realize that/how/what/why/who/where/when/it/this/i/you/he/she/we/they/now/just/back/then/sooner/earlier/before/until/at/something/anything/nothing | se rendre compte (de), comprendre, prendre conscience (jamais « réaliser » pour « comprendre ») | réalis(?!é par)
definitely | à coup sûr, sans aucun doute, forcément (jamais « définitivement ») | définitivement
actually | en fait, à vrai dire (« actuellement » est faux) | actuellement
eventually | finalement, à la longue (« éventuellement » est faux) | éventuellement
sensible | raisonnable, sensé | \bsensible\b
scum | racaille, ordure, vermine (jamais « écume ») | écume
wench | garce, donzelle
brat | morveux, sale gosse
ugly mug | sale tronche
sappy | à l'eau de rose, mièvre
bullshit | conneries, foutaises
cover your ears | bouchez-vous les oreilles, bouche-toi les oreilles | \bcouvrir (vos|tes)\b
# ===== journal du 22/11 : calques et faux amis relevés dans les traductions =====
what's wrong with | qu'est-ce qu'il a, qu'est-ce qu'elle a, qu'est-ce qu'ils ont (« what's wrong with my hands? » = qu'est-ce qu'elles ont, mes mains ? ; jamais « qu'est-ce qui ne va pas avec ») | ne va pas avec
^ to think | dire que (« to think I ended up here » = dire que je me suis retrouvé ici ; jamais « de penser que ») | ^\W*(de|à) penser que
one wrong move | un seul faux pas
make no mistake | ne te méprends pas, que ce soit bien clair
~reason with | faire entendre raison à, discuter avec (« I knew you could be reasoned with » = je savais qu'on pouvait discuter avec toi) | (être|es|êtes) raisonnée?s?\b
deal with it | fais avec, débrouille-toi | gère ça
~blame * on | rejeter la faute sur, s'en prendre à (« blame your misfortune on being here » = prends-t'en à ta malchance d'être là) | blâm
color * back to * face | il a repris des couleurs | couleur est revenue
color * returned to * face | il a repris des couleurs | couleur est revenue
quite a mess | dans un sale état (« you're quite a mess » = tu es dans un sale état) | un vrai désastre
malice | malveillance, méchanceté (jamais « malice », qui veut dire espièglerie en français) | \bmalice\b
~cremate | incinérer | \bcrém
on par with | au niveau de, à la hauteur de
~stab * to death | poignarder, tuer à coups de lame | transperc\w* à mort
limb from limb | mettre en pièces, réduire en charpie
i take it | je suppose, si je comprends bien
in * right mind | avoir toute sa tête (« none of them are in their right minds » = aucun d'eux n'a toute sa tête) | état de conscience
petty pride | fierté mal placée | orgueil mesquin
~keep * safe | protéger, assurer la sécurité de | gard\w* en sécurité
we have a deal | marché conclu | nous avons un accord
~let me be clear | que les choses soient claires | laisse(z)?-moi être clair
~put a lot of effort into | se donner du mal pour | beaucoup d'efforts dans
anyone can see | tout le monde voit bien | n'importe qui voit
there's no point in | ça ne sert à rien de, inutile de
how on earth | comment diable, mais comment
what's gotten into you | qu'est-ce qui te prend
dead tired | crevé, épuisé
restrain | maîtriser, neutraliser (une personne) ; contenir (une émotion)
~get rid of | se débarrasser de (« go get rid of him » = va te débarrasser de lui) | va t'en débarrasser
~set * on fire | mettre le feu à (« set it on fire » = mettez-y le feu) | mettez-le au feu
~learn of | apprendre (« if the Order learns of this » = si l'Ordre l'apprend ; jamais « en apprend ») | \ben apprend
you're the ones who | c'est vous qui (pluriel) | c'est toi qui
mongrel | bâtard, sang-mêlé | bouffon
demon bastard | sale démon, démon de malheur | salaud démon|démon de salaud
farewell | adieu
stealth | discrétion, furtivité (nom féminin : « ma furtivité »)
~transmigrate | se retrouver dans, être réincarné dans (« I've transmigrated into this novel » = je me suis retrouvé dans ce roman) | transmigr
~enter into a contract | conclure un pacte, passer un contrat
why should that concern me | en quoi ça me regarde ?
~have no choice but to | n'avoir d'autre choix que de | pas le choix que de
@be bound to | forcément, sans doute (« someone is bound to screen it » = quelqu'un va forcément la lire)
# ===== journal du 23/11 : calques relevés dans les traductions =====
@be one $ | ne faire qu'un (« body and sword are one » = le corps et l'épée ne font qu'un ; « we are one » = nous ne faisons qu'un ; jamais « sont un ») | \bsont un\b|\bsommes un\b
my sword @be me | mon épée, c'est moi (jamais « mon épée suis moi ») | épée suis moi
retard | débile, abruti (insulte ; jamais « retardataire ») | retardataire
no you don't | mais non, n'importe quoi (on dément ; jamais « non, tu ne … pas ») | ^\W*non, tu ne
at your place | chez toi (jamais « à ton endroit ») | (à|a) (ton|votre) endroit
at my place | chez moi (jamais « à mon endroit ») | (à|a) mon endroit
just by looking | rien qu'en regardant, d'un simple coup d'œil
with smithing | par la forge, grâce à la forge (jamais « avec le forgeron ») | avec le forgeron
# ===== journal du 27/11 (13 œuvres, 12 000 bulles) : calques relevés =====
i'll/we'll/will/gonna/i'm/must ~make sure to | ne pas manquer de, veiller à ; souvent à ne pas traduire (« I'll make sure to teach him a lesson » = je vais lui donner une bonne leçon ; jamais « m'assurer de ») | m'assurer de|m'assurerai de|t'assurer de|s'assurer de
i'll/we'll/will/gonna ~make sure that/you/he/she/they/we/it/i/the | veiller à ce que, faire en sorte que (« I'll make sure you understand » = je vais te le faire comprendre ; jamais « m'assurer que ») 
@be at it again | ça le reprend, il remet ça, ça recommence | (est|sont) à nouveau
dead to me today | menace : « you're dead to me today » = aujourd'hui, t'es un homme mort | mort pour moi
what's the point | à quoi bon | quel est le point
in a nutshell | en résumé, en deux mots | coquille|noix
for short | en abrégé, pour faire court | pour court
~give it * all | se donner à fond, faire tout son possible | ton tout|votre tout
~put * all into | tout donner pour, s'investir à fond dans | ton tout|votre tout
~mess with the wrong | s'en prendre à la mauvaise personne (« you messed with the wrong person » = tu t'es attaqué à la mauvaise personne) | mêlé de
~mess with | embêter, chercher des noises à, s'en prendre à ; perturber (« messed with her development » = a perturbé son développement)
~mess around | faire l'imbécile, faire n'importe quoi (« stop messing around » = arrête tes bêtises)
messed up | tordu, n'importe quoi, grave (« this is messed up » = c'est tordu)
~make ends meet | joindre les deux bouts | fins de mois
a different breed | d'une autre trempe, d'un autre calibre | autre espèce
~let it go | laisse tomber, passe à autre chose | laisse juste ça
~hold it in | se retenir, tout garder pour soi
be my guest | je t'en prie, fais comme bon te semble
~screw you/him/her/them/this/that/it | va te faire voir, au diable (« screw this » = j'en ai marre de tout ça) | \bviss
my bad | désolé, c'est ma faute
^ big deal | (ironique) la belle affaire, et alors ?
no big deal | ce n'est rien, pas de quoi en faire une histoire
a big deal | une affaire importante, quelque chose d'important (« it's not a big deal » = ce n'est pas grave)
what's the big deal | où est le problème ?, qu'est-ce que ça peut faire ?
on the off chance | au cas où
funny business | entourloupe, coup fourré (« don't pull any funny business » = pas d'entourloupe, ne tente rien) | drôles? d'affaires?
i dare you | essaie un peu, chiche
~watch your mouth/tongue/language | surveille ton langage, fais attention à ce que tu dis | surveille (ta|votre) (langue|bouche)
cut it out | arrête ça, ça suffit
out of nowhere | de nulle part, sans crier gare
so be it | soit, qu'il en soit ainsi
i'm all ears | je suis tout ouïe, je t'écoute
can't be helped | on n'y peut rien, tant pis | être aidé
in charge of | chargé de, responsable de | donner la charge
what a waste | quel gâchis
~serve * right | bien fait pour lui, bien fait pour toi | sert (bien|juste)
i'm on it | je m'en occupe, j'y vais
~go easy on | y aller doucement avec, ménager
no hard feelings | sans rancune
~get some nerve | avoir du culot, ne pas manquer d'air
once and for all | une bonne fois pour toutes | une fois et pour tout
@be up to you | c'est toi qui vois, à toi de voir | jusqu'à toi
~leave it up to you | s'en remettre à toi, te laisser décider | jusqu'à toi
bring it on | amène-toi, vas-y, je t'attends
get lost | dégage, fiche le camp (« so we don't get lost » = pour ne pas nous perdre)
^ beat it | dégage, file | bats-le
hell of a | un sacré, une sacrée (« a hell of a sleep talk » = sacré rêve que tu fais là) | enfer d'un
by any chance | par hasard, des fois (en fin de question)
in no time | en un rien de temps
grow up | ordre = grandis un peu, sois adulte ; « when I grow up » = quand je serai grand ; « grow up to be » = devenir
~have a point | avoir raison, ne pas avoir tort
what's up | ça va ?, quoi de neuf ? ; « what's up with X » = qu'est-ce qu'il a, X ? | qui se passe avec
^ beats me | aucune idée, j'en sais rien
~come to my/your/his/her/their senses | reprendre ses esprits, revenir à la raison
~step aside | écarte-toi, pousse-toi
~back off | recule, lâche-moi
knock it off | arrête, ça suffit
~look down on | mépriser, regarder de haut
~look up to | admirer, prendre pour modèle
~show up | se pointer, venir, se montrer
~run out of | ne plus avoir de, être à court de
fair enough | d'accord, c'est juste, de bonne guerre
cheesy | ringard, cucul
cringe | gênant, la honte
~sleep in so/late/till/until/today/tomorrow | faire la grasse matinée
~sleep in $ | faire la grasse matinée
who cares | on s'en fiche, qu'importe (« who cares about friends » = les amis, on s'en fiche) | qui s'en fout|qui se soucie de
got to be kidding | tu plaisantes ?, c'est une blague ?
gotta be kidding | tu plaisantes ?, c'est une blague ?
here we go | c'est parti ; « here we go again » = et c'est reparti
there you go | et voilà, tiens
piss off | dégage, fous le camp | te fâcher
pissed off | en rogne, furax ; « I'm getting pissed off » = ça commence à m'énerver
keep it down | moins fort, baisse d'un ton, chut | baissez tomber
long time no see | ça fait longtemps
get real | redescends sur terre, sois réaliste
spare me | pitié, épargne-moi ; « spare me the details » = épargne-moi les détails
give me a break | lâche-moi, fiche-moi la paix
time's up | c'est l'heure, le temps est écoulé
nice try | bien essayé
no offense | sans vouloir te vexer
suit yourself | comme tu veux, à ta guise
thank god/goodness/heavens | Dieu merci, heureusement
rest in peace | repose en paix
go to hell | va au diable, va en enfer
what the heck | mais qu'est-ce que, bon sang
what the heck is wrong with | qu'est-ce qui te prend, qu'est-ce que tu as | ne va pas avec
holy crap/shit/cow/moly | la vache, bon sang, putain (selon le ton)
^ holy $ | « HOLY... » seul = la vache..., ça alors... (jamais « saint ») | ^\W*saint\b
geez/jeez | « oh, geez » = oh là là, purée ; agacement = franchement, enfin
damn it | merde, bon sang, zut
dammit | merde, bon sang, zut
loser | insulte = minable, pauvre type, loser ; compétition = perdant | perded
~go ahead and | vas-y, ne te gêne pas (« go ahead and reject me » = vas-y, rejette-moi) | allez-vous
~figure * out | comprendre, trouver, deviner
~turn out to/that | s'avérer, se révéler (« what his flesh and blood turned out to be » = ce qu'est devenu son propre fils)
it ~turn out | il s'avère que, en fait
~catch up on | rattraper (son retard dans)
~get along | s'entendre
~freak out | paniquer, péter un câble
whatever the reason | quelle que soit la raison | quelle que que
lower your eyes | baisse les yeux | abaisse
~have a seat | assieds-toi, installe-toi
you're home | tu es rentré ? (de retour à la maison)
~drag and drop | glisser-déposer | corvée
burden | fardeau, poids (jamais « fard ») | \bfard\b
annihilation | anéantissement | annulation
great eyes | de beaux yeux | grands yeux
~acknowledge | reconnaître, admettre ; « acknowledged » (réponse) = compris, bien reçu | accus\w* réception
stage clear | niveau terminé, étape réussie
advent | avènement (« Advent Dungeon » = donjon de l'Avènement ; jamais « aventure ») | aventure
go transfer | change d'école, va dans une autre école | va te transférer
~get on * nerves | taper sur les nerfs, agacer
^ i am $ | « I am. » en réponse à « Are you…? » = oui (jamais « je suis ») | ^\W*je suis\W*$
^ i'm not $ | « I'm not. » en réponse = non, pas du tout (jamais « je ne suis pas » seul) | ^\W*je ne suis pas\W*$
~lose my/your/his/her/their cool | perdre son sang-froid
it's all over $ | c'est fini, tout est fini
it's all over now | c'est fini, tout est fini
~have it out with | s'expliquer avec, régler ses comptes avec
~get even $ | se venger, rendre la monnaie de sa pièce
~call * names | insulter, traiter de tous les noms
~walk all over me/you/him/her/us/them | marcher sur les pieds de, traiter comme un paillasson
~make fun of | se moquer de
~pick on | s'en prendre à, harceler
~hang out | traîner, passer du temps
~look out for | veiller sur ; faire attention à
~get * hopes up | se faire des illusions, trop espérer
~stand a chance | avoir une chance (« you don't stand a chance » = tu n'as aucune chance)
~stand up to | tenir tête à
~cover for | couvrir (quelqu'un), remplacer
~back up | soutenir ; reculer ; « backup » = renforts
~take * word for it | croire sur parole
~mind * own business | se mêler de ses affaires
~butt out | ne pas s'en mêler
~sell out | trahir, se vendre
~pass out | s'évanouir
~throw up | vomir
~work out | marcher, s'arranger ; s'entraîner
~put up a fight | se défendre, résister
~beat * up | tabasser, passer à tabac
~knock * out | assommer, mettre K.-O.
~bump into | tomber sur, croiser
~run into you/him/her/them/me/us/each | tomber sur, croiser
~fill in for | remplacer
~catch * off guard | prendre au dépourvu
~let * off the hook | laisser filer, ne pas punir
~cut * slack | être indulgent avec, lâcher la bride à
~keep my/your/his/her/our/their word | tenir parole
~break my/your/his/her/our/their promise | manquer à sa promesse
~owe * an apology | devoir des excuses à
~save my/your/his/her/their breath | ne pas se fatiguer, garder sa salive
~bite * head off | envoyer balader, rembarrer
~rub it in | retourner le couteau dans la plaie, en rajouter
~play along | entrer dans le jeu, jouer le jeu
~play dirty | jouer sale, tricher
~hit on me/her/him/you/girls/women/guys | draguer
~ask me/you/him/her out $ | inviter à sortir
~ask me/you/him/her out on/to/for | inviter à sortir
~break up with | rompre avec, quitter
~cheat on me/you/him/her | tromper
~stand me/him/her/you/them/us up | poser un lapin à
~fall apart | s'effondrer, tomber en morceaux
~blow * up | faire exploser ; s'emporter
~burst into tears | fondre en larmes
~calm down | calme-toi, du calme
~cheer up | courage, remonte-toi le moral
~shut * up | taire, faire taire ; « shut up » = tais-toi, la ferme
~zone out | être dans la lune
~black out | perdre connaissance
~doze off | s'assoupir
punk | insulte : petit voyou, petite frappe, sale gosse (« you little punk » = espèce de petit voyou)
i don't mind | ça ne me dérange pas, ça m'est égal (« I don't mind an old shack » = une vieille cabane, ça ne me dérange pas) | pas d'objection
don't mind me | faites comme si je n'étais pas là, ne faites pas attention à moi
twofold | au double, deux fois plus
tenfold | au décuple, dix fois plus (jamais « au centuple », qui veut dire cent) | centuple
hundredfold | au centuple
~marry | épouser (« marry me » = m'épouser ; « get married » = se marier ; jamais « m'a marié ») | (?:m|t)['’](?:a|as|avait|aurait|ont)(?:-t-(?:il|elle))? mariée?\b
what a headache | quelle galère, quel casse-tête | mal à la tête
wronged me/you/him/her/them/us | faire du tort à, se montrer injuste envers | tortur
~make eye contact | croiser le regard | contact des yeux|faire contact
some random | un … quelconque, un inconnu (« some random kid » = un gamin sorti de nulle part, un gamin quelconque)
in other words | autrement dit, en d'autres termes | en d'autres mots
~see myself out | je connais le chemin, je vous laisse
~take cover | se mettre à l'abri, se réfugier
what's gotten into | qu'est-ce qui lui prend ?, qu'est-ce qui t'arrive ?
~get the hang of | prendre le coup de main
~go missing | disparaître
~keep an eye on | surveiller (« that's who we're here to keep an eye on » = c'est lui qu'on est venus surveiller)
~keep up with | suivre (le rythme de)
~catch up | rattraper, rejoindre
~come up | arriver, se présenter ; « come up with » = trouver, imaginer
~let me guess | laisse-moi deviner
for real | sérieux ?, pour de vrai
no longer | ne plus
used to | avant, autrefois (imparfait) ; « be used to » = avoir l'habitude de | utilisé à
~make sense of | comprendre, s'y retrouver dans
to be honest | pour être honnête, à vrai dire
what's more | en plus, qui plus est
in the first place | en fin de question : au juste, de toute façon (« why did you come in the first place? » = pourquoi es-tu venu, au juste ?) ; en tête de phrase : en premier lieu
# ===== journal du 12/12 (Myst Might Mayhem, Tang Clan, Murim Psychopath) : calques et faux amis relevés =====
~sweet-talk | baratiner, embobiner (jamais « draguer », qui veut dire séduire) | \bdragu
sweet talk/talking/talks | baratin, baratiner, embobiner (jamais « draguer ») | \bdragu
of yours | « that energy of yours » = cette énergie que tu as, ton énergie ; « a friend of yours » = un de tes amis (jamais « de la tienne », « de la vôtre ») | de la (vôtre|tienne)|\bdu (vôtre|tien)\b
of mine | « a friend of mine » = un de mes amis, un ami à moi (jamais « de la mienne », « du mien ») | de la mienne|\bdu mien\b
my name @be | je m'appelle (jamais « mon nom est ») | mon nom est
your name @be | tu t'appelles, vous vous appelez (jamais « ton nom est ») | (ton|votre) nom est
follower/followers of | adepte de, fidèle de (jamais « suiveur ») | suiveur
~turn back | faire demi-tour, rebrousser chemin (un ordre : « faites demi-tour ! » ; jamais « retourne » seul)
~pay * respects to | saluer, présenter ses respects à (« we pay our respects to the Leader » = nous saluons le chef) | rend\w* (nos|vos|ses|mes|leurs) hommages
more than * can handle | trop fort pour, au-dessus des moyens de (« you are more than he can handle » = il n'est pas de taille face à toi) | plus que ce que .{0,30}(gérer|supporter)
~throw * into turmoil | mettre sens dessus dessous, bouleverser | en émoi
skill/skills | selon le contexte : talent, art, maîtrise, technique (« his acupuncture skills are amazing » = son art de l'acupuncture est prodigieux ; « my skills are meager » = mon talent est bien modeste) ; dans une fenêtre de jeu ou de système : compétence
though $ | en fin de phrase : pourtant, quand même, mais (« my name is Jin, though » = pourtant, je m'appelle Jin ; jamais « cependant » en fin de phrase) | ,\s*cependant\W*$
it can only be | ça ne peut être que, c'est forcément
incident site/scene | lieu de l'incident (jamais « site d'incident ») | site d'incident
turn of events | tournure des événements, retournement de situation | tournant
^ i must've/must ? been | je devais être, j'ai dû être (passé ; jamais « je dois être ») | ^\W*je dois être
must have been/gone/done/seen/known | a dû être, a dû…, devait… (passé ; « it must have been forged by a master » = elle a dû être forgée par un maître ; jamais « doit avoir été ») | doi\w* avoir été
must've been/gone/done/seen/known | a dû être, a dû…, devait… (passé ; jamais « doit avoir été ») | doi\w* avoir été
significant | important, considérable (jamais « significatif » pour dire important) | significati
~court death | chercher la mort (« you're courting death! » = tu cherches la mort !) | courtis
~seek death | chercher la mort
~know your place | rester à sa place (« know your place! » = reste à ta place !) | conna\w* (ta|votre) place
what's with | c'est quoi, ce… ? (« what's with that look? » = c'est quoi, ce regard ?) ; « what's with you? » = qu'est-ce qui te prend ? | qu'est-ce qui est avec
@be done for | être fichu, être perdu (« we're done for » = on est fichus) | (sommes|suis|es|est|êtes|sont) faits? pour
~screw up | tout gâcher, se planter, faire une bêtise | \bviss
^ no way | selon le ton : pas possible !, c'est pas vrai ! ; refus : hors de question, pas question
^ come on | selon le ton : allez !, voyons !, enfin ! | \bviens (sur|dessus)
~hold out | tenir bon, résister (« you're holding out well » = tu tiens bien le coup)
@be at work | selon le sens : être à l'œuvre (« the Leader is at work » = le chef est à l'œuvre) ; avoir un emploi : être au travail
~beat it into * head | faire entrer dans le crâne
~snap out of it | reprendre ses esprits (« snap out of it! » = reprends-toi !, réveille-toi !)
~lose face | perdre la face
save face | sauver la face
~have a death wish | vouloir mourir (« do you have a death wish? » = tu veux mourir ?)
in the name of keeping/protecting/watching/monitoring/helping/guarding/maintaining/preserving/investigating/training/searching | sous prétexte de, sous couvert de (« in the name of keeping an eye on them » = sous prétexte de les surveiller) | au nom de \w+er\b
# ===== titres, rangs et termes d'arts martiaux =====
eldest young master | jeune maître aîné (le fils aîné) | plus jeune maître|plus âgé des jeunes
young lady | jeune demoiselle, mademoiselle
your lordship | Votre Seigneurie (jamais « votre seigneur ») | \b(ton|votre) seigneur\b
his/her lordship | Sa Seigneurie (jamais « Votre Seigneurie » ni « son seigneur ») | votre seigneurie|\bson seigneur\b
senior brother | grand frère d'armes, aîné | senior
junior brother | petit frère d'armes, cadet | junior
senior sister | grande sœur d'armes | senior
junior sister | petite sœur d'armes | junior
martial brother | frère d'armes
martial sister | sœur d'armes
martial uncle | oncle d'armes
senior | aîné, vénérable (titre d'arts martiaux) | \bsenior\b
junior | cadet (titre d'arts martiaux) | \bjunior\b
sect leader | chef de secte
sect master | maître de secte
alliance leader | chef de l'Alliance
association leader | chef de l'Association
clan head | chef de clan
grandmaster | grand maître
~inner energy | énergie interne
qi deviation | déviation du qi
~cultivation base | niveau de cultivation
# ===== journal du 05/12 (Tang Clan, Mont Hua) : calques, contresens et faux amis relevés =====
black eye | œil au beurre noir, coquard (« give you another black eye » = te faire un autre œil au beurre noir) | (œil|oeil) noir
~breathe * last breath | rendre son dernier souffle (« he breathed his last breath » = il a rendu son dernier souffle) | expir\w* son dernier souffle
~live up to | être à la hauteur de (« live up to my father » = être à la hauteur de mon père) | vivre à la hauteur
what took you so long | pourquoi tu as mis autant de temps ? (jamais « qu'est-ce qui t'a pris ») | qu'est-ce qui t'a pris
to think he'd/she'd/i'd/you'd/we'd/they'd/it'd | dire que (« to think he'd offer such a thing » = dire qu'il me proposerait ça ; jamais « de penser que ») | (de|à) penser qu
~come at me/you/him/her/us/them | attaquer (« come at me » = attaque-moi, viens te battre ; jamais « venir contre moi ») | (viens|venir|vienne|venez|viendrai) (encore )?contre (moi|toi|lui|elle|nous|vous|eux)
it actually ~work | ça marche vraiment, ça marche pour de bon (jamais « ça marche en fait ») | marche en fait
firsthand | en personne, directement (« let me show you firsthand » = laisse-moi te montrer en personne ; « de vive voix » veut dire oralement) | de vive voix
i'll/we'll/will/gonna * ~take care of | selon le sens : prendre soin de ; s'occuper de quelqu'un ; dans une menace, régler son compte à (« I'll take care of the beggars » dit par celui qui vient d'être battu = je vais régler leur compte à ces mendiants)
~make it | selon le sens : y arriver, réussir ; arriver à temps ; fabriquer (« this kid made it? » à propos d'un objet = c'est ce gamin qui l'a fabriqué ?)
let's see it | voyons ça, montre-moi ça (jamais « montrons-le ») | montrons
^ we're here $ | on y est, nous voilà arrivés (jamais « nous sommes là ») | ^\W*nous sommes là\W*$
how does it feel to | ça fait quoi de… ? (jamais « comment ça se fait ») | comment (ça|ca) se fait
@be a natural | être doué, avoir un don (« he's a natural » = il est doué ; jamais « il est un naturel ») | un naturel
in the lands | du pays, de la région (« the best physician in the lands » = le meilleur médecin du pays ; jamais « des terres ») | des terres
shut up already | tais-toi donc, la ferme à la fin (jamais « tais-toi déjà ») | tais-toi déjà
there's a degree to | il y a des limites à (« there's a degree to which a person can lose their mind » = il y a des limites à la folie) | il y a un degré
yes it is | réponse seule : « Oui ! », « Mais oui ! » (jamais « oui, il / elle l'est ») | (il|elle) l'est
how can that/it/this not | comment est-ce que ça peut ne pas… (« how can that not hurt? » = comment ça peut ne pas faire mal ?) | comment (ça|ca|cela) ne peut pas
~bring you/him/her/them with me | t'emmener, te ramener avec moi (« bringing you with me » = en te ramenant avec moi : c'est moi qui t'emmène) | me prenant avec (toi|lui|elle|eux)|en me prenant
physician/doctor/healer/mage/hero/dragon/demon/monster/giant/god killer | tueur de… (« X killer » = celui qui tue des X : « the physician killer » = le tueur de médecins ; jamais « le médecin tueur ») | (médecin|docteur|guérisseur|mage|héros|dragon|démon|monstre|géant|dieu)s? tueurs?
attendant | serviteur, aide de camp, intendant (faux ami : jamais « l'attendant ») | (?<!en )\battendants?\b
blessed * with | doté de, qui a reçu (« blessed me with martial talent » = m'a doté d'un talent martial ; jamais « béni avec ») | béni\w* avec
under the same master | du même maître, disciple du même maître (jamais « sous le même maître ») | sous le même maître
senpai | senpai (sans accent) | sénpai
thank good/god _ | heureusement… ; Dieu mer… (mot coupé) | merci au bon
how long @be the * line/queue | combien de temps faut-il attendre ? la file est longue ? (jamais « quelle est la file ») | quelle est la file
~become a proper | devenir un vrai… (« you've become a proper physician » = tu es devenu un vrai médecin ; rien à ajouter) | de père en fils
~wait * turn safely | attendez votre tour dans le calme, sagement (jamais « en toute sécurité ») | en toute sécurité
"""
}
