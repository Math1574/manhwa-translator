# État du projet (5 décembre 2026, build 304)

## Vérifié sur un vrai téléphone (Android 16, puce Snapdragon, retours d'utilisation et journaux exportés)
- Installation et mises à jour par-dessus la version précédente, sans désinstaller.
- Traduction anglais → français avec Gemma 4 E4B sur le GPU (calculs en 32 bits) : environ 5 à 20 s par appel du modèle selon la quantité de texte ;
  qualité jugée correcte, encore en cours d'amélioration (voir « Priorité actuelle »).
- Fluidité pendant la traduction : plus de saccades depuis le build 304 (le modèle passe en priorité GPU basse, l'écran passe devant) ;
  journal du 5 décembre : 0,4 % d'images de l'écran en retard pendant que le modèle calcule, aucune image figée.
- Réaffichage instantané d'une page déjà traduite ; travail lourd (lecture du texte, effacement) en priorité basse pour le processeur.
- Lecture sur des sites réels (chargement différé, images protégées), blocage des publicités, bibliothèque, plein écran, mode Ninja.

## Vérifié automatiquement (émulateur Android sur GitHub Actions, suite quick)
- 26 scènes de traduction (pages réelles Pepper&Carrot et synthétiques, anglais, coréen, chinois, japonais) : texte lu, traductions, effacement, rendu sans
  débordement ni chevauchement, effacement par IA, bloqueur de publicités (17 contrôles).
- Interface : environ 120 contrôles (navigation, bibliothèque, réglages, éditeur, mascotte…). L'émulateur lui-même plante parfois en fin de série
  (défaut de son rendu logiciel, pas de l'application).
- Cœur : environ 570 tests.

## Non vérifiable sur l'émulateur
- Le GPU du téléphone (OpenCL) : la vitesse de Gemma, le calcul en 32 bits et la priorité basse ne se vérifient que sur un vrai téléphone, par le journal.
  Gardes en place : un plantage natif au premier essai d'une nouvelle version coupe la fonction en cause pour cette version.

## Limites connues
- OCR : lettrages très stylisés ou minuscules parfois mal lus ; japonais vertical non lu sans le module manga-ocr.
- Chauffe sur les longues séances : le téléphone baisse sa cadence et la traduction ralentit.
- Fond reconstruit parfois flou derrière un texte effacé sur un dessin chargé.
- Coréen, chinois et japonais moins travaillés que l'anglais.
- Pas encore : onglets multiples, NPU.

## Priorité actuelle
- Perfectionner la traduction anglais → français et corriger les défauts restants, à partir des journaux exportés.

## Pistes étudiées et mises de côté
- PP-OCRv6 Manga v0.3 (japonais et chinois, pas de coréen) : à mesurer contre manga-ocr et PP-OCRv4 le jour où ces langues redeviennent prioritaires.
- LiteRT-LM 0.20 (LiteRT 2.4) : gains annoncés surtout pour d'autres modèles ; à reprendre avec la mise en mémoire de la consigne de traduction d'une page à l'autre.
- Reconnaissance de police par réseau de neurones : les modèles existants classent parmi leurs propres catalogues ; l'appariement de style actuel est conservé.
- Écartés après mesure : MI-GAN (effacement), détection PP-OCRv5 mobile (moins bon rappel), Hy-MT2 (moins bon que Gemma).
- Abandonnés : répartition du travail avec un ordinateur ; widgets et nouvelles fonctions remis à plus tard.
