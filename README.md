# Manhwa Translator

Application Android : un navigateur qui traduit les mangas, manhwas et manhuas **directement sur le téléphone**.
La lecture du texte (OCR) et la traduction sont locales : aucun compte, aucune clé d'API, aucune limite, aucun envoi de vos pages à un serveur de traduction.
Une fois les modèles téléchargés, tout fonctionne sans connexion (hors chargement du site lui-même).

## Installer
1. Ouvrez la page **Releases** du dépôt et téléchargez le dernier `ManhwaTranslator-debug.apk`.
2. Installez-le (autorisez l'installation depuis cette source si Android le demande).

## Mises à jour
- Toutes les versions sont signées avec **la même clé fixe** : une nouvelle version s'installe par-dessus la précédente, sans désinstaller,
  et garde réglages, bibliothèque, glossaire, corrections et modèles.
- Réglages → carte **Mise à jour de l'application** : vérification au lancement (au plus toutes les six heures), nouveautés, téléchargement reprenable et vérifié
  (taille et somme de contrôle), puis installation par Android. Rien ne se télécharge sans appui sur le bouton ; une pastille signale une version disponible.
- L'APK du téléphone ne contient que l'architecture arm64. Deux modules sont facultatifs et téléchargés à la demande (Réglages → Modèles) :
  le lecteur de **japonais vertical** (manga-ocr, environ 100 Mo) et l'**effacement par IA** du dessin sous le texte (LaMa, environ 200 Mo).

## Première utilisation
1. Réglages → **Modèles** : téléchargez **Gemma 4 E4B** (3,7 Go, Wi-Fi recommandé, application ouverte ; téléchargement vérifié et reprenable)
   ou **Gemma 4 E2B** (2,6 Go, plus rapide, un peu moins bon).
2. Ouvrez un site de lecture dans le navigateur, puis un chapitre, et touchez la **mascotte** (la petite pelote de la barre d'onglets) :
   elle active ou coupe la traduction de la page. Elle est blanche sur l'original et prend sa couleur quand la page est traduite.
   La traduction ne se lance jamais seule sur les pages du site (accueil, listes d'œuvres).
3. La traduction suit votre lecture, page par page, la page regardée en premier.

## Ce que fait l'application
- **Navigateur** : barre d'adresse, précédent/suivant, favoris, historique, **double appui pour le plein écran**, **mode Ninja** (navigation privée :
  rien n'est enregistré), **blocage des publicités** (moteur de filtres uBlock Origin / EasyList / HaGeZi, pop-ups, redirections et superpositions),
  réglable par site.
- **Bibliothèque** : œuvres avec leur illustration, avancement par chapitre, reprise de la lecture, fiche d'œuvre avec synopsis en français ; accueil avec
  « reprendre » en un geste, œuvres en cours et tuiles de vos sites. Une œuvre lue **en VF sur un site de scans français** et **traduite** ailleurs n'a qu'une fiche :
  ses chapitres des deux sites y sont rangés dans l'ordre, chacun marqué de sa provenance (même titre : réunies d'elles-mêmes ; sinon « Regrouper avec… »).
  Dans la fiche, chapitres VF et chapitres traduits ont chacun leur partie, fermée par un raccourci vers la page de l'œuvre sur son site (non compté) ; plusieurs
  œuvres se fusionnent depuis la sélection. Un chapitre en VF n'est jamais traduit (langue du site, puis texte lu sur les images ; ⋮ › « Site en VF » pour
  corriger). Tous les chapitres d'une œuvre s'ajoutent d'un coup depuis la page de l'œuvre (« Non lus » ; une liste partielle est complétée d'après le modèle
  d'adresse du site). Sélection de plusieurs œuvres ou chapitres pour les retirer d'un coup ; vider le cache des
  traductions efface aussi les « Traduit à N % » ; « Effacer l'historique de lecture » choisit ce qui part et sur quelle période.
- **Lecture du texte** (OCR), plusieurs moteurs fusionnés : ML Kit, **PaddleOCR** (PP-OCRv5 pour l'anglais, le coréen et le japonais horizontal,
  PP-OCRv4 pour le chinois), un **détecteur de bulles et de texte** (RT-DETR) qui repère aussi le texte hors bulle, et **manga-ocr** pour le japonais vertical.
  Un filtre écarte filigranes, crédits et débris ; un dictionnaire anglais répare mots collés et lettres mal lues avant traduction.
- **Traduction** par **Gemma 4** (LiteRT-LM, sur le GPU du téléphone) : toute la page d'un coup, avec les derniers dialogues du chapitre, la **mémoire de l'œuvre**
  (noms, termes, ton des personnages), le **glossaire**, le vocabulaire du genre et des consignes de traducteur ; narration, pensées et dialogues sont distingués.
  Chaque ligne passe des contrôles (mots anglais restants, contenu perdu, noms modifiés, phrase inventée, négation perdue…) et est refaite avec son contexte
  si besoin ; les expressions toutes faites relevées dans les journaux sont données au modèle (une seule version par idée), et les fautes de français
  sans ambiguïté corrigées (« qu'est-ce qui se passe », élisions, « c'est un… », « je m'appelle », apostrophe sans article), avec une typographie
  française uniforme à l'affichage.
  Les **onomatopées** sont laissées telles quelles (réglage pour les traduire). ML Kit reste disponible comme option légère, de qualité inférieure.
- **Rendu** : le texte d'origine est effacé (aplat dans les bulles, fond reconstruit sur les dégradés, **effacement par IA** sur les dessins si le module
  est installé), puis la traduction est posée **à la taille et à l'emplacement du texte d'origine**, dans la forme réelle de la bulle, avec sa couleur, son contour
  et son inclinaison, et une police choisie parmi **143 variantes de polices libres** (plus 17 polices stylisées) par comparaison de style avec le lettrage d'origine.
- **Corrections** : appui long sur une traduction pour la corriger ; **éditeur** plein écran (zone rectangle ou pinceau, texte, position, taille, police,
  défaire/refaire) ; **gomme** à traductions ; textes ou images à **ignorer** (filigranes, bandeaux) ; centre des corrections ; un terme ajouté au glossaire
  ne retraduit que les textes concernés, avec aperçu. Noms proposés d'après AniList.
- **Réglages** rangés en groupes avec recherche, réglages rapides pendant la lecture, thème et mascotte réglables.
- **Journal de traduction** (Réglages → Exporter) : texte lu, traduction, problèmes détectés, vitesse et fluidité de l'écran, et pourquoi une page déjà
  traduite l'est à nouveau. Il reste sur le téléphone ; c'est ce fichier qui sert à signaler un défaut.
- **Cache** : une page déjà traduite se réaffiche instantanément.

## Limites connues
- Lettrages très stylisés ou très petits : l'OCR peut se tromper ; Réglages → **Diagnostic** montre ce qui est détecté (vert) ou écarté (rouge).
- La traduction prend environ 5 à 20 s par page sur un téléphone récent ; de longues séances font chauffer le téléphone (la cadence baisse alors).
- Sur un dessin chargé, le fond reconstruit derrière un texte effacé peut paraître flou.
- L'anglais vers le français est la combinaison la plus travaillée ; coréen, chinois et japonais sont moins testés.
- Traduction : le tutoiement est suivi par personnage et par mot d'adresse (« mortel », « maître »…) d'un chapitre à l'autre, mais sans nom ni mot d'adresse
  dans la bulle, le modèle ne sait pas qui parle à qui et peut encore changer de forme ; les noms des stades de puissance
  (« Pinnacle Realm »…) ne sont pas encore uniformisés ; une même page peut être traduite un peu différemment d'une fois à l'autre.
- Pas encore : onglets multiples, NPU.

## Développement et tests
- `core/` : logique en Kotlin pur (regroupement des bulles, mise en page, effacement, polices, consignes et contrôles de traduction, caches, file d'attente,
  bloqueur, mises à jour) : environ 570 tests, `gradle :core:test`.
- `app/` : application Android (Compose, WebView, ML Kit, ONNX Runtime, LiteRT-LM) ; `app/native/gpuprio` : petit calque OpenCL qui donne au modèle
  une priorité GPU basse pour que l'écran reste fluide (voir `docs/ARCHITECTURE.md`).
- GitHub Actions (`.github/workflows/build.yml`) : tests du cœur, compilation de l'APK, publication en Release (chaque envoi sur `main`), puis
  **tests de bout en bout sur émulateur** (faux site de lecture avec pages Pepper&Carrot, CC-BY 4.0, et pages synthétiques ; captures, rapports, mesures).
  Lancement manuel : `suite` = `quick` (ML Kit, traduction et interface en parallèle), `full` (avec Gemma), `lab` (banc de traduction),
  `nav` (changement de chapitre pendant une traduction), `perf` (mesures comparées). Résultats publiés dans les branches `e2e-<suite>-<branche>`.
- État détaillé : [docs/STATUS.md](docs/STATUS.md) ; architecture : [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Licences et crédits
Voir [docs/CREDITS.md](docs/CREDITS.md) et [NOTICE.md](NOTICE.md) (modèles, polices, dictionnaires, listes du bloqueur).
Pages de test : *Pepper&Carrot* par David Revoy (CC-BY 4.0), https://www.peppercarrot.com.
