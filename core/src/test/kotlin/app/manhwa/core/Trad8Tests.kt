package app.manhwa.core

/**
 * Prompt 8 (journal du 12/12) : équivalents des expressions présentés comme un choix et jamais empilés, calques sûrs (« je m'appelle », « adepte », « KOF », « ça arrive »),
 * apostrophe d'un titre sans article, mots d'adresse suivis pour le tutoiement (dans le chapitre et d'un chapitre à l'autre), consigne revue.
 */
fun trad8Tests() {
    val lex = EnglishLexicon(
        listOf("mortal", "you", "ignore", "his", "offer", "the", "master", "leader", "is", "here", "come", "with", "me", "why", "are", "smiling", "now", "realize", "it", "true", "find", "out", "whether"),
        listOf("the", "you", "is", "me", "it", "are", "with", "why", "now", "here", "his", "come", "out"),
    )

    T.test("prompt 8 : version courante, consigne revue (tutoiement d'un maître à son cadet, « on » général, apostrophe sans article, une seule version de chaque idée), v7 intacte") {
        T.eq(8, LlmPrompt.CURRENT)
        val v8 = LlmPrompt.system("en", "fr", 8)
        T.ok(v8.contains("disciple, servant, child or younger person says \"tu\"") && v8.contains("\"on\"") && v8.contains("takes no article") && v8.contains("write each idea once"), "règles v8")
        T.ok(v8.contains("Pourtant, je m'appelle Jin.") && v8.contains("\"cough\" -> \"kof\"") && v8.contains("N| translation"), "exemples v8")
        val v7 = LlmPrompt.system("en", "fr", 7)
        T.ok(!v7.contains("takes no article") && v7.contains("published French edition"), "v7 intacte")
        val hits = IdiomHints.find(listOf("BUT IT'S ALL OVER NOW."))
        T.ok(hits.isNotEmpty(), "expression trouvée")
        val u8 = LlmPrompt.user(listOf("BUT IT'S ALL OVER NOW."), emptyList(), listOf(GlossaryEntry("DARK SECT", "SECTE DE L'OBSCURITÉ")), hints = hits, v8 = true)
        T.ok(u8.contains("use only one of them") && u8.contains("« c'est fini » or « tout est fini »"), u8)
        T.ok(u8.contains("fitted into the sentence with the right article"), "glossaire v8")
        val u7 = LlmPrompt.user(listOf("BUT IT'S ALL OVER NOW."), emptyList(), listOf(GlossaryEntry("DARK SECT", "SECTE DE L'OBSCURITÉ")), hints = hits)
        T.ok(!u7.contains("use only one of them") && u7.contains("Glossary (use exactly):") && u7.contains("c'est fini, tout est fini"), "message v7 intact")
        val f8 = LlmPrompt.fixUser("BUT IT'S ALL OVER NOW.", "MAIS C'EST FINI, TOUT EST FINI.", listOf("x"), emptyList(), emptyList(), emptyList(), hits, v8 = true)
        T.ok(f8.contains("use only one of them") && f8.contains("« c'est fini » or « tout est fini »"), f8)
    }

    T.test("prompt 8 : équivalents présentés comme un choix (« selon le sens : », explication et autres sens gardés), jamais pour une entrée à un seul équivalent") {
        T.eq("« c'est fini » or « tout est fini »", IdiomHints.choices("c'est fini, tout est fini"))
        T.eq("selon le ton : « pas possible ! » or « c'est pas vrai ! » ; refus : hors de question, pas question", IdiomHints.choices("selon le ton : pas possible !, c'est pas vrai ! ; refus : hors de question, pas question"))
        T.eq("« rester les bras croisés » or « regarder sans rien faire » (jamais « rester à disposition »)", IdiomHints.choices("rester les bras croisés, regarder sans rien faire (jamais « rester à disposition »)"))
        T.eq("je m'appelle (jamais « mon nom est »)", IdiomHints.choices("je m'appelle (jamais « mon nom est »)"), "un seul équivalent : tel quel")
        T.eq(listOf("rien qu'en regardant", "d'un simple coup d'œil"), IdiomHints.alternatives("rien qu'en regardant, d'un simple coup d'œil"))
    }

    T.test("prompt 8 : deux équivalents d'une expression mis bout à bout → le premier seul ; un cri fait de deux mots différents reste tel quel") {
        T.eq("MAIS C'EST FINI.", IdiomHints.unstack("BUT IT'S ALL OVER NOW.", "MAIS C'EST FINI, TOUT EST FINI."))
        T.eq("Je connais les choses rien qu'en regardant~", IdiomHints.unstack("I know about things just by looking at them~", "Je connais les choses rien qu'en regardant, d'un simple coup d'œil~"))
        T.eq("... TAIS-TOI DONC...", IdiomHints.unstack("... JUST SHUT UP ALREADY...", "... TAIS-TOI DONC, LA FERME À LA FIN..."))
        T.eq("P-PITIÉ, ÉPARGNE-MOI !!!!", IdiomHints.unstack("S-SPARE ME!!!!", "P-PITIÉ, ÉPARGNE-MOI !!!!"), "« pitié » : un seul mot, gardé")
        T.eq("MAIS C'EST FINI.", IdiomHints.unstack("BUT IT'S ALL OVER NOW.", "MAIS C'EST FINI."), "rien à retirer")
    }

    T.test("prompt 8 : calques sûrs — « je m'appelle », « tu t'appelles », « adepte », « KOF », « ça arrive » ; seulement si l'anglais les dit") {
        T.eq("MAIS JE M'APPELLE OU YEZI.", TranslationPost.idiomatic("MY NAME IS OU YEZI, THOUGH.", "MAIS MON NOM EST OU YEZI."))
        T.eq("Je m'appelle Ku Chil.", TranslationPost.idiomatic("My name's Ku Chil.", "Mon nom est Ku Chil."))
        T.eq("TU T'APPELLES JIN ?", TranslationPost.idiomatic("YOUR NAME IS JIN?", "TON NOM EST JIN ?"))
        T.eq("MON NOM EST GRAVÉ ICI.", TranslationPost.idiomatic("MY TITLE IS CARVED HERE.", "MON NOM EST GRAVÉ ICI."), "l'anglais ne dit pas « my name is »")
        T.eq("EN TANT QU'ADEPTE DU ZOROASTRISME", TranslationPost.idiomatic("AS A FOLLOWER OF ZOROASTRIANISM", "EN TANT QU'ADEPTE DU ZOROASTRISME"))
        T.eq("LES ADEPTES DU ZOROASTRISME", TranslationPost.idiomatic("FOLLOWERS OF ZOROASTRIANISM", "LES SUIVEURS DU ZOROASTRISME"))
        T.eq("KOF. IL N'Y A PAS DE TEMPS À PERDRE.", TranslationPost.idiomatic("COUGH. THERE IS NO TIME.", "COUGH. IL N'Y A PAS DE TEMPS À PERDRE."))
        T.eq("ET GÉREZ ÇA DÈS QUE ÇA ARRIVE.", TranslationPost.idiomatic("AND DEAL WITH THAT AS SOON AS IT ARRIVES.", "ET GÉREZ ÇA DÈS QUE C'ARRIVE."))
        T.eq("C'EST VRAI. C'ÉTAIT LÀ.", TranslationPost.idiomatic("IT'S TRUE. IT WAS THERE.", "C'EST VRAI. C'ÉTAIT LÀ."), "« c'est » intact")
        T.eq("MÊME SI JE PENSAIS QUE VOUS L'AMENIEZ CHEZ LE FORGERON.", TranslationPost.idiomatic("THOUGH I THOUGHT YOU WERE TAKING HIM TO THE BLACKSMITH.", "BIEN QUE JE PENSAIS QUE VOUS L'AMENIEZ CHEZ LE FORGERON."))
        T.eq("Même s'il est tard, viens.", TranslationPost.idiomatic("Even though it's late, come.", "Bien qu'il est tard, viens."))
        T.eq("Bien qu'il soit tard, viens.", TranslationPost.idiomatic("Even though it's late, come.", "Bien qu'il soit tard, viens."), "subjonctif : intact")
        T.eq("Bien que je pourrais partir…", TranslationPost.idiomatic("Though I could leave...", "Bien que je pourrais partir…"), "conditionnel : pas touché")
        T.eq("... MAIS LE DERNIER DESCENDANT DU CHEF DE LA SECTE CÉLESTE DU NORD.", TranslationPost.idiomatic("... BUT THE LAST DESCENDANT OF THE NORTHERN HEAVENLY SECT LEADER.", "... MAIS LE DERNIER DESCENDANT DU CHEF DE SECTE DE LA SECTE CÉLESTE DU NORD."))
        T.eq("Le chef du clan Tang arrive.", TranslationPost.idiomatic("The Tang Clan head is coming.", "Le chef de clan du clan Tang arrive."))
        T.eq("LE CHEF DE SECTE EST LÀ.", TranslationPost.idiomatic("THE SECT LEADER IS HERE.", "LE CHEF DE SECTE EST LÀ."), "rien à retirer")
        T.eq("C'EST MOI. MOI, JIN MOOWON, JE SUIS PATHÉTIQUE.", TranslationPost.idiomatic("THIS IS ME. I, JIN MOOWON, AM PATHETIC.", "C'EST MOI. JE, JIN MOOWON, SUIS PATHÉTIQUE."))
        T.eq("Moi, Tang Mujin, j'ai forgé du fer.", TranslationPost.idiomatic("I, Tang Mujin, have hammered iron.", "Je, Tang Mujin, ai forgé du fer."))
        T.eq("C'EST MOI. MOI, JIN MOOWON, JE SUIS PATHÉTIQUE.", TranslationPost.idiomatic("THIS IS ME. I JIN MOOWON, AM PATHETIC.", "C'EST MOI. JE, JIN MOOWON, SUIS PATHÉTIQUE."), "virgule perdue à la lecture")
        T.eq("MOI, TANG MUJIN, J'AI FORGÉ DU FER.", TranslationPost.idiomatic("I, TANG MUJIN, HAVE HAMMERED IRON.", "MOI, TANG MUJIN, J'AI FORGÉ DU FER."), "déjà juste")
    }

    T.test("prompt 8 : apostrophe d'un titre sans article (« LE CHEF DE L'ASSOCIATION ?! » → « CHEF DE L'ASSOCIATION ?! »), jamais une phrase ni un complément") {
        T.eq("CHEF DE L'ASSOCIATION ?! QU'EST-CE QUE VOUS... ?!", TranslationPost.idiomatic("ASSOCIATION LEADER?! WHAT ARE YOU..?!", "LE CHEF DE L'ASSOCIATION ?! QU'EST-CE QUE VOUS... ?!"))
        T.eq("... CHEF DE L'ASSOCIATION ?", TranslationPost.idiomatic("... ASSOCIATION LEADER?", "... LE CHEF DE L'ASSOCIATION ?"))
        T.eq("Chef de secte, attendez !", TranslationPost.idiomatic("Sect Leader, wait!", "Le chef de secte, attendez !"))
        T.eq("ANCIEN ! PAR ICI !", TranslationPost.idiomatic("ELDER! OVER HERE!", "L'ANCIEN ! PAR ICI !"))
        T.eq("LE CHEF DE L'ASSOCIATION EST AU TRAVAIL.", TranslationPost.idiomatic("THE ASSOCIATION LEADER IS AT WORK.", "LE CHEF DE L'ASSOCIATION EST AU TRAVAIL."), "phrase avec « THE »")
        T.eq("LA RENCONTRE AVEC LE MAÎTRE DE GUILDE.", TranslationPost.idiomatic("MEETING THE GUILDMASTER.", "LA RENCONTRE AVEC LE MAÎTRE DE GUILDE."), "complément")
        T.eq("LE MAÎTRE VOUS ATTEND !", TranslationPost.idiomatic("MASTER AWAITS!", "LE MAÎTRE VOUS ATTEND !"), "le titre n'est pas suivi d'un signe : une phrase")
        T.eq("LE CHEF DE NOTRE SECTE EST MORT DANS LA BATAILLE CONTRE LES DÉMONS DU NORD.",
            TranslationPost.idiomatic("SECT LEADER.", "LE CHEF DE NOTRE SECTE EST MORT DANS LA BATAILLE CONTRE LES DÉMONS DU NORD."), "pas de signe court après le titre en français")
    }

    T.test("prompt 8 : mots d'adresse suivis pour le tutoiement — dans le chapitre (contrôle et rappel) et d'un chapitre à l'autre (notes de l'œuvre, enregistrées)") {
        T.eq("mortal", FrenchAgreement.addressRole("MORTAL, YOU.."))
        T.eq("mortal", FrenchAgreement.addressRole("... BUT YOU'VE MADE A MISTAKE THIS TIME, MORTAL."))
        T.eq("association leader", FrenchAgreement.addressRole("ASSOCIATION LEADER, WHERE ARE YOU GOING?"))
        T.eq("young master", FrenchAgreement.addressRole("YOUNG MASTER! WAIT!"))
        T.eq(null, FrenchAgreement.addressRole("THE MORTAL IS STRONG."), "cité, pas interpellé")
        T.eq("gaf", FrenchAgreement.addressee("GAF, MASTER IS HERE!", listOf("Gaf")), "un nom passe avant un mot d'adresse")
        // chapitre : trois « tu » établissent le registre ; un « vous » ensuite est signalé
        val st = StyleMemory()
        repeat(3) { st.observe("MORTAL, YOU UNDERSTAND NOTHING!", "MORTEL, TU NE COMPRENDS RIEN !", emptyList()) }
        T.eq(FrenchAgreement.Register.TU, st.registerWith("mortal"))
        T.ok(st.hints().any { it.contains("Mortal -> tu") }, st.hints().joinToString(" | "))
        val p = FrenchAgreement.problems("MORTAL, WHY ARE YOU SMILING?", "MORTEL, POURQUOI VOUS SOURIEZ ?", emptyList(), st)
        T.ok(p.any { it.code == "accord" && it.detail.contains("Mortal") }, p.joinToString { it.detail })
        // œuvre : registre du mot d'adresse appris des lignes sûres, rappelé quand la page le contient, gardé à l'enregistrement ; jamais un nom à garder tel quel
        val m = SeriesMemory("adresse")
        repeat(3) { m.observePage(listOf("MORTAL, COME WITH ME."), listOf("MORTEL, TU VIENS AVEC MOI."), emptyList(), lex, trusted = listOf(true)) }
        m.observePage(listOf("MORTAL, LISTEN."), listOf("MORTEL, VOUS ÉCOUTEZ."), emptyList(), lex, trusted = listOf(false))
        val notes = m.promptNotes(listOf("MORTAL, DO YOU EVEN REALIZE"), lex)
        T.ok(notes.any { it.contains("\"mortal\" -> \"tu\"") }, notes.joinToString(" | "))
        T.ok(m.promptNotes(listOf("FIND OUT WHETHER IT IS TRUE."), lex).none { it.contains("Address words") }, "absent de la page : pas rappelé")
        T.eq(null, m.name("mortal"), "pas un personnage")
        val back = SeriesMemory.parse("adresse", m.serialize())
        T.ok(back.promptNotes(listOf("MORTAL!"), lex).any { it.contains("\"mortal\" -> \"tu\"") }, "enregistré")
    }

    T.test("prompt 8 : lecture — « OU WOULD » lu pour « YOU WOULD », deux-points collés entre deux mots ; jamais un nom (« OU YEZI ») ni une heure") {
        val lx = EnglishLexicon(listOf("you", "would", "win", "trust", "find", "out", "whether", "it", "is", "true", "in", "the", "name", "of", "at", "are", "here"), listOf("you", "would", "the", "of", "it", "is", "in", "at", "are"))
        T.eq("... YOU WOULD WIN TRUST?", OcrRepair.repair("... OU WOULD WIN TRUST?", lx))
        T.eq("YOU'RE HERE.", OcrRepair.repair("OU'RE HERE.", lx))
        T.eq("IN THE NAME OF OU YEZI!", OcrRepair.repair("IN THE NAME OF OU YEZI!", lx, setOf("ou", "yezi")))
        T.eq("OU WOULD", OcrRepair.repair("OU WOULD", lx, setOf("ou")), "« OU » est un nom du chapitre")
        T.eq("FIND OUT WHETHER IT IS TRUE,", OcrRepair.repair("FIND OUT WHETHER:IT IS TRUE,", lx))
        T.eq("AT 12:30", OcrRepair.repair("AT 12:30", lx), "une heure")
    }

    T.test("prompt 8 : nouvelles expressions du journal du 12/12 trouvées, et « stand by » n'invite plus à « rester à disposition »") {
        fun fr(s: String) = IdiomHints.find(listOf(s)).joinToString(" | ") { it.french }
        T.ok(fr("MUST I SIMPLY STAND BY AND WATCH...?").contains("bras croisés"), fr("MUST I SIMPLY STAND BY AND WATCH...?"))
        T.ok(!fr("JUST STAND BY..").startsWith("rester à disposition"), fr("JUST STAND BY.."))
        T.ok(fr("HE'S JUST SWEET-TALKING YOU!").contains("baratiner") || fr("HE'S JUST SWEET TALKING YOU!").contains("baratin"), fr("HE'S JUST SWEET TALKING YOU!"))
        T.ok(fr("THAT ENERGY OF YOURS THAT DISPERSES TRUE QI.").contains("que tu as"), fr("THAT ENERGY OF YOURS"))
        T.ok(fr("MY NAME IS OU YEZI, THOUGH.").contains("je m'appelle"), fr("MY NAME IS OU YEZI, THOUGH."))
        T.ok(fr("HIS ACUPUNCTURE SKILLS ARE AMAZING.").contains("talent"), fr("HIS ACUPUNCTURE SKILLS ARE AMAZING."))
        T.ok(fr("I MUST'VE BEEN TIRED.").contains("je devais être"), fr("I MUST'VE BEEN TIRED."))
        T.ok(fr("I MUST HAVE BEEN DREAMING.").contains("je devais être"), fr("I MUST HAVE BEEN DREAMING."))
        T.ok(fr("IN THE NAME OF KEEPING AN EYE OUT FOR ANY MOVEMENTS.").contains("sous prétexte"), fr("IN THE NAME OF KEEPING AN EYE OUT"))
        T.eq("L-LES NEUF CIEUX !!", TranslationPost.stutter("TH, THE NINE SKIE!!", "T-LES NEUF CIEUX !!"), "bégaiement à virgule")
        T.eq("NON, NON, PAS ÇA.", TranslationPost.stutter("NO, NO, NOT THAT.", "NON, NON, PAS ÇA."), "pas de lettre bégayée en français : rien")
        T.ok(IdiomHints.calques("Why did I not realize back then?", "Pourquoi n'avais-je pas réalisé ça à l'époque ?").isNotEmpty(), "« realize back then » : réaliser est un calque")
        T.ok(IdiomHints.calques("I will realize my dream.", "Je réaliserai mon rêve.").isEmpty(), "« realize my dream » : réaliser est juste")
        T.ok(IdiomHints.calques("THAT ENERGY OF YOURS.", "CETTE ÉNERGIE DE LA VÔTRE.").isNotEmpty(), "calque repéré")
        T.ok(IdiomHints.calques("MY NAME IS JIN.", "MON NOM EST JIN.").isNotEmpty(), "calque repéré")
        T.ok(IdiomHints.calques("I MUST'VE BEEN TIRED.", "JE DEVAIS ÊTRE FATIGUÉ.").isEmpty(), "bonne traduction : rien")
    }
}
