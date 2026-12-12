# Architecture

Deux modules : `core/` (Kotlin pur, testable sur ordinateur, sans Android) et `app/` (Android : interface Compose, WebView, moteurs de lecture et de traduction).

## Chemin d'une page
1. **Collecte** (`Overlay.kt`, script injecté dans la WebView) : le script liste les images de la page (y compris chargement différé, MutationObserver),
   envoie leurs adresses et positions. Les images sont relues dans la WebView elle-même (protocole de débogage : mêmes cookies, Referer et protections que la page).
   Deux images collées dont une bulle est coupée sont traitées ensemble (`Seams.kt`).
2. **File d'attente** (`PageQueue`, 4 pages en cours à la fois) : la page regardée passe en premier ; lecture du texte et dessin sont chacun exclusifs,
   l'ordre d'affichage est respecté (`OrderedTurn`). Les fils de travail tournent en priorité basse pour le processeur (`WorkPriority`).
3. **Lecture du texte** : ML Kit, PaddleOCR (ONNX Runtime : détection PP-OCRv4, lecture PP-OCRv5 / PP-OCRv4 selon la langue), détecteur de bulles et de texte
   RT-DETR (`ComicDetector`, tuiles pour les webtoons) et manga-ocr pour le japonais vertical, lancés en parallèle (un à la fois quand le téléphone chauffe).
   Fusion (`OcrFusion`), réparation (`OcrRepair`, dictionnaires), regroupement en blocs (`BlockGrouper`), vérification des bulles (`BubbleVerifier`),
   ordre de lecture, filtres (filigranes, onomatopées, textes ignorés, débris hors bulle : `JunkFilter.isFragment`).
4. **Traduction** (`LlmTranslator`, `LlmPrompt`, `TranslationBatcher`) : Gemma 4 par LiteRT-LM (`Llm.kt`), plusieurs pages regroupées en un appel ;
   contexte du chapitre, mémoire de l'œuvre (`SeriesMemory`), glossaire, vocabulaire du genre ; contrôles ligne par ligne (`TranslationChecks`) et reprise
   des lignes fautives avec leur contexte ; expressions toutes faites (`IdiomHints`), termes du genre et titres coupés entre deux bulles (`GenrePacks`),
   retouches de français sans ambiguïté (`TranslationPost`), accords et typographie française (`FrenchAgreement`, `TextFormat`, `Typography`).
   Le registre (tu / vous) est suivi par nom et par mot d'adresse (« mortal », « master »…), dans le chapitre (contrôle et rappel) et d'un chapitre
   à l'autre (`SeriesMemory`, lignes « R »). Le banc d'essai (`.github/workflows/tbench.yml`) peut comparer des modèles (variante « model »).
   Les motifs s'écrivent avec des classes Unicode explicites : le drapeau en ligne « U » de la JVM n'existe pas sur Android.
5. **Effacement** (`TextErase`, `Erasure`, `ArtFill`) : aplat exact sur fond uni, reconstruction multi-échelle sur fond lisse, lettres seules sur dessin ;
   module facultatif d'effacement par IA (`AiEraser`, LaMa manga en ONNX, pleine résolution).
6. **Mise en page et dessin** (`BlockLayout`, `ShapeLayout`, `StyleMatcher`, `Render.kt`) : texte à la taille et à l'emplacement d'origine, dans la forme
   de la bulle, couleur, contour et inclinaison mesurés, police choisie par comparaison de style (143 variantes robustes, 17 stylisées).
   Le lettrage est décomposé (`Lettering`) à partir de l'écart de chaque pixel au fond reconstruit : profil de cet écart selon la distance aux lettres
   (contour net, lueur douce et cohérente — un fond texturé mal reconstruit s'écarte dans tous les sens, une lueur dans un seul), lettres de la couleur
   du fond révélées par leur lueur (trous unis entourés d'une lueur qui s'éteint peu à peu), dégradé du remplissage (ajustement linéaire au cœur des traits).
   `TextPaint` en tire la peinture ; `Render.kt` redessine la lueur (texte épaissi, flouté, deux passes) et le dégradé (`LinearGradient` sur tout le texte placé).
   Polices ajoutées au choix (builds 323-324) : Mansalva et Amatic SC (écriture à la main, dans le modèle de style sans le réapprendre :
   `tools/fontlib/add_to_style_model.py`), Allura (script) et Road Rage (titres) parmi les polices stylisées. `SeriesFonts` : la police choisie à la main dans l'éditeur vaut, si on le demande, pour tous les textes de même style
   de l'œuvre ou de toutes les œuvres (clé `SeriesFonts.ALL`, la règle de l'œuvre passe avant ; point de l'espace de style commun à moins de `MEMORY_RADIUS`), avant le choix automatique ; ses règles entrent dans la clé du dessin mis de côté.
7. **Affichage** : les morceaux dessinés sont envoyés à la page (`window.__mt.apply`) et posés en positionnement absolu dans le document :
   ils suivent défilement et zoom, sans permission de superposition.
8. **Caches** : résultat de lecture et de traduction (`ResultCache`) et dessin final (`RenderCache`, 200 Mo, clé : page, corrections, réglages qui touchent
   le rendu, version) : une page déjà traduite se réaffiche sans recalcul. Un index des images déjà traduites (`TranslationSeen`) dit au journal
   pourquoi une image est traduite une seconde fois, et sert à vérifier la traduction notée dans la bibliothèque (`TranslationAudit`).

## Moteur de traduction sur le GPU
- Ordre d'essai : GPU en 32 bits avec décodage spéculatif adaptatif, GPU 32 bits, GPU 16 bits, CPU. Gardes contre les plantages natifs (`GpuGuard`) :
  une marque est écrite avant chaque appel natif tant que la version n'a réussi aucune génération ; plantage confirmé par Android → l'option en cause est coupée
  pour cette version.
- **Priorité GPU basse** (`GpuPriority.kt`, `app/native/gpuprio`) : le modèle et l'écran partagent le GPU ; à priorité égale, l'écran attendait derrière
  chaque gros lot du modèle (saccades). LiteRT-LM prévoit une priorité basse (`gpu_context_low_priority`) non exposée en Kotlin : un calque `libmtcl.so`
  (nom interne `libOpenCL.so`, dépendant du vrai pilote par son chemin complet) remplace à la création du contexte et de la file OpenCL la priorité normale
  par la basse (`cl_qcom_priority_hint`, `cl_khr_priority_hints`) et laisse toutes les autres fonctions au vrai pilote. La sonde `libmtclprobe.so` vérifie
  tout avant de le garder (sinon il est retiré et rien ne change). Compilation par `ci/build_native.sh` (NDK), avec un essai sur ordinateur (`hosttest/`).

## Navigateur
- Vue web (`Controller.obtainWebView`) : déclarée « remplir le parent » (`MATCH_PARENT`) avant d'être posée dans l'interface. Ajoutée sans paramètres, elle aurait
  la hauteur par défaut « s'adapter au contenu », et la vue web de Chromium calcule alors la page avec une hauteur nulle (`ForceZeroLayoutHeight`) : toutes les
  hauteurs d'écran des sites (`vh`, `dvh`, `svh`, `lvh`) valaient 0, et leurs fenêtres limitées en hauteur (recherche, liste des chapitres, menus) étaient
  écrasées à 2 px derrière leur voile flou. Vérifié sur émulateur avec `ci/diagflou` (page `kb.html`, unités et fenêtre façon rimu).
- Bloqueur (`FilterEngine`, `AdBlocker`, `NavigationPolicy`, `AdGuardScript`) : listes uBlock Origin / EasyList / HaGeZi réassemblées chaque semaine
  (`tools/adblock/build_lists.py`, workflow `adblock-lists.yml`), pop-ups, redirections, superpositions ; réglable par site. Le script de garde neutralise, même
  bloqueur éteint, les transitions animées des sites (View Transitions), qu'un redimensionnement de la vue interrompait. Une erreur HTTP de la page principale (503 d'un
  contrôle anti-robot…) ne montre sa bannière que si la page reste vide (`Controller.judgeHttpError`).
- Fenêtres des sites (recherche, liste des chapitres) : quand le site met le curseur dans un de ses champs juste après un appui, le script de page demande le clavier
  (`AndroidMT.wantKeyboard` → `Controller.showPageKeyboard`) : la vue web ne l'ouvre d'elle-même que pour un appui posé sur le champ (Chrome, lui, l'ouvre). Un appui
  auquel le site répond (fenêtre qui s'ouvre ou se ferme, défilement bloqué, champ qui a le focus, commande fixe ou icône du site) ne range ni ne ressort les barres :
  elles changeaient la taille de la page au moment même où le site posait sa fenêtre. Journal de bug : `fenetre-site` (structure de la fenêtre d'un site ouverte par un
  appui, champ actif, état de la page, clavier, barres) et `clavier-page` (le clavier demandé ne s'est pas ouvert). Le script de garde laisse `window.open` modifiable : une page qui déclare
  sa propre fonction `open` garde un script qui s'exécute. Banc d'essai des scripts injectés dans un vrai Chrome : `ci/guardjs/run.mjs` ; diagnostic sur émulateur
  (le clavier s'ouvre-t-il ? les barres bougent-elles ?) : `ci/diagflou/emu.sh`.
- Bibliothèque (`Library`, `SeriesStore`, illustrations `CoverArt` / AniList), mode Ninja (`Ninja.kt` : rien d'enregistré), mises à jour (`Updater`, `Updates`).
  Une fiche réunit les œuvres de même titre (site et mentions « VF », « scan » ignorés) et celles regroupées à la main (`SeriesLink`) ; la langue de chaque page
  (`PageLanguage` : langue déclarée et mots du site, puis mots lus sur les images) range ses chapitres comme « VF » ; un chapitre VF n'est jamais traduit (garde
  dans `Controller.start`). Les listes de chapitres des sites (`ChapterCatalog`, navigateur caché `ChapterListFetcher`) sont gardées à part (`chapters.tsv`).
  Le titre d'une œuvre se lit dans l'adresse ; quand le site y met un numéro d'identifiant (« 831-the-beginning-after-the-end ») que le titre de ses pages ne porte pas,
  le numéro est retiré à l'affichage et au regroupement (`TitleFix`, `BrowsingLibrary.idFix` : la clé d'œuvre ne change pas ; un titre qui commence vraiment par un nombre,
  comme « 86 Eighty-Six », n'est jamais touché).

## Mesures et journal
- Journal de traduction (`Journal.kt`, exporté depuis les Réglages) : par page, texte lu, traductions, temps de chaque étape, état du téléphone (chauffe, fréquences),
  moteur utilisé et priorité GPU ; pages bloquées (piles des fils) ; fluidité de l'écran pendant le travail (`Smoothness.kt` : images en retard avec et sans
  le modèle, blocages du fil principal avec leur pile).
- Journal de bug (`BugJournal`, `bugs.jsonl`, réglage `bugJournal`, coupé par défaut, jamais en mode Ninja ; Réglages › Avancé › Diagnostic, export
  `journal-bug-*.txt`) : à part, pour les problèmes du navigateur et de l'interface. `session` (application, Android, appareil, vue web, écran, clavier, réglages),
  `vue-web`, `page-debut` / `page-fin` / `navigation`, `etat-page` (vue web : tailles, paramètres de mise en page, focus, clavier, barres, mémoire ; page : 50vh
  mesurés contre la hauteur de la fenêtre, défilement, calques fixes, champ actif, cadres, éléments au centre), `console` (tous niveaux), `erreur-reseau`,
  `erreur-http`, `bloque` (règle du bloqueur), `lien` (décision de navigation), `appui` (décision du script de page et sa raison), `barres` (et pourquoi),
  `plein-ecran`, `clavier`, `clavier-demande`, `focus`, `taille-vue`, `vue-attachee` / `vue-retiree`, `fenetre-site`, `rendu-perdu`, `onglet`, `application`,
  `plantage`, `arret`. Les évènements nombreux sont plafonnés par page (`Controller.bugAllow`, totaux dans `totaux-page`) ; « Journal de bug : marquer ce
  moment » (menu de la page) prend un relevé `etat-page` à la demande.

## Tests
- `core/src/test` : tests du cœur (`gradle :core:test`).
- `ci/e2e.sh` et `ci/analyze.py` : tests de bout en bout sur émulateur (faux site `ci/fixtures`, scènes de traduction, contrôles d'interface, bloqueur) ;
  `ci/e2e_perf.sh` : mesures comparées entre versions ; `ci/lab`, `ci/tbench` : bancs d'essai de traduction.
