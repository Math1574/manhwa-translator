# Rapport de test automatique

## perf_essai_ia
- durée 54s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (4501 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 21.4s (max 28.1s)
- origine des octets des images : page × 6 · durée moyenne d'obtention 189 ms
- durées moyennes par image (6) : obtention 189 ms · lecture du texte 5148 ms · traduction 480 ms · affichage 4475 ms
- détail de la lecture (dernière image) : ML Kit 1978 ms · Paddle 3866 ms · détecteur 2557 ms · total 3867 ms (en parallèle)
- lecture Paddle :  [y=0 langue=en boîtes=15 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=10 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=7 texte_bulle=7 texte_libre=0]
- OCR : 140 lignes (107 utilisées, 33 écartées) · bulles affichées 0 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|

## perf_essai_iareaff
- durée 32s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (4503 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 7.9s (max 11.4s)
- origine des octets des images : page × 6 · durée moyenne d'obtention 370 ms
- durées moyennes par image (6) : obtention 370 ms · lecture du texte 0 ms · traduction 0 ms · affichage 7083 ms
- OCR : 0 lignes (0 utilisées, 0 écartées) · bulles affichées 0 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|

## perf_essai_prep
- durée 84s · images 0 · traitées 0 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (22552 ms)
- note : gemma prêt : E2B=false E4B=false
- OCR : 0 lignes (0 utilisées, 0 écartées) · bulles affichées 0 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|

## perf_essai_reaff
- durée 36s · images 31 · traitées 31 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (4510 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 2.0s (max 4.5s)
- origine des octets des images : page × 31 · durée moyenne d'obtention 141 ms
- durées moyennes par image (31) : obtention 141 ms · lecture du texte 0 ms · traduction 0 ms · affichage 302 ms
- OCR : 0 lignes (0 utilisées, 0 écartées) · bulles affichées 0 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|

## perf_essai_trad
- durée 100s · images 31 · traitées 31 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (4503 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 9.7s (max 46.1s)
- origine des octets des images : page × 31 · durée moyenne d'obtention 231 ms
- durées moyennes par image (31) : obtention 231 ms · lecture du texte 1637 ms · traduction 196 ms · affichage 4053 ms
- détail de la lecture (dernière image) : ML Kit 3458 ms · Paddle 4773 ms · détecteur 3947 ms · total 4773 ms (en parallèle)
- lecture Paddle :  [y=0 langue=en boîtes=14 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=4 dont_étroites=3 bords=0] [y=1184 langue=en boîtes=6 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=1 dont_étroites=1 bords=0] [zones : bulles=4 texte_bulle=4 texte_libre=0]
- OCR : 108 lignes (60 utilisées, 48 écartées) · bulles affichées 0 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|


## Bloqueur de publicités (émulateur)

(scénario non exécuté ou sans rapport)

## Interface (émulateur)

| vérification | résultat |
|---|---|

**Interface : 0/0 vérifications réussies**

# Problèmes détectés
- perf_essai_prep: aucune image traitée
- bloqueur : pas de rapport