package app.manhwa.core

import java.io.File

/** Polices choisies à la main pour un style de lettrage d'une œuvre ([SeriesFonts]). */
fun seriesFontsTests() {
    fun z(vararg v: Float) = FloatArray(StyleModel.DIM_OUT) { v.getOrElse(it) { 0f } }

    T.test("police de l'œuvre : un style proche reçoit la police choisie, un style éloigné ou une autre œuvre non") {
        val sf = SeriesFonts(null)
        sf.set("serie-a", z(1f, 2f), "smythe", now = 1)
        T.ok(sf.find("serie-a", z(1.5f, 2.5f))?.font == "smythe", "style voisin (écart 0,7) : police de la règle")
        T.ok(sf.find("serie-a", z(9f, 2f)) == null, "style éloigné (écart 8) : rien")
        T.ok(sf.find("serie-b", z(1f, 2f)) == null, "autre œuvre : rien")
        T.ok(sf.find(null, z(1f, 2f)) == null && sf.find("serie-a", null) == null, "œuvre ou style inconnus : rien")
    }

    T.test("police de l'œuvre : le dernier choix pour un style remplace le précédent, « Automatique » retire la règle") {
        val sf = SeriesFonts(null)
        sf.set("s", z(1f), "smythe", now = 1)
        sf.set("s", z(1.2f), "sedgwick", now = 2)
        T.ok(sf.count("s") == 1 && sf.find("s", z(1f))?.font == "sedgwick", "une seule règle, la dernière")
        sf.set("s", z(20f), "mansalva", now = 3)
        T.ok(sf.count("s") == 2 && sf.find("s", z(19f))?.font == "mansalva" && sf.find("s", z(1f))?.font == "sedgwick", "deux styles distincts, deux règles")
        sf.set("s", z(1.1f), null, now = 4)
        T.ok(sf.count("s") == 1 && sf.find("s", z(1f)) == null, "retour à l'automatique pour ce style seulement")
        T.ok(sf.signature("s") == "mansalva@3" && sf.signature("autre") == "", "signature (clé du dessin mis de côté)")
    }

    T.test("police de l'œuvre : gardée dans un fichier, relue, règles d'un autre modèle de style ignorées") {
        val f = File.createTempFile("series-fonts", ".tsv"); f.delete()
        try {
            val sf = SeriesFonts(f)
            sf.set("Œuvre\tétrange\n", z(3f, -1f), "amaticsc-bold", now = 5)
            val again = SeriesFonts(f)
            T.ok(again.find("Œuvre\tétrange\n", z(3f, -1f))?.font == "amaticsc-bold", "relue (nom d'œuvre avec tabulation et retour à la ligne)")
            f.appendText("x\tsmythe\t9\tautre-modele\t" + z(3f, -1f).joinToString(",") + "\n" + "ligne abîmée\n")
            val third = SeriesFonts(f)
            T.ok(third.find("x", z(3f, -1f)) == null && third.count("Œuvre\tétrange\n") == 1, "règle d'un autre modèle ignorée, ligne abîmée sautée")
        } finally { f.delete() }
    }

    T.test("police pour toutes les œuvres : vaut partout, une règle de l'œuvre passe avant, entre dans la signature de chaque œuvre") {
        val sf = SeriesFonts(null)
        sf.set(SeriesFonts.ALL, z(1f), "allura", now = 1)
        T.ok(sf.find("a", z(1.2f))?.font == "allura" && sf.find(null, z(1.2f))?.font == "allura", "toutes les œuvres, et sans œuvre connue")
        sf.set("a", z(1f), "mansalva", now = 2)
        T.ok(sf.find("a", z(1f))?.font == "mansalva" && sf.find("b", z(1f))?.font == "allura", "l'œuvre d'abord, les autres gardent la règle commune")
        T.ok(sf.signature("b") == "*allura@1" && sf.signature("a").contains("mansalva@2"), "signature")
        sf.set(SeriesFonts.ALL, z(1f), null, now = 3)
        T.ok(sf.find("b", z(1f)) == null && sf.find("a", z(1f))?.font == "mansalva", "règle commune retirée seule")
    }

    T.test("police de l'œuvre : au plus ${SeriesFonts.PER_SERIES} règles par œuvre, les plus anciennes partent") {
        val sf = SeriesFonts(null)
        for (i in 0 until SeriesFonts.PER_SERIES + 5) sf.set("s", z(i * 20f), "smythe", now = i.toLong())
        T.ok(sf.count("s") == SeriesFonts.PER_SERIES && sf.find("s", z(0f)) == null && sf.find("s", z((SeriesFonts.PER_SERIES + 4) * 20f)) != null, "plafond")
    }

    T.test("bibliothèque : écritures à la main dans le modèle de style, Allura et Road Rage au choix, Smythe et Sedgwick retirées") {
        for (id in listOf("mansalva", "amaticsc-bold")) T.ok(FontLibrary.spec(id) != null && id in StyleModel.ids && FontLibrary.spec(id)?.auto == false, "$id dans la bibliothèque et le modèle, au choix")
        for (id in listOf("allura", "roadrage")) T.ok(FontLibrary.styled.any { it.id == id } && id !in StyleModel.ids, "$id parmi les polices stylisées")
        for (id in listOf("smythe", "sedgwick")) T.ok(FontLibrary.spec(id) == null && id !in StyleModel.ids, "$id retirée")
        T.ok(StyleModel.ids.size * StyleModel.DIM_OUT == StyleModel.flat.protos.size && StyleModel.ids.size * StyleModel.DIM_IN == StyleModel.all.raw.size, "centres et mesures brutes pour chaque police")
        T.ok(StyleModel.ids == StyleModel.ids.sorted(), "identifiants triés")
    }
}
