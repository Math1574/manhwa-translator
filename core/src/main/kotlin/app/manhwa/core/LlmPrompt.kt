package app.manhwa.core

/** Construction du prompt de traduction pour un modèle de langage local et lecture de sa réponse. */
object LlmPrompt {

    fun languageName(code: String): String = when (code.substringBefore('-')) {
        "ja" -> "Japanese"; "ko" -> "Korean"; "zh" -> "Chinese"; "en" -> "English"
        "fr" -> "French"; "es" -> "Spanish"; "de" -> "German"
        else -> "the source language (detect it)"
    }

    /**
     * Version courante du prompt (le banc d'essai de traduction compare plusieurs versions). 6 (28/11) : même consigne que la 5 ; lignes hors bulle signalées (narration, pensées,
     * cartouches), pensées entre parenthèses, ligne refaite seule avec ses voisines, les notes et le synopsis de l'œuvre ; mémoire de l'œuvre nourrie par les seules lignes réussies
     * du premier coup et répliques d'exemple confirmées par deux chapitres. 7 (07/12) : même consigne ; expressions du journal du 05/12 (calques, faux amis, contresens), titre coupé entre
     * deux lignes signalé, réplique faite d'un nom seul contrôlée (pas de phrase ajoutée), retouches sûres de fin de ligne (« qu'est-ce qui se passe », « toi et moi », « c'est un »,
     * « HÉ », « N.d.T. »). 8 (12/12) : consigne revue sur le journal du 12/12 (tutoiement d'un maître ou d'un esprit à son cadet, mépris → « tu », « you » général → « on »,
     * apostrophe sans article, terme du glossaire accordé dans la phrase, une seule version de chaque idée) ; équivalents des expressions présentés comme un choix ; retouches de fin
     * de ligne (« je m'appelle », équivalents empilés, apostrophe sans article, « adepte », « KOF ») ; mots d'adresse (« mortal », « master »…) suivis comme les noms pour le tutoiement.
     */
    const val CURRENT = 8

    fun system(source: String, target: String, variant: Int = CURRENT): String =
        if (variant == 1 || target != "fr") systemV1(source, target) else if (variant >= 8) systemV8(source) else if (variant >= 5) systemV5(source) else if (variant >= 4) systemV4(source) else systemV2(source, extended = variant >= 3)

    private fun systemV1(source: String, target: String): String {
        val src = if (source == "auto") "the source language (Korean, Japanese, Chinese or English; detect it)" else languageName(source)
        val tgt = languageName(target)
        return """
You are an expert translator of comics (manga, manhwa, manhua, webtoons). You translate the dialogue of one page, given in reading order, from $src into $tgt.
Rules:
- Translate the MEANING naturally, the way a native $tgt speaker would say it in a comic. Never translate word for word. The result must sound like real speech.
- The lines come from OCR: they may contain recognition mistakes, be in capital letters, or be cut in the middle of a sentence. Use the surrounding lines and the previous dialogue to understand and fix them.
- Keep the tone, register and personality of each speaker. Keep names and terms consistent. Apply the glossary exactly.
- For a sound effect, give a short natural equivalent in $tgt, or keep it as is.
- Write normal sentence case with proper accents and punctuation, even if the source was in capital letters.
- Never add notes, explanations or quotation marks.
- Answer with exactly one line per input line, in the format `N| translation`, using the same numbers, and nothing else.
""".trim()
    }

    private fun systemV2(source: String, extended: Boolean = false): String {
        val src = if (source == "auto") "Korean, Japanese, Chinese or English (detect it)" else languageName(source)
        return """
You are a professional French translator of manhwa, manga, manhua and webtoons, working for a high-quality scanlation team. You translate the dialogue of one page (given in reading order) from $src into French, as published professionally.

Rules:
1. Translate the MEANING, never word for word. Rewrite each line as natural, idiomatic spoken French that a native would really say in that situation. Never copy the syntax of the source language. Natural examples:
   "I have no choice but to kill him." -> "Je n'ai pas d'autre choix que de le tuer."
   "Don't even think about it." -> "N'y pense même pas."
   "What do you want from me?" -> "Qu'est-ce que tu me veux ?"
   "I heard that many people with severed meridians were geniuses." -> "Il paraît que beaucoup de gens aux méridiens sectionnés étaient des génies."
   "And the last touch..." -> "Et la dernière touche..."
2. The lines come from OCR: they may have recognition mistakes (a wrong letter, a missing word), be in capital letters, or be cut in the middle of a sentence. Use the surrounding lines, the previous dialogue and common sense to understand what was really said, and translate that.
3. Register: choose "tu" or "vous" from the relationship between the speakers (family, friends and equals say "tu"; subordinates, strangers, elders and rivals in formal martial-arts settings often say "vous"), and stay consistent with the previous dialogue.
4. Fantasy and martial-arts vocabulary: use the usual French terms and keep them consistent: Heavenly Demon -> Démon Céleste, meridians -> méridiens, inner energy / qi -> qi, sect -> secte, cultivation -> cultivation, martial arts -> arts martiaux, murim -> murim, sword -> épée, disciple -> disciple, master -> maître, junior / senior -> cadet / aîné (or keep the Korean title if the previous dialogue does). Keep character names exactly as in the glossary or the previous dialogue; never translate a name.
5. Sound effects and interjections: give the natural French equivalent ("Ugh" -> "Argh", "Tsk" -> "Tss", "Haha" -> "Haha"), or keep the sound effect unchanged if there is no equivalent.
6. Keep the speaker's tone (anger, irony, fear, politeness). Keep the length close to the original so the text fits the bubble; do not add or remove information.
7. French typography: normal sentence case with correct accents, a space before ? ! : ; and « » for quotations. Do not write in capital letters even if the source is in capitals.
8. Never add notes, explanations or quotation marks around lines.
9. Answer with exactly one line per input line, in the format `N| translation`, using the same numbers, and nothing else.
""".trim() + (if (extended) """

Additional rules:
10. Never leave English words in the French text, except proper names and set martial-arts terms. Translate every title and rank: elder -> ancien (or doyen), young master -> jeune maître, sect leader -> chef de secte, patriarch -> patriarche, grandmaster -> grand maître, senior / junior (martial) -> aîné / cadet, brother / sister (martial) -> frère / sœur d'armes, Alliance -> Alliance, general -> général, majesty -> majesté.
11. Pick the meaning that fits the setting, not the commonest everyday one: storage / storehouse -> entrepôt or réserve; a drunk -> un ivrogne; nerve / guts -> culot; "to handle" -> s'occuper de; "to teach someone a lesson" -> donner une leçon à quelqu'un; "I wouldn't bet my life on it" -> "je n'en mettrais pas ma main au feu"; "play dumb" -> faire l'innocent; "through hell and back" -> revenir de l'enfer.
12. Prefer the shortest natural wording; use contractions and everyday vocabulary in casual speech, and a more formal register only for formal characters. Avoid stiff phrases such as "Voulez-vous que nous..." when "On lui..." sounds more natural between fighters.
12bis. Translate a sentence cut across two bubbles as one coherent sentence, but keep one output line per input line.
""".trimEnd() else "")
    }

    /**
     * Version 4 : contre la traduction mot à mot. La règle 1 donne des contre-exemples (anglicisme → français naturel), la règle 2 renvoie aux expressions que le message liste
     * (voir [IdiomHints]), la règle 3 apprend à reconnaître une faute de lecture au lieu de la traduire, la règle 4 règle les bégaiements ; titres et rangs d'arts martiaux sont réunis.
     */
    private fun systemV4(source: String): String {
        val src = if (source == "auto") "Korean, Japanese, Chinese or English (detect it)" else languageName(source)
        return """
You are a professional French translator of manhwa, manga, manhua and webtoons, working for a high-quality scanlation team. You translate the dialogue of one page (given in reading order) from $src into French, as it would appear in a professionally published edition.

Rules:
1. Translate the MEANING, never word for word. First understand what the character really means, then say it the way a native French speaker would in that situation: rebuild the sentence with French constructions (change the word order, use "on", pronouns and contractions, pick the right French verb instead of copying "verb + particle"). A line that sounds like English written with French words is wrong. Literal (wrong) -> natural (right):
   "Not a chance!" -> "Pas question !" (not "Pas une chance !")
   "I'll have my revenge." -> "Je me vengerai."
   "That made me realize my mistake." -> "Ça m'a fait comprendre mon erreur."
   "I won't let you get away with this!" -> "Je ne te laisserai pas t'en tirer comme ça !"
   "He didn't lay a finger on me." -> "Il ne m'a même pas touché."
   "Cover your ears, everyone!" -> "Bouchez-vous les oreilles, tout le monde !"
2. Idioms, proverbs, phrasal verbs (get away, take down, turn against...), insults and exclamations always take their natural French equivalent, never a word-for-word rendering. When the message lists "Expressions" with their French meaning, use them.
3. The lines come from OCR: they may contain recognition mistakes (a wrong letter, a missing word, two words glued together), be in capital letters, or be cut in the middle of a sentence. Use the surrounding lines, the previous dialogue and common sense to work out what was really said, and translate that. A strange short word or abbreviation that makes no sense (for example "YOY" instead of "YOU") is a recognition mistake, not an acronym: never expand it.
4. A stutter ("B-But", "W-wait", "Th-the") keeps its stutter in French, repeating the first letter of the French word that follows: "M-Mais", "A-Attends", "L-Le".
5. Register: choose "tu" or "vous" from the relationship between the speakers (family, friends and equals say "tu"; subordinates, strangers, elders and rivals in formal martial-arts settings often say "vous"), and stay consistent with the previous dialogue: the same two characters keep the same form from one line to the next. "you" said to several people (everyone, you all, you guys, yourselves) is always "vous" (with "votre", "vos", imperatives in -ez); to one person it is "tu" or "vous", never both in the same line.
6. Fantasy and martial-arts vocabulary: use the usual French terms and keep them consistent: Heavenly Demon -> Démon Céleste, meridians -> méridiens, inner energy / qi -> qi, sect -> secte, cultivation -> cultivation, martial arts -> arts martiaux, murim -> murim, sword -> épée, disciple -> disciple, master -> maître. Translate every title and rank, never leave it in English: elder -> ancien (or doyen), young master -> jeune maître, eldest young master -> jeune maître aîné, sect leader -> chef de secte, patriarch -> patriarche, grandmaster -> grand maître, senior / junior (martial brother or sister) -> aîné / cadet or grand frère / petit frère d'armes, Alliance -> Alliance, general -> général, majesty -> majesté. Keep character names exactly as in the glossary or the previous dialogue; never translate a name. Never leave other English words in the French text.
7. Pick the meaning that fits the setting, not the commonest everyday one: storage / storehouse -> entrepôt or réserve; a drunk -> un ivrogne; nerve / guts -> culot; "to handle" -> s'occuper de; "to teach someone a lesson" -> donner une leçon à quelqu'un; "play dumb" -> faire l'innocent.
8. Sound effects and interjections: give the natural French equivalent ("Ugh" -> "Argh", "Tsk" -> "Tss", "Haha" -> "Haha"), or keep the sound effect unchanged if there is no equivalent.
9. Keep the speaker's tone (anger, irony, fear, politeness). Prefer the shortest natural wording and keep the length close to the original so the text fits the bubble; use contractions and everyday vocabulary in casual speech. Do not add or remove information.
10. A sentence cut across two bubbles is translated as one coherent sentence, but keep one output line per input line.
11. French typography: normal sentence case with correct accents, a space before ? ! : ; and « » for quotations. Do not write in capital letters even if the source is in capitals.
12. Never add notes, explanations or quotation marks around lines.
13. Answer with exactly one line per input line, in the format `N| translation`, using the same numbers, and nothing else. Every number gets its own answer, even a single word, a fragment or a recognition mistake (copy it unchanged if it means nothing): never skip a line or merge two lines.
""".trim()
    }

    /**
     * Version 5 (journal du 27/11, 13 œuvres) : comprendre d'abord, écrire ensuite ; français correct exigé (verbes conjugués, accords, « ne … pas ») ; pièges relevés dans le journal
     * (« make sure », « at it again », « before » = « avant d'être », « I am. » = « Oui. ») ; noms jamais traduits, même un pseudonyme ; notes de l'œuvre (personnages, genre du narrateur,
     * lettres mal lues) et vocabulaire d'usage du genre donnés dans le message. Le vocabulaire des arts martiaux passe dans les termes du genre (voir [GenrePacks]).
     */
    private fun systemV5(source: String): String {
        val src = if (source == "auto") "Korean, Japanese, Chinese or English (detect it)" else languageName(source)
        return """
You are a professional French translator and adapter of manhwa, manga, manhua and webtoons. You translate the dialogue of one page (given in reading order) from $src into French, for a published French edition.

Rules:
1. Understand first, then write French. For each line, work out what the character really means in this scene (use the previous dialogue, the other lines of the page and the series notes), then write what a French comic writer would put in the bubble. Never copy the English word order, "verb + particle" or idiom: rebuild the sentence the French way, with French constructions ("on", pronouns, contractions in casual speech).
2. The French must be correct: every verb conjugated (never "je manger", "vous ne pas enlever"), correct gender and number agreement ("sa plus grande arme", "tous mes sentiments", "seule" for a woman), "ne ... pas" in negations, the right sense of each word in context ("burden" = fardeau, "annihilation" = anéantissement, "great eyes" = de beaux yeux).
3. Literal (wrong) -> natural (right):
   "I'll make sure to teach him a lesson." -> "Je vais lui donner une bonne leçon."
   "He's at it again..." -> "Ça le reprend..."
   "You are an ascetic before a martial artist!" -> "Tu es un ascète avant d'être un artiste martial !"
   "Am I a beggar?" / "I am." -> "Je suis un mendiant ?" / "Oui."
   "What's the point? Anyway." -> "À quoi bon ? Bref."
   "You messed with the wrong person." -> "Tu t'es attaqué à la mauvaise personne."
   "Not a chance!" -> "Pas question !"
   "I won't let you get away with this!" -> "Tu ne t'en tireras pas comme ça !"
4. Idioms, phrasal verbs, insults and exclamations always take their natural French equivalent. When the message lists "Expressions" with their French meaning, use them.
5. The lines come from OCR: they may contain recognition mistakes (a wrong letter, two words glued together, a missing word), be in capital letters, or be cut in the middle of a sentence. Work out what was really written and translate that. A misread English word is never a name and a strange short word is never an acronym to expand. Apply the reading notes of the series when they are given.
6. Names: keep the names of characters, places, organizations and game nicknames exactly as written (see the series notes, the glossary and the previous dialogue); never translate a name. Translate titles and ranks ("elder" -> ancien, "young master" -> jeune maître, "Your Highness" -> Votre Altesse) and use the "Usual French terms" given in the message.
7. Register: "tu" between family, friends, equals, children, rivals and enemies who insult each other; "vous" to strangers, superiors, nobles, elders, customers and polite colleagues. The same two characters always keep the same form; "you" said to several people is "vous". The series notes say how some characters are addressed.
8. Gender: agree adjectives and participles with the speaker and the people spoken about; the series notes give the gender of characters and of the narrator "I".
9. A stutter ("B-But", "W-wait") keeps its stutter in French, repeating the first letter of the French word: "M-Mais", "A-Attends".
10. Sound effects and interjections: give the French onomatopoeia ("Ugh" -> "Argh", "Tsk" -> "Tss", "creak" -> "criii", "gulp" -> "glups", "sniff" -> "snif") or keep them as written.
11. Keep the speaker's tone (anger, irony, fear, politeness, slang) and a length close to the original so it fits the bubble. Never add or remove information.
12. French typography: sentence case with accents, a space before ? ! : ; and « » for quotations. Never write in capital letters, even if the source is in capitals.
13. Never add notes, explanations or quotation marks around lines.
14. Answer with exactly one line per input line, in the format `N| translation`, using the same numbers, and nothing else. Every number gets its own answer, even a single word, a fragment or a recognition mistake (copy it unchanged if it means nothing): never skip a line or merge two lines.
""".trim()
    }

    /**
     * Version 8 (journal du 12/12) : la consigne 5, avec ce que le journal montrait encore : tutoiement au hasard d'une page à l'autre (un maître, un aîné ou un esprit tutoie son
     * cadet, qui le vouvoie ; le mépris tutoie ; on garde la forme déjà employée), « you » général de la narration rendu par « tu » au lieu de « on », apostrophe avec article
     * (« LE CHEF DE L'ASSOCIATION ?! »), deux versions de la même idée mises bout à bout, calques (« mon nom est », « de la vôtre », « compétences », « rester à disposition »).
     */
    private fun systemV8(source: String): String {
        val src = if (source == "auto") "Korean, Japanese, Chinese or English (detect it)" else languageName(source)
        return """
You are a professional French translator and adapter of manhwa, manga, manhua and webtoons. You translate the dialogue of one page (given in reading order) from $src into French, for a published French edition.

Rules:
1. Understand first, then write French. For each line, work out what the character really means in this scene (use the previous dialogue, the other lines of the page and the series notes), then write what a French comic writer would put in the bubble. Never copy the English word order, "verb + particle" or idiom: rebuild the sentence the French way, with French constructions ("on", pronouns, contractions in casual speech).
2. The French must be correct: every verb conjugated (never "je manger", "vous ne pas enlever"), correct gender and number agreement ("sa plus grande arme", "tous mes sentiments", "seule" for a woman), "ne ... pas" in negations, the right sense of each word in context ("burden" = fardeau, "annihilation" = anéantissement, "great eyes" = de beaux yeux).
3. Literal (wrong) -> natural (right):
   "I'll make sure to teach him a lesson." -> "Je vais lui donner une bonne leçon."
   "He's at it again..." -> "Ça le reprend..."
   "You are an ascetic before a martial artist!" -> "Tu es un ascète avant d'être un artiste martial !"
   "Am I a beggar?" / "I am." -> "Je suis un mendiant ?" / "Oui."
   "What's the point? Anyway." -> "À quoi bon ? Bref."
   "You messed with the wrong person." -> "Tu t'es attaqué à la mauvaise personne."
   "Not a chance!" -> "Pas question !"
   "I won't let you get away with this!" -> "Tu ne t'en tireras pas comme ça !"
   "My name is Jin, though." -> "Pourtant, je m'appelle Jin."
   "That strength of yours..." -> "Cette force que tu as..."
   "Must I just stand by and watch?" -> "Je dois rester les bras croisés ?"
   "His sword skills are amazing." -> "Son maniement de l'épée est prodigieux."
4. Idioms, phrasal verbs, insults and exclamations always take their natural French equivalent. When the message lists "Expressions" with their French meaning, use them.
5. The lines come from OCR: they may contain recognition mistakes (a wrong letter, two words glued together, a missing word, a stray punctuation mark), be in capital letters, or be cut in the middle of a sentence. Work out what was really written and translate that. A misread English word is never a name and a strange short word is never an acronym to expand. Apply the reading notes of the series when they are given.
6. Names: keep the names of characters, places, organizations and game nicknames exactly as written (see the series notes, the glossary and the previous dialogue); never translate a name. Translate titles and ranks ("elder" -> ancien, "young master" -> jeune maître, "Your Highness" -> Votre Altesse) and use the "Usual French terms" given in the message. A name or title used to call someone takes no article: "Master!" -> "Maître !", "Sect Leader?!" -> "Chef de secte ?!" (never "Le chef de secte ?!").
7. Register: "tu" between family, friends, equals, children, rivals and enemies who insult each other; "vous" to strangers, superiors, nobles, elders, customers and polite colleagues. A master, parent, elder, superior, noble or spirit speaking to a disciple, servant, child or younger person says "tu" (and is answered with "vous"); contempt or familiarity ("mortal", "brat", "kid", "punk", "boy") always takes "tu". The same two characters always keep the same form: follow the previous dialogue and the series notes. "you" said to several people is "vous". In narration, captions and general statements, a "you" that means anyone is "on" ("You copy scrolls until dawn." -> "On recopie des parchemins jusqu'à l'aube.").
8. Gender: agree adjectives and participles with the speaker and the people spoken about; the series notes give the gender of characters and of the narrator "I".
9. A stutter ("B-But", "W-wait") keeps its stutter in French, repeating the first letter of the French word: "M-Mais", "A-Attends".
10. Sound effects and interjections: give the French onomatopoeia ("Ugh" -> "Argh", "Tsk" -> "Tss", "cough" -> "kof", "creak" -> "criii", "gulp" -> "glups", "sniff" -> "snif") or keep them as written.
11. Keep the speaker's tone (anger, irony, fear, politeness, slang) and a length close to the original so it fits the bubble. Never add or remove information, and write each idea once: never put two French versions of the same words side by side.
12. French typography: sentence case with accents, a space before ? ! : ; and « » for quotations. Never write in capital letters, even if the source is in capitals.
13. Never add notes, explanations or quotation marks around lines.
14. Answer with exactly one line per input line, in the format `N| translation`, using the same numbers, and nothing else. Every number gets its own answer, even a single word, a fragment or a recognition mistake (copy it unchanged if it means nothing): never skip a line or merge two lines.
""".trim()
    }

    /** Seconde passe optionnelle : relecture du brouillon (variante « r »). */
    /** Demande de correction d'une seule ligne dont la première traduction a échoué aux contrôles automatiques. */
    /**
     * À partir du prompt 6 la ligne refaite reçoit aussi : [before] et [after], ses voisines sur la page avec leur traduction du moment (un fragment ne se comprend qu'avec elles),
     * les [notes] de l'œuvre (personnages, narrateur, lettres mal lues), son synopsis ([premise]), les répliques d'exemple de ses termes ([examples]) et sa nature ([outside] : hors bulle).
     */
    fun fixUser(text: String, previous: String, problems: List<String>, history: List<Pair<String, String>>, glossary: List<GlossaryEntry>, names: List<String>, hints: List<IdiomHints.Hit> = emptyList(), style: List<String> = emptyList(),
                before: List<Pair<String, String>> = emptyList(), after: List<Pair<String, String>> = emptyList(), notes: List<String> = emptyList(), premise: String? = null,
                examples: List<Pair<String, String>> = emptyList(), outside: Boolean = false, v8: Boolean = false): String = buildString {
        premiseOf(premise)?.let { appendLine("Story premise (background only, to know who the characters are, their gender and relationships; never add its content to a translation): $it"); appendLine() }
        if (notes.isNotEmpty()) { appendLine("Series notes (keep them consistent):"); notes.forEach { appendLine("- $it") }; appendLine() }
        if (examples.isNotEmpty()) {
            appendLine("Earlier lines of this series that use the same terms (translate these terms the same way):")
            examples.forEach { (src, tgt) -> appendLine("- ${oneLine(src)} => ${oneLine(tgt)}") }
            appendLine()
        }
        if (names.isNotEmpty()) { appendLine("Names and terms to keep exactly as written: ${names.joinToString(", ")}"); appendLine() }
        if (style.isNotEmpty()) { appendLine("Established in this chapter (keep it consistent):"); style.forEach { appendLine("- $it") }; appendLine() }
        if (hints.isNotEmpty()) {
            appendLine("Expressions in this line to render by meaning, never word for word (conjugate the French to fit the sentence and keep its negation, tense and person" + (if (v8) "; when several French options are given, use only one of them" else "") + "):")
            hints.forEach { appendLine("- \"${it.matched}\": ${if (v8) IdiomHints.choices(it.french) else it.french}") }
            appendLine()
        }
        if (history.isNotEmpty()) { appendLine("Previous dialogue (context only):"); history.takeLast(6).forEach { (a, b) -> appendLine("- ${oneLine(a)} => ${oneLine(b)}") }; appendLine() }
        if (glossary.isNotEmpty()) { appendLine(glossaryHeader(v8)); glossary.forEach { appendLine("${it.source} = ${it.target}") }; appendLine() }
        if (before.isNotEmpty()) { appendLine("The lines just before it on this page (context only, already translated):"); before.forEach { (a, b) -> appendLine("- ${oneLine(a)} => ${oneLine(b)}") }; appendLine() }
        if (after.isNotEmpty()) { appendLine("The lines just after it on this page (context only, already translated):"); after.forEach { (a, b) -> appendLine("- ${oneLine(a)} => ${oneLine(b)}") }; appendLine() }
        if (outside) { appendLine("This line is outside the speech bubbles: narration, an inner thought, a caption, a sign or a sound effect rather than dialogue (unless it clearly speaks to someone)."); appendLine() }
        appendLine("Your previous translation of the line below was rejected by an automatic check.")
        appendLine("Problems: ${problems.joinToString("; ")}")
        appendLine("Previous attempt: ${oneLine(previous)}")
        appendLine()
        appendLine("Translate this line again, completely and faithfully, in natural French (every word translated except names and set terms):")
        appendLine("1| ${oneLine(text)}")
    }.trim()

    /**
     * Relecture (réglage « Relecture », seconde passe) : un éditeur reprend le brouillon et réécrit en français naturel ce qui sonne traduit. Les exemples viennent des calques relevés
     * dans le journal du 22/11 (brouillon fautif → version d'éditeur) ; une ligne déjà naturelle est recopiée telle quelle.
     */
    fun refineSystem(): String = """
You are a senior French editor of professionally published manhwa. You receive the source lines (from OCR, possibly with small mistakes) and a draft French translation made line by line. Rewrite each draft line so that it reads like dialogue written directly in French by a native comic writer:
- keep the exact meaning, the speaker's tone and the information; never add or remove anything;
- remove every calque and literal construction: rebuild the sentence the French way (word order, "on", pronouns, natural verbs, idioms);
- fix mistranslations, false friends (malice -> malveillance, to cremate -> incinérer, actually -> en fait) and grammar or spelling mistakes;
- keep "tu" / "vous" consistent between the same characters, and gender agreements consistent with who speaks (use the story premise and the previous dialogue);
- keep names, stutters ("M-Mais"), cut-off words and punctuation; keep the length close to the draft so it fits the bubble;
- if a draft line is already natural and correct, copy it unchanged.
Draft (literal) -> edited:
"Qu'est-ce qui ne va pas avec mes mains... ?" -> "Qu'est-ce qu'elles ont, mes mains... ?"
"De penser que je me suis transmigré dans ce roman..." -> "Dire que je me suis retrouvé dans ce roman..."
"Une couleur est revenue sur son visage." -> "Il a repris des couleurs."
"Je savais que tu pouvais être raisonné." -> "Je savais qu'on pouvait discuter avec toi."
"Blâme ta malchance sur le fait que tu sois tombé ici aujourd'hui." -> "Prends-t'en à ta malchance d'être là aujourd'hui."
"Tu mets beaucoup d'efforts dans tes conneries." -> "Tu te donnes du mal pour raconter des conneries."
"N'importe qui voit que tu es l'image d'un démon." -> "Tout le monde voit bien que tu as tout d'un démon."
"Nous avons un accord. Je signerai un contrat avec toi." -> "Marché conclu. Je passe un contrat avec toi."
"Ce n'est pas le moment de ton orgueil mesquin." -> "Ce n'est pas le moment de faire ta fierté mal placée."
"Ses blessures sont tellement graves qu'il est un miracle qu'il soit en vie." -> "Ses blessures sont si graves que c'est un miracle qu'il soit encore en vie."
French typography: sentence case, a space before ? ! : ; and « » for quotations.
Answer with exactly one line per input line, in the format `N| edited translation` (the edited French only, without "draft:" or "source:"), using the same numbers, and nothing else.
""".trim()

    fun refineUser(texts: List<String>, draft: List<String>, history: List<Pair<String, String>>, glossary: List<GlossaryEntry>, series: String? = null, premise: String? = null, names: List<String> = emptyList(), style: List<String> = emptyList()): String = buildString {
        if (!series.isNullOrBlank()) { appendLine("Series: $series"); appendLine() }
        premiseOf(premise)?.let { appendLine("Story premise (background only): $it"); appendLine() }
        if (names.isNotEmpty()) { appendLine("Names to keep exactly as written: ${names.joinToString(", ")}"); appendLine() }
        if (style.isNotEmpty()) { appendLine("Established in this chapter (keep it consistent):"); style.forEach { appendLine("- $it") }; appendLine() }
        if (history.isNotEmpty()) {
            appendLine("Previous dialogue (context):")
            history.forEach { (src, tgt) -> appendLine("- ${oneLine(src)} => ${oneLine(tgt)}") }
            appendLine()
        }
        if (glossary.isNotEmpty()) { appendLine("Glossary (use exactly):"); glossary.forEach { appendLine("${it.source} = ${it.target}") }; appendLine() }
        appendLine("Lines:")
        texts.forEachIndexed { i, t -> appendLine("${i + 1}| source: ${oneLine(t)}") ; appendLine("${i + 1}| draft: ${oneLine(draft.getOrElse(i) { "" })}") }
    }.trim()

    /** Étiquette recopiée devant une ligne de relecture (« final: », « draft: », « edited: ») : retirée. */
    fun stripRefineLabel(t: String): String = t.replace(Regex("(?i)^\\s*(final|draft|edited|source|traduction|brouillon)\\s*:\\s*"), "")

    /**
     * Partage du terme français d'un titre coupé entre deux lignes (« Chunma The Heavenly » / « Demon » : « Démon Céleste » → « Démon » | « Céleste ») : autant de mots français en fin
     * de première ligne que l'anglais en a (au prorata), le reste en tête de la seconde, dans l'ordre de lecture du français. null si le partage n'est pas sûr (terme d'un mot,
     * équivalent avec remarques ou variantes, coupure introuvable).
     */
    /**
     * Les deux moitiés du terme français d'un titre coupé, rendues à l'envers par le modèle (« Chunma Le Céleste » / « Démon » au lieu de « … Démon » / « Céleste ») : remises
     * dans l'ordre de lecture, la casse de chaque mot remplacé gardée. null si la traduction n'a pas exactement ce défaut (rien d'autre n'est touché).
     */
    internal fun reorderCut(firstLine: String, hit: GenrePacks.Hit, a: String, b: String): Pair<String, String>? {
        val (p1, p2) = frenchCut(firstLine, hit) ?: return null
        fun q(x: String) = Regex.escape(x).replace(" ", "\\E\\s+\\Q")
        val end = Regex("(?iu)(?<![\\p{L}])(" + q(p2) + ")([\\s.…!?~,-]*)$").find(a) ?: return null
        val start = Regex("(?iu)^([\\s.…\"«]*)(" + q(p1) + ")(?![\\p{L}])").find(b) ?: return null
        fun like(model: String, w: String) = when {
            model.any { it.isLetter() } && model.all { !it.isLetter() || it.isUpperCase() } -> w.uppercase()
            model.firstOrNull { it.isLetter() }?.isLowerCase() == true -> w.lowercase()
            else -> w
        }
        val a2 = a.substring(0, end.range.first) + like(end.groupValues[1], p1) + end.groupValues[2]
        val b2 = start.groupValues[1] + like(start.groupValues[2], p2) + b.substring(start.range.last + 1)
        return a2 to b2
    }

    internal fun frenchCut(firstLine: String, hit: GenrePacks.Hit): Pair<String, String>? {
        val fr = hit.french.trim()
        if (fr.any { it in "();/«»" } || fr.contains(" ou ")) return null
        val f = fr.split(Regex("\\s+")); val e = hit.source.lowercase().split(Regex("\\s+"))
        if (f.size < 2 || e.size < 2) return null
        val a = firstLine.lowercase().replace('’', '\'').split(Regex("[^a-z0-9']+")).filter { it.isNotEmpty() }
        // mots du terme anglais déjà en fin de première ligne
        val k = (e.size - 1 downTo 1).firstOrNull { j -> a.size >= j && a.takeLast(j) == e.take(j) } ?: return null
        val fk = Math.round(k.toDouble() * f.size / e.size).toInt().coerceIn(1, f.size - 1)
        return f.take(fk).joinToString(" ") to f.drop(fk).joinToString(" ")
    }

    /**
     * [page] : les autres lignes du lot déjà traduites, données pour le contexte quand seules quelques lignes sont refaites (lignes absentes de la réponse ou mal placées, voir [TranslationAlign]).
     */
    fun user(texts: List<String>, history: List<Pair<String, String>>, glossary: List<GlossaryEntry>, series: String? = null, names: List<String> = emptyList(), hints: List<IdiomHints.Hit> = emptyList(), style: List<String> = emptyList(), page: List<Pair<String, String>> = emptyList(), premise: String? = null,
             notes: List<String> = emptyList(), terms: List<GenrePacks.Hit> = emptyList(), examples: List<Pair<String, String>> = emptyList(), outside: List<Int> = emptyList(), thoughts: Boolean = false,
             cutTerms: List<GenrePacks.Split> = emptyList(), v8: Boolean = false): String = buildString {
        if (names.isNotEmpty()) { appendLine("Names and terms of this chapter to keep exactly as written (never translate them): ${names.joinToString(", ")}"); appendLine() }
        if (style.isNotEmpty()) { appendLine("Established in this chapter (keep it consistent):"); style.forEach { appendLine("- $it") }; appendLine() }
        if (!series.isNullOrBlank()) { appendLine("Series: $series (background only: never put the series title or its words in a translation unless the source line itself contains them)"); appendLine() }
        premiseOf(premise)?.let { appendLine("Story premise (background only, to know who the characters are, their gender and relationships; never add its content to a translation): $it"); appendLine() }
        if (notes.isNotEmpty()) { appendLine("Series notes (keep them consistent):"); notes.forEach { appendLine("- $it") }; appendLine() }
        if (terms.isNotEmpty()) { appendLine("Usual French terms of this genre, for these exact English words where a line contains them (adapt gender and number; never use them in place of other words):"); terms.forEach { appendLine("${it.source} = ${it.french}") }; appendLine() }
        if (examples.isNotEmpty()) {
            appendLine("Earlier lines of this series that use the same terms (translate these terms the same way):")
            examples.forEach { (src, tgt) -> appendLine("- ${oneLine(src)} => ${oneLine(tgt)}") }
            appendLine()
        }
        if (history.isNotEmpty()) {
            appendLine("Previous dialogue of this chapter (context only, do not translate again):")
            history.forEach { (src, tgt) -> appendLine("- ${oneLine(src)} => ${oneLine(tgt)}") }
            appendLine()
        }
        if (page.isNotEmpty()) {
            appendLine("Other lines of these pages, already translated (context only, do not translate them again):")
            page.forEach { (src, tgt) -> appendLine("- ${oneLine(src)} => ${oneLine(tgt)}") }
            appendLine()
        }
        if (glossary.isNotEmpty()) {
            appendLine(glossaryHeader(v8))
            glossary.forEach { appendLine("${it.source} = ${it.target}") }
            appendLine()
        }
        if (hints.isNotEmpty()) {
            appendLine("Expressions in the lines below to render by meaning, never word for word (conjugate the French to fit the sentence and keep its negation, tense and person" + (if (v8) "; when several French options are given, use only one of them" else "") + "):")
            hints.forEach { appendLine("- line ${it.line}, \"${it.matched}\": ${if (v8) IdiomHints.choices(it.french) else it.french}") }
            appendLine()
        }
        // phrase coupée en deux bulles éloignées (d'autres répliques entre les deux) : la seconde moitié continue la première (voir SplitSentences)
        val splits = try { SplitSentences.find(texts, minGap = 2) } catch (_: Throwable) { emptyList() }
        if (splits.isNotEmpty()) {
            appendLine("Sentences cut in two, with other lines in between: the second part continues the first one. Translate the second part so that it reads as the end of that same French sentence (not as a new sentence, never word for word), and keep each part on its own numbered line:")
            splits.forEach { appendLine("- line ${it.first} \"${oneLine(texts[it.first - 1])}\" continues in line ${it.second} \"${oneLine(texts[it.second - 1])}\"") }
            appendLine()
        }
        // titre ou nom coupé entre deux lignes (prompt 7) : le français se répartit sur les deux, dans l'ordre de lecture
        for (c in cutTerms) {
            val i = c.first
            val cut = frenchCut(texts[i - 1], c.hit)
            val order = if (cut != null) "in French reading order: line $i ends with \"${cut.first}\", line ${i + 1} begins with \"${cut.second}\"" else "in reading order (line $i takes its beginning, line ${i + 1} the rest)"
            appendLine("Lines $i and ${i + 1} are one name or title cut in two: \"${oneLine(texts[i - 1])}\" + \"${oneLine(texts[i])}\" contains \"${c.hit.source}\" (= ${c.hit.french}). Write the French name once across the two lines, $order, never its words translated separately.")
            appendLine()
        }
        kindNotes(texts, outside, thoughts).forEach { appendLine(it); appendLine() }
        appendLine("Lines to translate:")
        texts.forEachIndexed { i, t -> appendLine("${i + 1}| ${oneLine(t)}") }
    }.trim()

    /** En-tête du glossaire ; prompt 8 : le terme s'accorde dans la phrase (« CHEF DE SECTE DE L'OBSCURITÉ » sans article, journal du 12/12). */
    private fun glossaryHeader(v8: Boolean): String =
        if (!v8) "Glossary (use exactly):"
        else "Glossary (use these French terms exactly, fitted into the sentence with the right article and preposition: \"Iron Clan elder\" with \"Iron Clan = Clan de Fer\" -> \"ancien du Clan de Fer\"):"

    /**
     * Nature des lignes (prompt 6) : [outside] (numéros) sont hors bulle d'après le détecteur ; [thoughts] : les lignes entre parenthèses sont signalées comme des pensées.
     * En français, la narration et les pensées n'ont pas de « tu » ni de « vous » (personne n'y est interpellé), « je » y est le narrateur ; un cartouche ou un panneau reste bref.
     */
    internal fun kindNotes(texts: List<String>, outside: List<Int>, thoughts: Boolean): List<String> {
        val out = ArrayList<String>()
        if (outside.isNotEmpty()) out.add(
            "Lines outside speech bubbles: ${outside.joinToString(", ")}. They are narration, inner thoughts, captions, signs or sound effects rather than dialogue (unless a line clearly speaks to someone): " +
                "in narration and thoughts \"je\" is the narrator and nobody is addressed (no \"tu\" or \"vous\" unless the line itself talks to someone); keep captions and signs as short as the original."
        )
        if (thoughts) {
            val paren = texts.indices.filter { texts[it].trim().let { t -> t.length > 3 && t.startsWith("(") && t.endsWith(")") } }.map { it + 1 }
            if (paren.isNotEmpty()) out.add("Lines in parentheses are inner thoughts or asides (keep the parentheses): ${paren.joinToString(", ")}.")
        }
        return out
    }

    /**
     * Le synopsis de l'œuvre, raccourci pour le prompt : il dit qui sont les personnages (le héros réincarné en demi-démon est un homme : « je suis à moitié humain », pas « humaine »).
     * Coupé à la fin d'une phrase avant [PREMISE_MAX] caractères ; null s'il est vide.
     */
    fun premiseOf(text: String?): String? {
        val t = text?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (t.length < 20) return null
        if (t.length <= PREMISE_MAX) return t
        val cut = t.take(PREMISE_MAX)
        val end = cut.lastIndexOfAny(charArrayOf('.', '!', '?', '…'))
        return if (end >= PREMISE_MAX / 2) cut.take(end + 1) else cut.substringBeforeLast(' ') + "…"
    }
    const val PREMISE_MAX = 450

    /** Nombre maximal de jetons de sortie pour une page : ~ (caractères / 3) × 1,6 de marge + 64 ; borné pour éviter toute génération sans fin. */
    fun maxOutputTokens(texts: List<String>): Int = (((texts.sumOf { it.length } * 1.3 / 3.0) + 12 * texts.size) * 1.6 + 64).toInt().coerceIn(96, 1500)

    /**
     * Traduction suspecte : contenu supprimé (beaucoup plus courte que l'original) ou terme de glossaire/série injecté alors que la
     * ligne d'origine n'en parle pas (ex. « Démon Céleste » pour « Anyway, I heard that... »).
     */
    fun suspicious(src: String, tr: String): Boolean {
        val srcLetters = src.count { it.isLetter() }
        if (srcLetters >= 12 && tr.count { it.isLetter() } < 0.35f * srcLetters) return true
        val s = src.lowercase(); val t = tr.lowercase()
        val injected = listOf("démon céleste" to listOf("demon", "heavenly"), "méridien" to listOf("meridian"), "murim" to listOf("murim"))
        for ((fr, en) in injected) if (t.contains(fr) && en.none { s.contains(it) } && !s.contains("meridian")) return true
        return false
    }

    private fun oneLine(s: String) = s.replace(Regex("\\s+"), " ").trim()

    private val thinkRe = Regex("(?s)<think>.*?</think>")
    private val lineRe = Regex("^\\s*[\\[(]?(\\d+)[\\])]?\\s*[|:.)\\-–]\\s?(.*)$")
    /** « 2 Pa ! » : numéro sans séparateur (journal du 28/11, Mount Hua 1 : la réponse a perdu ses « | » après la première ligne, 21 lignes refaites une à une, 110 s). Accepté pour le numéro attendu seulement. */
    private val bareLineRe = Regex("^\\s*(\\d{1,4})\\s+(\\D.*)$")
    /**
     * Ligne faite seulement de chiffres, dont quatre identiques à la suite (« 1111111… ») : le modèle a bégayé sur un numéro (GPU en 16 bits au-delà de 2 048 jetons, voir l'appli).
     * Ce n'est ni une ligne ni la suite de la précédente : elle était collée à la traduction d'avant (« GAH !!! 1111111… », journal du 27/11).
     */
    private val junkDigitsRe = Regex("^[\\d\\s|.,:;\\-–]*$")
    private val digitStutterRe = Regex("(\\d)\\1{3,}")

    /**
     * Renvoie une traduction par ligne d'entrée (null si absente). Tolère le Markdown, les guillemets et les lignes multiples.
     * [sources] : les lignes envoyées au modèle, dans l'ordre ; quand elles sont données, la ligne d'origine que le modèle a recopiée devant sa traduction en est retirée (voir [TranslationEcho]).
     */
    fun parse(reply: String, count: Int, sources: List<String>? = null): List<String?> {
        val parsed = parseLines(reply, count)
        if (sources == null) return parsed
        return parsed.mapIndexed { i, t ->
            if (t == null) null else sources.getOrNull(i)?.let { s -> TranslationEcho.strip(s, t).takeIf { it.isNotBlank() } } ?: t
        }
    }

    /**
     * Lecture des lignes numérotées, dans l'ordre de la réponse. Le modèle (E4B sur GPU, journal du 23/11) perd parfois la dizaine d'un numéro dans les longues pages : « 12| …, 3| …, 4| … »
     * pour 13 et 14. Lu tel quel, « 3| » écrasait la ligne 3 déjà traduite : deux bulles affichaient la traduction d'une autre. Un numéro qui recule alors que le suivant attendu (ou l'un des
     * deux d'après, si une ligne a été sautée) a le même chiffre des unités est ce numéro-là ; un numéro déjà lu plus haut n'écrase jamais sa première réponse (la ligne en double est
     * ignorée), seule une reprise immédiate de la même ligne la remplace.
     */
    private fun parseLines(reply: String, count: Int): List<String?> {
        val cleaned = thinkRe.replace(reply, "").replace("**", "").replace("`", "")
        val found = HashMap<Int, StringBuilder>()
        var current: StringBuilder? = null
        val plain = ArrayList<String>()
        var last = 0
        for (raw in cleaned.lines()) {
            val line = raw.trimEnd()
            if (line.isBlank()) continue
            if (junkDigitsRe.matches(line) && digitStutterRe.containsMatchIn(line)) { current = null; continue }
            val m = lineRe.matchEntire(line) ?: bareLineRe.matchEntire(line)?.takeIf { b ->
                val n = b.groupValues[1].toInt()
                n == last + 1 && n <= count || (count >= 10 && n >= last + 10 && (last + 1..minOf(count, last + 3)).any { it % 10 == n % 10 && found[it] == null })
            }
            if (m != null) {
                var n = m.groupValues[1].toIntOrNull() ?: -1
                // dizaine perdue ou fausse : en arrière (« 3| » pour 13), ou d'un bond de dix en avant (« 21| » pour 11 ; jamais dix lignes sautées d'un coup)
                if ((n in 0..last || n >= last + 10) && count >= 10) (last + 1..minOf(count, last + 3)).firstOrNull { it % 10 == n % 10 && found[it] == null }?.let { n = it }
                // un numéro répété aussitôt (« 1| … » puis « 1| … ») est une reprise de la même ligne : la dernière version compte ; plus loin, c'est une erreur de numérotation
                if (n in 1..count && (found[n] == null || n == last)) {
                    current = StringBuilder(clean(m.groupValues[2])).also { found[n] = it }
                    if (n > last) last = n
                } else current = null // numéro hors plage ou déjà lu : ligne ignorée, sans la rattacher à la précédente
                continue
            }
            plain.add(line.trim())
            current?.append(' ')?.append(clean(line))
        }
        if (found.isEmpty() && plain.size == count) return plain.map { clean(it) }
        return (1..count).map { i -> found[i]?.toString()?.trim()?.takeIf { it.isNotEmpty() } }
    }

    private fun clean(s: String): String = s.trim().removeSurrounding("\"").removeSurrounding("«", "»").removeSurrounding("“", "”").removePrefix("«").removeSuffix("»").trim()
}

enum class TranslationEngineChoice { MLKIT, GEMMA_E2B, GEMMA_E4B }

object LlmModels {
    private const val BASE = "https://huggingface.co/litert-community"
    val E2B = ModelSpec(
        "gemma4-e2b", "$BASE/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        2_588_147_712L, "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c", "gemma-4-E2B-it.litertlm",
    )
    val E4B = ModelSpec(
        "gemma4-e4b", "$BASE/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        3_659_530_240L, "0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0", "gemma-4-E4B-it.litertlm",
    )

    fun specFor(c: TranslationEngineChoice): ModelSpec? = when (c) {
        TranslationEngineChoice.GEMMA_E2B -> E2B
        TranslationEngineChoice.GEMMA_E4B -> E4B
        TranslationEngineChoice.MLKIT -> null
    }
}
