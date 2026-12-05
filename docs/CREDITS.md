# Licences et crédits des composants embarqués ou téléchargés

| Composant | Rôle | Licence |
|---|---|---|
| Gemma 4 E2B / E4B | traduction locale | Apache-2.0 |
| LiteRT-LM (Google AI Edge) | exécution de Gemma sur le téléphone | Apache-2.0 |
| ML Kit (reconnaissance de texte, traduction) | lecture du texte, traduction légère de repli | conditions Google ML Kit |
| PaddleOCR : détection PP-OCRv4, lecture PP-OCRv5 (anglais, coréen, unifié chinois/japonais/anglais), PP-OCRv4 (chinois), PP-OCRv3 (anglais), en ONNX | lecture du texte | Apache-2.0 |
| comic-text-and-bubble-detector (RT-DETR, version quantifiée) | détection des bulles et du texte hors bulle | Apache-2.0 |
| manga-ocr (module facultatif) | lecture du japonais vertical | Apache-2.0 |
| LaMa entraîné sur mangas et animés (AnimeMangaInpainting, MIT ; version ONNX à taille libre, Apache-2.0), module facultatif | effacement par IA du dessin sous le texte | MIT / Apache-2.0 |
| ONNX Runtime | exécution des modèles de lecture et d'effacement | MIT |
| Bibliothèque de polices libres (143 variantes robustes et 17 stylisées : Comic Neue, Bangers, Boogaloo, Chewy, Fredoka, Baloo 2, Nunito, Recursive, Patrick Hand, Kalam, Caveat, Anton, Bebas Neue, Oswald, Antonio, League Gothic, Archivo, Roboto Condensed, Noto Sans et Serif, Lora, Playfair Display, Cinzel, Courier Prime…) | rendu des traductions | SIL Open Font License 1.1, ou Apache-2.0 (Chewy, Luckiest Guy, Permanent Marker, Rock Salt, Special Elite) ; détail de chaque fichier dans `app/src/main/assets/fonts/lib/LICENSES.txt` ; liste et génération : `tools/fontlib/` |
| Dictionnaire anglais ENABLE | réparation du texte lu | domaine public |
| Liste des 10 000 mots anglais les plus fréquents (google-10000-english) | rangs de fréquence | données dérivées du corpus Google Trillion Word |
| Listes de filtres uBlock Origin / uAssets, EasyList, HaGeZi Pop-Up Ads ; liste de domaines AdAway | blocage des publicités | GPL-3.0 ; EasyList GPL-3.0 ou CC BY-SA 3.0 ; AdAway CC BY 3.0 — auteurs et liens dans `NOTICE.md` |
| AniList (API publique) | illustrations des œuvres et suggestions de noms | conditions d'utilisation de l'API AniList |
| Pepper&Carrot, David Revoy | pages des tests automatiques (pas dans l'application) | CC BY 4.0 |

Les mascottes et l'icône de l'application sont des dessins originaux de ce projet (scripts dans `tools/icon/`).

Évalués puis écartés (pas dans l'application) : MI-GAN (effacement sur dessin), détection PP-OCRv5 mobile, Hy-MT2 (traduction).
