package app.manhwa.core

import java.io.File
import java.nio.file.Files

/**
 * Prompt 7 (journal du 05/12) : fragments hors bulle écartés, casse de la page, typographie uniforme, fautes sûres corrigées, « HÉ », « N.d.T. », fausses alertes des contrôles,
 * réplique faite d'un nom seul, titre coupé entre deux lignes, « 60 » lu pour « GO », expressions du journal, diagnostic des retraductions.
 */
fun trad7Tests() {
    val lex = EnglishLexicon(
        listOf("odd", "end", "flow", "tang", "aal", "pos", "la", "the", "of", "demon", "family", "wait", "me", "physician", "killer", "master", "is", "you", "yes"),
        listOf("the", "of", "to", "and", "a", "in", "is", "you", "that", "it", "he", "was", "for", "on", "are", "with", "as", "i", "his", "they", "be", "at", "end", "wait", "family", "odd", "yes", "flow"),
    )

    T.test("prompt 7 : fragments hors bulle sans contenu écartés (« of of », « At. », « ING »), jamais un vrai mot, un cri ou un nom") {
        for (t in listOf("of of", "I of", "At.", "He.", "TO", "My", "am", "or of", "of off", "Y G", "i lA", "M AAL", "ING", "Pos.", "ATNSRTTTNG"))
            T.ok(JunkFilter.isFragment(t, lex), "« $t » est un fragment")
        for (t in listOf("ODD", "END", "FLOW", "WAIT", "OH", "HO", "Huh?", "AH!", "Demon", "FAMILY TANG", "WHA", "NO..", "60", "치금", "AAAAARGH", "THE END"))
            T.ok(!JunkFilter.isFragment(t, lex), "« $t » n'est pas un fragment")
        T.ok(!JunkFilter.isFragment("MUN", lex, setOf("mun")), "nom du chapitre épargné")
    }

    T.test("prompt 7 : casse de la page — cri court et texte lu en casse mêlée en capitales sur une page en capitales, jamais une phrase normale ni un texte coréen") {
        T.eq("AÏE !!", TextNormalizer.matchCase("OW!!", "Aïe !!", capsPage = true))
        T.eq("Aïe !!", TextNormalizer.matchCase("OW!!", "Aïe !!", capsPage = false), "page en casse normale : inchangé")
        T.eq("OUI.", TextNormalizer.matchCase("I AM.", "Oui.", capsPage = true))
        T.eq("... MAIS IL SEMBLE QUE C'EST LÀ QUE TOI ET MOI NOUS ARRÊTONS.",
            TextNormalizer.matchCase("... BUT it seems THAT THis is as faR as you aNd I Will GO", "... MAIS il semble que c'est là que toi et moi nous arrêtons.", capsPage = true))
        T.eq("C'est rouge.", TextNormalizer.matchCase("It's red.", "C'est rouge.", capsPage = true), "phrase en casse normale")
        T.eq("Je crois que quelqu'un devrait te donner une leçon.", TextNormalizer.matchCase("Hm~I think someone might need to teach you a lesson.", "Je crois que quelqu'un devrait te donner une leçon.", capsPage = true))
        T.eq("Pfit", TextNormalizer.matchCase("푸드득", "Pfit", capsPage = true), "texte coréen : pas de casse")
        T.ok(TextNormalizer.isCapsPage(listOf("EVERY MAN HAS DREAMED.", "ALL TO PRACTICE JUSTICE.", "A LIFE OF A HERO, JOURNEYING.", "OW!!")), "page en capitales")
        T.ok(!TextNormalizer.isCapsPage(listOf("괜찮아요? 정말로요", "이게 무슨 일이야 도대체", "어디로 가는 거예요 지금")), "page coréenne : pas « en capitales »")
        T.eq("... But it seems that this is as far as you and I will go", TextNormalizer.fixCase("... BUT it seems THAT THis is as faR as you aNd I Will go", capsPage = true), "le modèle reçoit une casse de phrase")
        T.eq("It's red.", TextNormalizer.fixCase("It's red.", capsPage = true))
    }

    T.test("journal du 08/12 : page en capitales décidée par les bulles (narration en casse normale à côté), « !! » rendus, vouvoiement après « monsieur »") {
        val texts = listOf("OW!!", "What's this in the middle of the road...", "HEY~! ARE YOU WALKING WITH YOUR EYES CLOSED~?!", "Oh... I APOLOGIZE, SIR...", "THAT WAS MY MISTAKE.", "BUT SOMETIMES...", "YEAH? THEN I GUESS SOMEONE MIGHT NEED TO TEACH YOU A LESSON,")
        val kinds = listOf("IN_BUBBLE", "FREE", "IN_BUBBLE", "IN_BUBBLE", "IN_BUBBLE", "IN_BUBBLE", "IN_BUBBLE")
        T.ok(!TextNormalizer.isCapsPage(texts), "sans les natures : 4 sur 6, pas assez")
        T.ok(TextNormalizer.isCapsPage(texts, kinds), "les bulles sont en capitales")
        T.eq("AÏE !!", TextNormalizer.matchCase("OW!!", "Aïe !!", capsPage = TextNormalizer.isCapsPage(texts, kinds)))
        T.ok(!TextNormalizer.isCapsPage(listOf("What are you doing here?", "STOP IT!!", "I don't know what you mean.", "Please leave now."), listOf("IN_BUBBLE", "IN_BUBBLE", "IN_BUBBLE", "IN_BUBBLE")), "bulles en casse normale, un seul cri")
        T.eq("ARRÊTE !!", TranslationPost.marks("STOP!!", "ARRÊTE !"))
        T.eq("AHHH !! MERDE !!! COMMENT PUIS-JE ÊTRE UN MENDIANT ?!!", TranslationPost.marks("AHHH!! DAMN IT!!! HOW COULD I BE A BEGGAR?!!", "AHHH ! MERDE ! COMMENT PUIS-JE ÊTRE UN MENDIANT ?!"))
        T.eq("IL Y A CENT ANS ?!!", TranslationPost.marks("HUNDRED YEARS AGO?!!", "IL Y A CENT ANS ?!"))
        T.eq("QU'EST-CE QUE VOUS FAITES ?!! ATTRAPEZ-LES !", TranslationPost.marks("WHAT ARE YOU ALL DOING?!! SEIZE THEM NOW!", "QU'EST-CE QUE VOUS FAITES ?! ATTRAPEZ-LES !"))
        T.eq("QUOI ?! NON !!", TranslationPost.marks("WHAT?! NO!!", "QUOI ? NON !"), "« ? » seul ⊂ « ?! »")
        T.eq("ARRÊTE ! LÂCHE-MOI !", TranslationPost.marks("STOP!!", "ARRÊTE ! LÂCHE-MOI !"), "pas autant de groupes : inchangé")
        T.eq("POURQUOI ?", TranslationPost.marks("WHY!!", "POURQUOI ?"), "autre signe : inchangé")
        T.eq("C'EST FINI MAINTENANT !", TranslationPost.marks("JUST NOW?!", "C'EST FINI MAINTENANT !"), "une exclamation ne devient pas une question")
        T.eq("ARRÊTE !!", TranslationPost.finishLine("STOP!!", "ARRÊTE !"))
        fun acc(t: String) = TranslationChecks.problems("Are you taking your medicine, mister?", t, "fr", emptyList(), null, lex).any { it.code == "accord" && it.detail.contains("monsieur") }
        T.ok(acc("Tu prends tes médicaments, monsieur ?"), "tu + monsieur")
        T.ok(TranslationChecks.problems("HURRY, MY LORD.", "DÉPÊCHE-TOI, MON SEIGNEUR.", "fr", emptyList(), null, lex).any { it.code == "accord" }, "-toi + mon seigneur")
        T.ok(!acc("Vous prenez vos médicaments, monsieur ?"), "vouvoiement")
        T.ok(TranslationChecks.problems("YOUR MAJESTY, YOU...", "VOTRE MAJESTÉ, TU...", "fr", emptyList(), null, lex).any { it.code == "accord" }, "« votre majesté » ne compte pas pour un vouvoiement")
        T.ok(TranslationChecks.problems("YOU WANT TO GO TO THE LORD'S CASTLE?", "TU VEUX ALLER AU CHÂTEAU DU SEIGNEUR ?", "fr", emptyList(), null, lex).none { it.code == "accord" }, "« du seigneur » n'est pas une apostrophe")
        T.ok(TranslationChecks.problems("Mister, are you ok?", "Monsieur, tu vas bien ?", "fr", emptyList(), null).none { it.code == "accord" && it.detail.contains("monsieur") }, "sans dictionnaire (prompt antérieur) : rien")
    }

    T.test("prompt 7 : typographie — espace insécable avant ? ! ; : quand elle manque, rien entre « ... » ou « ~ » et ? !, « .. » → « ... »") {
        val n = ' '
        T.eq("QUOI${n}?!", Typography.french("QUOI?!"))
        T.eq("QUOI${n}?!", Typography.french("QUOI ?!"))
        T.eq("QUOI${n}?!!", Typography.french("QUOI? !!"), "pas d'espace à l'intérieur du groupe")
        T.eq("CENT ANS...?", Typography.french("CENT ANS..?"))
        T.eq("MERDE...!", Typography.french("MERDE... !"))
        T.eq("HÉ~!", Typography.french("HÉ~!"))
        T.eq("TOI~?!", Typography.french("TOI~ ?!"))
        T.eq("J'AI DIT${n}: TAIS-TOI${n}!", Typography.french("J'AI DIT: TAIS-TOI!"))
        T.eq("À 12:30, IL PART.", Typography.french("À 12:30, IL PART."), "heure intacte")
        T.eq("«${n}OUI${n}»", Typography.french("« OUI »"))
        T.eq("Il est parti...", Typography.french("Il est parti.."))
        T.eq("JE VAIS MOURIR...!!!!", Typography.french("JE VAIS MOURIR.!!!!"))
        T.eq("QUI A SURVÉCU...?!", Typography.french("QUI A SURVÉCU.?!"))
        T.eq("N.D.T.?", Typography.french("N.D.T.?"), "abréviation : inchangé")
        T.eq("SALAUD... S'IL VOULAIT MOURIR", Typography.french("SALAUD .. S'IL VOULAIT MOURIR"))
        T.eq("COMMENT OSEZ-VOUS...?!", Typography.french("COMMENT OSEZ-VOUS ..?!"))
        T.eq("JE... JE NE SAIS PAS.", Typography.french("JE ... JE NE SAIS PAS."))
        T.eq("OUI. ... MAIS NON.", Typography.french("OUI. ... MAIS NON."), "après un point : inchangé")
        T.eq("... MAIS IL SEMBLE", Typography.french("... MAIS IL SEMBLE"))
    }

    T.test("prompt 7 : fautes sûres — « qu'est-ce qui se passe », « toi et moi », « c'est un », « la première fois », « Dire que »") {
        T.eq("MAIS QU'EST-CE QUI SE PASSE, BON SANG ?", TranslationPost.frenchFixes("MAIS QU'EST-CE QUE SE PASSE, BON SANG ?"))
        T.eq("Qu'est-ce qui s'est passé ?", TranslationPost.frenchFixes("Qu'est-ce que s'est passé ?"))
        T.eq("Ce que se disent les gens", TranslationPost.frenchFixes("Ce que se disent les gens"), "sujet après le verbe : inchangé")
        T.eq("C'est là que toi et moi nous arrêtons.", TranslationPost.frenchFixes("C'est là que tu et moi nous arrêtons."))
        T.eq("C'EST VRAIMENT UN ABRUTI, COMME LES AUTRES", TranslationPost.frenchFixes("IL EST VRAIMENT UN ABRUTI, COMME LES AUTRES"))
        T.eq("Ça veut dire que c'est un pratiquant !", TranslationPost.frenchFixes("Ça veut dire qu'il est un pratiquant !"))
        T.eq("Si c'est un homme, il parlera.", TranslationPost.frenchFixes("S'il est un homme, il parlera."))
        T.eq("Il est un peu tard.", TranslationPost.frenchFixes("Il est un peu tard."))
        T.eq("Il est une heure.", TranslationPost.frenchFixes("Il est une heure."))
        T.eq("Il est un des meilleurs.", TranslationPost.frenchFixes("Il est un des meilleurs."))
        T.eq("C'EST LA PREMIÈRE FOIS QUE JE FAIS ÇA.", TranslationPost.frenchFixes("C'EST MA PREMIÈRE FOIS QUE JE FAIS ÇA."))
        T.eq("Je suppose. Dire qu'il me proposerait ça...", TranslationPost.frenchFixes("Je suppose. De penser qu'il me proposerait ça..."))
        T.eq("Je refuse de penser que tu as tort.", TranslationPost.frenchFixes("Je refuse de penser que tu as tort."), "« de penser » au milieu d'une phrase : inchangé")
    }

    T.test("prompt 7 (banc du 07/12) : « LA UNION » → « L'UNION », « UN RANCUNE » → « UNE RANCUNE », sans toucher aux mots anglais recopiés") {
        T.eq("LE CHEF DE L'UNION DES MENDIANTS", TranslationPost.grammar("THE LEADER OF THE BEGGARS' UNION", "LE CHEF DE LA UNION DES MENDIANTS"))
        T.eq("de l'Union des Mendiants", TranslationPost.grammar("the beggars' union", "de la Union des Mendiants"))
        T.eq("L'ACUPUNCTURE", TranslationPost.grammar("ACUPUNCTURE", "LE ACUPUNCTURE"))
        T.eq("CONTRAIREMENT À MOI, LA A STAR SHAY", TranslationPost.grammar("UNLIKE ME, A STAR SHAY", "CONTRAIREMENT À MOI, LA A STAR SHAY"), "lettre seule : inchangé")
        T.eq("BIENVENUE DANS PICK ME UP !", TranslationPost.grammar("WELCOME TO PICK ME UP!", "BIENVENUE DANS PICK ME UP !"), "titre recopié : inchangé")
        T.eq("CONTRE QUI TU AS UNE RANCUNE ?", TranslationPost.frenchFixes("CONTRE QUI TU AS UN RANCUNE ?"))
        T.eq("Il garde une rancune tenace.", TranslationPost.frenchFixes("Il garde un rancune tenace."))
        T.eq("Un rancunier.", TranslationPost.frenchFixes("Un rancunier."), "autre mot : inchangé")
        // repérées par LanguageTool dans les journaux (évaluation du 07/12)
        T.eq("LE ROI BRISEUR DE HACHES.", TranslationPost.frenchFixes("LE ROI BRISEUR D'HACHES."))
        T.eq("Une vie de héros.", TranslationPost.frenchFixes("Une vie d'héros."))
        T.eq("LE HÉROS ET LA HACHE", TranslationPost.frenchFixes("L'HÉROS ET L'HACHE"))
        T.eq("Je hais ça.", TranslationPost.frenchFixes("J'hais ça."))
        T.eq("L'homme d'honneur, l'heure, d'habitude.", TranslationPost.frenchFixes("L'homme d'honneur, l'heure, d'habitude."), "h muet : inchangé")
        T.eq("ET PARMI LES TECHNIQUES, J'APPRENDRAI EN PREMIER...", TranslationPost.frenchFixes("ET PARMI LES TECHNIQUES, J'APPRENDRA EN PREMIER..."))
        T.eq("Je ne te le dirai jamais, je serai là.", TranslationPost.frenchFixes("Je ne te le dira jamais, je sera là."))
        T.eq("Il viendra, je le sais. Ça me sera égal.", TranslationPost.frenchFixes("Il viendra, je le sais. Ça me sera égal."), "autre sujet : inchangé")
    }

    T.test("prompt 7 : « HEY » → « HÉ », note du traducteur « T/N » → « N.d.T. »") {
        T.eq("HÉ~!", TranslationPost.hey("HEY~!", "HEY~!"))
        T.eq("Hé, attends !", TranslationPost.hey("Hey, wait!", "Hey, attends !"))
        T.eq("Hey", TranslationPost.hey("Hello", "Hey"), "l'original ne dit pas « hey »")
        T.eq("N.d.T. : Sahyung est un aîné du même maître.", TranslationPost.translatorNote("T/N: SAHYUNG IS A SENPAI UNDER THE SAME MASTER.", "T/N: Sahyung est un aîné du même maître."))
        T.eq("N.d.T. : L'Union des Mendiants est l'une des dix grandes sectes.", TranslationPost.translatorNote("T/N: BEGGARS UNION IS ONE OF THE 10 GREAT SECTS.", "Note de l'auteur : L'Union des Mendiants est l'une des dix grandes sectes."))
        T.eq("N.d.T. : Le nom original fait référence à l'équilibre.", TranslationPost.translatorNote("T/N: ORIGINAL NAME REFERS TO THE BALANCE", "Note : Le nom original fait référence à l'équilibre."))
        T.eq("(N.d.T. : Chil veut dire sept)", TranslationPost.translatorNote("(T/N: CHIL IS SEVEN)", "(Chil veut dire sept)"))
        T.eq("Une note.", TranslationPost.translatorNote("A NOTE.", "Une note."), "pas de note du traducteur dans l'original")
        T.eq("N.d.T. : Sahyung est un aîné.", TranslationPost.finishLine("T/N: SAHYUNG IS A SENIOR.", "T/N: Sahyung est un aîné."))
    }

    T.test("prompt 7 : contrôles — plus de fausse alerte pour un nom crié ou des mots qui s'écrivent pareil en français ; phrase ajoutée à un nom seul repérée") {
        T.ok(TranslationChecks.problems("CHUN MAAAAA??", "CHUN MAAAAA??", "fr", listOf("Chunma")).none { it.code == "non-traduit" }, "nom crié")
        T.ok(TranslationChecks.problems("Tremble Tremble..", "Tremble, tremble...", "fr").none { it.code == "non-traduit" }, "mot identique en français")
        T.ok(TranslationChecks.problems("YES YES", "YES YES", "fr").any { it.code == "non-traduit" }, "« YES » recopié reste un problème")
        for ((s, t) in listOf("...SAHYUNG JANG MUN..." to "... SAHYUNG, JE T'AI TUÉ...", "... SAHYUNG JANG MU...." to "... SAHYUNG, JE SUIS...", "... SAHYUNG JANG MU...." to "... SAHYUNG, JE SUIS LÀ...", "SAHYUNG!" to "SAHYUNG, JE SUIS LÀ !", "... SAHYUNG JANG MUN" to "... SAHYUNG, LE MAÎTRE...")) {
            val ajout = TranslationChecks.problems(s, t, "fr", emptyList(), null, lex)
            T.ok(ajout.any { it.code == "ajout" }, "phrase inventée derrière un nom : « $t » $ajout")
        }
        T.ok(TranslationChecks.problems("...SAHYUNG JANG MUN...", "... SAHYUNG JANG MUN...", "fr", emptyList(), null, lex).none { it.code == "ajout" }, "nom repris tel quel")
        T.ok(TranslationChecks.problems("Yes, Sahyung Jang Mun...", "Oui, Sahyung Jang Mun...", "fr", emptyList(), null, lex).none { it.code == "ajout" }, "« yes » : une vraie réplique")
        T.ok(TranslationChecks.problems("MASTER!", "MAÎTRE !", "fr", emptyList(), null, lex).none { it.code == "ajout" }, "interpellation traduite")
        T.ok(TranslationChecks.problems("YOUNG MASTER JANG?", "JEUNE MAÎTRE JANG ?", "fr", emptyList(), null, lex).none { it.code == "ajout" }, "« JEUNE » n'est pas « JE »")
        T.ok(TranslationChecks.problems("MY LADY CHOSE...", "MA DAME A CHOISI...", "fr", emptyList(), null, EnglishLexicon(listOf("my", "lady", "chose"), listOf("my"))).none { it.code == "ajout" }, "verbe derrière un titre : pas un nom")
    }

    T.test("prompt 7 : titre du genre coupé entre deux lignes (« Chunma The Heavenly » / « Demon ») signalé au modèle, jamais deux phrases finies") {
        val ids = setOf("murim")
        val cut = GenrePacks.splitAcross(ids, listOf("The Leader of the Heavenly Demon Sect", "Chunma The Heavenly", "Demon", "... THE MOUNT HUA SECT"))
        T.eq(1, cut.size, "un titre coupé : $cut")
        T.eq(2, cut[0].first); T.eq("heavenly demon", cut[0].hit.source)
        T.eq(0, GenrePacks.splitAcross(ids, listOf("It is heavenly.", "Demon spotted!")).size, "phrase finie : pas de titre coupé")
        T.eq(0, GenrePacks.splitAcross(ids, listOf("The Heavenly Demon", "attacks again")).size, "terme entier dans la première ligne")
        T.eq("heavenly demon sect", GenrePacks.splitAcross(ids, listOf("The Heavenly Demon", "Sect")).firstOrNull()?.hit?.source, "terme plus long coupé")
        T.eq(0, GenrePacks.splitAcross(ids, listOf("Demon", "…THE MOUNT HUA SECT")).size, "terme entier dans le début de la seconde ligne")
        T.eq(0, GenrePacks.splitAcross(ids, listOf("Plum Blossom Sword Saints", "Chuing Myung")).size, "terme entier dans la fin de la première ligne")
        T.eq(1, GenrePacks.splitAcross(GenrePacks.allIds, listOf("Chunma The Heavenly", "Demon")).size, "genre inconnu (chapitre 1) : tous les packs")
        val u = LlmPrompt.user(listOf("Chunma The Heavenly", "Demon"), emptyList(), emptyList(), cutTerms = cut.map { GenrePacks.Split(1, it.hit) })
        T.ok(u.contains("Lines 1 and 2 are one name or title cut in two"), u)
        T.ok(u.contains("line 1 ends with \"Démon\", line 2 begins with \"Céleste\""), "partage français donné au modèle : $u")
        T.eq("Démon" to "Céleste", LlmPrompt.frenchCut("Chunma The Heavenly", GenrePacks.Hit("heavenly demon", "Démon Céleste")))
        T.eq("secte du Démon" to "Céleste", LlmPrompt.frenchCut("Leader of the Heavenly Demon", GenrePacks.Hit("heavenly demon sect", "secte du Démon Céleste")))
        T.eq(null, LlmPrompt.frenchCut("Chunma The Heavenly", GenrePacks.Hit("heavenly demon", "Démon Céleste (titre)")), "équivalent avec remarque : pas de partage")
        T.eq(null, LlmPrompt.frenchCut("Chunma The", GenrePacks.Hit("heavenly demon", "Démon Céleste")), "coupure introuvable")
        val hd = GenrePacks.Hit("heavenly demon", "Démon Céleste")
        T.eq("Chunma Le Démon" to "Céleste", LlmPrompt.reorderCut("Chunma The Heavenly", hd, "Chunma Le Céleste", "Démon"), "moitiés remises dans l'ordre")
        T.eq("CHUNMA, LE DÉMON" to "CÉLESTE...", LlmPrompt.reorderCut("CHUNMA THE HEAVENLY", hd, "CHUNMA, LE CÉLESTE", "DÉMON..."), "capitales")
        T.eq(null, LlmPrompt.reorderCut("Chunma The Heavenly", hd, "Chunma, le Démon", "Céleste"), "déjà dans l'ordre : rien")
        T.eq(null, LlmPrompt.reorderCut("Chunma The Heavenly", hd, "Chunma le Céleste", "Un démon arrive"), "autre phrase : rien")
        val mh = GenrePacks.Hit("mount hua sect", "secte du Mont Hua")
        T.eq("secte" to "du Mont Hua", LlmPrompt.frenchCut("RETURN OF THE MOUNT", mh))
        T.eq(null, LlmPrompt.reorderCut("RETURN OF THE MOUNT", mh, "LE RETOUR DE LA SECTE", "DU MONT HUA"), "bon ordre : rien")
    }

    T.test("prompt 7 (banc du 07/12) : négation perdue repérée (contresens ou traduction d'une autre ligne), jamais pour une tournure que le français dit sans négation") {
        fun neg(s: String, t: String) = TranslationChecks.problems(s, t, "fr", emptyList(), null, lex).any { it.code == "négation" }
        val lex2 = EnglishLexicon(listOf("i", "say", "the", "lord", "would", "be", "gathering", "troops", "you", "put", "any", "of", "those", "things", "matter", "what", "happens", "care", "about", "it", "they",
            "have", "let", "me", "die", "there", "many", "but", "some", "are", "still", "nobody", "like", "a", "no", "shw", "is", "it's", "true", "way", "mean", "that", "soul", "can", "escape", "not", "at", "all", "long", "after", "never", "mind"),
            listOf("i", "the", "you", "of", "it", "be", "a", "no", "not", "is", "are", "have"))
        fun neg2(s: String, t: String) = TranslationChecks.problems(s, t, "fr", emptyList(), null, lex2).any { it.code == "négation" }
        T.ok(neg2("DIDN'T I SAY THE LORD WOULD BE GATHERING TROOPS?", "MAIS LE SEIGNEUR ALLAIT-IL RASSEMBLER DES TROUPES ?"), "négation perdue")
        T.ok(neg2("THERE AREN'T MANY, BUT SOME ARE STILL BREATHING.", "JE PEUX LEUR PRODIGUER LES PREMIERS SOINS."), "traduction d'une autre ligne")
        T.ok(neg2("I shouldn+have let you die.", "J'aurais dû te laisser mourir."), "« n+t » lu de travers")
        T.ok(neg2("No, it's not true.", "C'est vrai."), "« No » en tête")
        for ((s, t) in listOf("NO MATTER WHAT HAPPENS..." to "QUOI QU'IL ARRIVE...", "I DON'T CARE ABOUT IT." to "JE M'EN FICHE.", "NEVER MIND." to "LAISSE TOMBER.",
                "NOT LONG AFTER," to "PEU APRÈS,", "A NOBODY LIKE ME" to "UN INCONNU COMME MOI", "SHW NO" to "SHW NO", "DIDN'T I SAY THE LORD WOULD BE GATHERING TROOPS?" to "N'AVAIS-JE PAS DIT QUE LE SEIGNEUR RASSEMBLERAIT DES TROUPES ?",
                "NOT AT ALL!" to "PAS DU TOUT !", "NO WAY!" to "IMPOSSIBLE !", "YOU CAN'T ESCAPE." to "TU NE PEUX PAS T'ÉCHAPPER.", "I can't wait to have all your love." to "J'ai hâte d'avoir tout ton amour."))
            T.ok(!neg2(s, t), "pas de négation perdue : « $s » → « $t »")
        T.ok(!neg("DIDN'T I SAY THE LORD WOULD BE GATHERING TROOPS?", "MAIS LE SEIGNEUR ALLAIT-IL RASSEMBLER DES TROUPES ?"), "texte trop peu lisible pour ce dictionnaire : rien")
    }

    T.test("prompt 7 : « 60 » lu pour « GO » derrière un verbe qui l'attend, jamais un vrai nombre") {
        T.ok(OcrRepair.repair("... BUT it seems THAT THis is as faR as you aNd I Will 60", lex).endsWith("Will GO"), "attendu n°1")
        T.ok(OcrRepair.repair("I CAN'T 60 IN..", lex).contains("CAN'T GO IN"), "attendu n°2")
        T.ok(OcrRepair.repair("I WILL 60 YEARS FROM NOW", lex).contains("60"), "unité derrière : nombre gardé")
        T.ok(OcrRepair.repair("UP TO 60 SOLDIERS", lex).contains("60"), "« to 60 » : nombre gardé")
    }

    T.test("prompt 7 : expressions du journal — équivalent donné au modèle et rendu mot à mot repéré") {
        T.ok(IdiomHints.find(listOf("THE PHYSICIAN KILLER!!")).any { it.french.contains("tueur de") }, "physician killer")
        T.ok(IdiomHints.calques("THE PHYSICIAN KILLER!!", "LE MÉDECIN TUEUR !!").isNotEmpty(), "attendu n°3")
        T.ok(IdiomHints.calques("SO WHAT'S THE DEAL? WANT ME TO GIVE YOU ANOTHER BLACK EYE?", "TU VEUX QUE JE TE DONNE UN AUTRE ŒIL NOIR ?").isNotEmpty(), "attendu n°4")
        T.ok(IdiomHints.calques("He breathed his last breath on top of the mountain.", "Il a expiré son dernier souffle au sommet.").isNotEmpty(), "attendu n°5")
        T.ok(IdiomHints.calques("KEEP HER SAFE.", "GARDÉ EN SÉCURITÉ.").isNotEmpty(), "participe accentué : « gardé en sécurité »")
        T.ok(IdiomHints.calques("He was stabbed to death.", "Il a été transpercé à mort.").isNotEmpty(), "participe accentué : « transpercé à mort »")
        T.ok(IdiomHints.calques("I TRUSTED THE ATTENDANT OF THE GOVERNOR'S RECOMMENDATION,", "J'AI FAIT CONFIANCE À L'ATTENDANT DU GOUVERNEUR,").isNotEmpty(), "attendu n°6")
        T.ok(IdiomHints.calques("WHY DON'T YOU GET SOMETHING TO EAT IN THE MEANTIME?", "POURQUOI NE PAS MANGER EN ATTENDANT ?").isEmpty(), "« en attendant » n'est pas « l'attendant »")
        T.ok(IdiomHints.calques("NOW, COME AT ME AGAIN.", "MAINTENANT, VIENS ENCORE CONTRE MOI.").isNotEmpty(), "attendu n°7")
        T.ok(IdiomHints.calques("WE'RE HERE.", "NOUS SOMMES LÀ.").isNotEmpty(), "attendu n°8")
        T.ok(IdiomHints.calques("WE'RE HERE.", "ON Y EST.").isEmpty(), "attendu n°9")
        T.ok(IdiomHints.calques("I GUESS HE REALLY IS ECCENTRIC. TO THINK HE'D OFFER SUCH A THING", "JE SUPPOSE. DE PENSER QU'IL PROPOSERAIT ÇA").isNotEmpty(), "attendu n°10")
        T.ok(IdiomHints.find(listOf("I'LL MAKE SURE TO TAKE CARE OF THE BEGGARS")).any { it.french.contains("régler son compte") }, "take care of : les deux sens")
        T.ok(IdiomHints.find(listOf("YOU'VE TRULY BECOME A PROPER PHYSICIAN.")).isNotEmpty() && IdiomHints.find(listOf("YOU REALLY BECAME A PROPER PHYSICIAN.")).isNotEmpty(), "become / became")
    }

    T.test("motifs portables : aucun drapeau propre à la JVM (« (?U) » faisait échouer toute traduction sur Android), \\w et \\b réécrits en classes Unicode") {
        val src = File("src/main/kotlin/app/manhwa/core").takeIf { it.isDirectory } ?: File("core/src/main/kotlin/app/manhwa/core")
        val bad = src.listFiles()!!.filter { it.name.endsWith(".kt") }.filter { f -> f.readText().let { it.contains("(?U") || it.contains("UNICODE_CHARACTER_CLASS") || Regex("\\(\\?[a-zA-Z]*U").containsMatchIn(it) } }
        T.ok(bad.isEmpty(), "drapeau (?U) dans : ${bad.map { it.name }}")
        T.eq("[\\p{L}\\p{N}_]*", IdiomHints.portable("\\w*"))
        T.eq("[^\\p{L}\\p{N}_]", IdiomHints.portable("\\W"))
        T.eq("[x\\p{L}\\p{N}_]", IdiomHints.portable("[x\\w]"), "\\w dans une classe")
        T.ok(Regex(IdiomHints.portable("\\bgard\\w* en sécurité\\b")).containsMatchIn("gardé en sécurité"), "participe accentué")
        T.ok(!Regex(IdiomHints.portable("\\bsaint\\b")).containsMatchIn("saintement"), "limite de mot")
        T.ok(Regex(IdiomHints.portable("^\\W*je suis\\W*$")).matches("... je suis !"), "\\W en tête et en fin")
    }

    T.test("diagnostic des retraductions : adresse sans l'identifiant de l'œuvre, clé et date gardées d'un démarrage à l'autre") {
        T.eq("https://asurascans.com/comics/the-tang-clan-chronicles/chapter/1#i2", TranslationSeen.pageKey("https://asurascans.com/comics/the-tang-clan-chronicles-ce13e3a9/chapter/1?x=1", "i2"))
        T.eq(TranslationSeen.pageKey("https://a.com/comics/x-7de80a82/chapter/1", "i3"), TranslationSeen.pageKey("https://a.com/comics/x-ce13e3a9/chapter/1/", "i3"), "identifiant changé : même image")
        val dir = Files.createTempDirectory("seen").toFile()
        val f = File(dir, "seen.tsv")
        val s1 = TranslationSeen(f, max = 3)
        T.ok(s1.lookup("p#i1") == null, "attendu n°11")
        s1.record("p#i1", "k1", "auto|e|abc", 1000L)
        s1.record("p#i2", "k2", "auto|e|def", 2000L)
        val s2 = TranslationSeen(f, max = 3)
        T.eq("k1", s2.lookup("p#i1")?.keyId, "relu au démarrage suivant")
        T.eq(2000L, s2.lookup("p#i2")?.time)
        for (i in 3..9) s2.record("p#i$i", "k$i", "d", i * 1000L)
        T.ok(TranslationSeen(f, max = 3).lookup("p#i1") == null, "les plus anciennes partent")
        T.eq("k9", TranslationSeen(f, max = 3).lookup("p#i9")?.keyId)
        dir.deleteRecursively()
    }
}
