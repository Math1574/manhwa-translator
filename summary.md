# Rapport de test automatique

## adblock_mlkit
- durée 43s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7510 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.4s (max 23.4s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w900-d62×6 ; classes : condensed×6
- origine des octets des images : page × 1 · durée moyenne d'obtention 518 ms
- durées moyennes par image (1) : obtention 518 ms · lecture du texte 14302 ms · traduction 425 ms · affichage 5937 ms
- détail de la lecture (dernière image) : ML Kit 3728 ms · Paddle 14224 ms · détecteur 8096 ms · total 14225 ms (en parallèle)
- blocage des publicités : 5 requêtes ou redirections bloquées · adresse finale http://10.0.2.2:8000/adtest.html
- mémoire de l'application (PSS) : 671 Mo
- lecture Paddle :  [y=0 langue=en boîtes=24 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=1] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=7 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 22 lignes (21 utilisées, 1 écartées) · bulles affichées 6 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| PLEASE... TAKE ME AS YOUR DISCIPLE! | PLAÎT ... PRENDS-MOI COMME DISCIPLE! |
| I CAN'T BELIEVE YOU CAME ALL THE WAY HERE. | JE NE PEUX PAS CROIRE QUE TU VIENNES TOUT LE CHEMIN ICI. |
| WHO ARE YOU? WHAT DO YOU WANT FROM ME? | QUI ES-TU? QU'ATTENDS-TU DE MOI? |
| THE MASTER WILL NOT SEE ANYONE TODAY. | LE MAÎTRE NE VERRA PERSONNE AUJOURD'HUI. |
| DO I HAVE NO CHOICE BUT TO KILL HIM? | EST-CE QUE JE N'AI PAS D'AUTRE CHOIX QUE DE LE TUER? |
| NO CHOICE BUT TO KILL HIM? | PAS D'AUTRE CHOIX QUE DE LE TUER? |

## chapter_end_mlkit
- durée 118s · images 9 · traitées 9 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6001 ms)
- note : gemma prêt : E2B=false E4B=false
- note : fin de chapitre : {"latched":true,"latchedAfterMs":2502,"totalBefore":2,"totalAfterStack":3,"doneAfterStack":3,"latchedAfterStack":true,"totalAfterLate":3,"stillLatched":true,"lateImages":2,"offer":true,"running":false,"totalAfterButton":9,"doneAfterButton":9,"buttonMs":43162}
- temps moyen par image : 25.0s (max 38.2s)
- rendu : 45/54 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : baloo2-w700×28, archivo-w900-d62×26 ; classes : comic×28, condensed×26
- origine des octets des images : page × 9 · durée moyenne d'obtention 236 ms
- durées moyennes par image (9) : obtention 236 ms · lecture du texte 6796 ms · traduction 873 ms · affichage 9910 ms
- détail de la lecture (dernière image) : ML Kit 3880 ms · Paddle 6825 ms · détecteur 4544 ms · total 6825 ms (en parallèle)
- fin de chapitre : 2 image(s) repérée(s) (2 pages attendues, les vignettes et l'image de commentaire en dessous ne comptent pas)
- arrêt de fin de chapitre : {'latched': True, 'latchedAfterMs': 2502, 'totalBefore': 2, 'totalAfterStack': 3, 'doneAfterStack': 3, 'latchedAfterStack': True, 'totalAfterLate': 3, 'stillLatched': True, 'lateImages': 2, 'offer': True, 'running': False, 'totalAfterButton': 9, 'doneAfterButton': 9, 'buttonMs': 43162}
- mémoire de l'application (PSS) : 895 Mo
- lecture Paddle :  [y=0 langue=en boîtes=24 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=1] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=7 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 194 lignes (173 utilisées, 21 écartées) · bulles affichées 54 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| Please... take me as your disciple! | Plaît ... Prends-moi comme disciple! |
| I can't believe you came all the way here. | Je ne peux pas croire que tu viennes tout le chemin ici. |
| Who are you? What do you want from me? | Qui es-tu? Qu'attends-tu de moi? |
| The master will not see anyone today. | Le maître ne verra personne aujourd'hui. |
| Do I have no choice but to kill him? | Est-ce que je n'ai pas d'autre choix que de le tuer? |
| You will regret this. | Vous le regretterez. |
| Please... take me as your disciple! | Plaît ... Prends-moi comme disciple! |
| I can't believe you came all the way here. | Je ne peux pas croire que tu viennes tout le chemin ici. |
| Who are you? What do you want from me? | Qui es-tu? Qu'attends-tu de moi? |
| The master will not see anyone today. | Le maître ne verra personne aujourd'hui. |
| Do I have no choice but to kill him? | Est-ce que je n'ai pas d'autre choix que de le tuer? |
| You will regret this. | Vous le regretterez. |
| Please... take me as your disciple! | Plaît ... Prends-moi comme disciple! |
| I can't believe you came all the way here. | Je ne peux pas croire que tu viennes tout le chemin ici. |

## pc_en_aierase_mlkit
- durée 53s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7502 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 28.9s (max 33.0s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 797 ms
- durées moyennes par image (3) : obtention 797 ms · lecture du texte 8014 ms · traduction 451 ms · affichage 6867 ms
- détail de la lecture (dernière image) : ML Kit 1352 ms · Paddle 3535 ms · détecteur 2773 ms · total 3535 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 1178 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_batch_anim_mlkit
- durée 48s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6001 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 24.6s (max 27.0s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 1248 ms
- durées moyennes par image (3) : obtention 1248 ms · lecture du texte 7722 ms · traduction 500 ms · affichage 3324 ms
- détail de la lecture (dernière image) : ML Kit 1375 ms · Paddle 3653 ms · détecteur 3095 ms · total 3655 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 965 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_batch_mlkit
- durée 45s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7502 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.8s (max 25.0s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 747 ms
- durées moyennes par image (3) : obtention 747 ms · lecture du texte 6187 ms · traduction 467 ms · affichage 5143 ms
- détail de la lecture (dernière image) : ML Kit 1324 ms · Paddle 3559 ms · détecteur 2986 ms · total 3562 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 953 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_lazy_mlkit
- durée 48s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6000 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 26.8s (max 28.9s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 646 ms
- durées moyennes par image (3) : obtention 646 ms · lecture du texte 8552 ms · traduction 658 ms · affichage 4744 ms
- détail de la lecture (dernière image) : ML Kit 1758 ms · Paddle 4677 ms · détecteur 3582 ms · total 4681 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 967 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_long_mlkit
- durée 203s · images 31 · traitées 31 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7514 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 22.2s (max 39.7s)
- rendu : 67/107 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : comicneue-bold×70, boogaloo×20, caveatbrush×10, sedgwick×5, chewy×2 ; classes : comic×92, brush×15
- origine des octets des images : page × 31 · durée moyenne d'obtention 249 ms
- durées moyennes par image (31) : obtention 249 ms · lecture du texte 5628 ms · traduction 646 ms · affichage 6870 ms
- détail de la lecture (dernière image) : ML Kit 2130 ms · Paddle 5586 ms · détecteur 3440 ms · total 5588 ms (en parallèle)
- long chapitre : durée moyenne des 12 premières 24.0s, des 12 dernières 20.3s
- débit : 9.1 images par minute
- traductions regroupées avec d'autres pages : 0/31 images
- mémoire de l'application (PSS) : 1013 Mo
- lecture Paddle :  [y=0 langue=en boîtes=14 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=4 dont_étroites=3 bords=0] [y=1184 langue=en boîtes=6 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=1 dont_étroites=1 bords=0] [zones : bulles=4 texte_bulle=4 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 416 lignes (255 utilisées, 161 écartées) · bulles affichées 107 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |
| Oh shoot, I fell asleep with the window open, again... | Oh tirer, je me suis endormi avec la fenêtre ouverte, encore une fois ... |
| ..it's so windy... | ... c'est tellement venteux ... |
| ...and why can I see Komona through the window? | ... Et pourquoi puis-je voir Komona à travers la fenêtre? |
| The Potion Contest! | Le concours de potion! |
| I must've... must've accidentally fallen asleep! | J'ai dû ... Doit être endormi accidentellement! |
| ...but? | ... mais? |
| Where am I ?!? | Où suis-je?!? |
| quack? | charlatan? |
| Carrot! You're so cute to have thought of bringing me to the Contest! | Carotte! Tu es si mignon d'avoir pensé à m'apporter au concours! |

## pc_en_mlkit
- durée 43s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7504 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.1s (max 24.4s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 1026 ms
- durées moyennes par image (3) : obtention 1026 ms · lecture du texte 6218 ms · traduction 499 ms · affichage 5071 ms
- détail de la lecture (dernière image) : ML Kit 851 ms · Paddle 3260 ms · détecteur 2651 ms · total 3260 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 936 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_once_mlkit
- durée 44s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6004 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 24.6s (max 26.0s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 604 ms
- durées moyennes par image (3) : obtention 604 ms · lecture du texte 6809 ms · traduction 571 ms · affichage 4774 ms
- détail de la lecture (dernière image) : ML Kit 1357 ms · Paddle 3583 ms · détecteur 2938 ms · total 3588 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 950 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_ref_mlkit
- durée 46s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6002 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 25.0s (max 26.4s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 807 ms
- durées moyennes par image (3) : obtention 807 ms · lecture du texte 7289 ms · traduction 463 ms · affichage 4606 ms
- détail de la lecture (dernière image) : ML Kit 1456 ms · Paddle 4311 ms · détecteur 3114 ms · total 4311 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 960 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_strict_mlkit
- durée 44s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6003 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.9s (max 25.2s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : réseau × 3 · durée moyenne d'obtention 531 ms
- durées moyennes par image (3) : obtention 531 ms · lecture du texte 6319 ms · traduction 376 ms · affichage 4978 ms
- détail de la lecture (dernière image) : ML Kit 901 ms · Paddle 3269 ms · détecteur 2525 ms · total 3271 ms (en parallèle)
- lecture dans la WebView impossible, motif : lecture par la WebView coupée (test)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 945 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_toggle_mlkit
- durée 115s · images 12 · traitées 12 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6001 ms)
- note : gemma prêt : E2B=false E4B=false
- note : bascule Original puis Traduit à 7 s (total/traitées/échecs avant : 12/0/0)
- temps moyen par image : 20.9s (max 33.5s)
- rendu : 26/42 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : comicneue-bold×28, boogaloo×6, caveatbrush×4, chewy×2, sedgwick×2 ; classes : comic×36, brush×6
- origine des octets des images : page × 16 · durée moyenne d'obtention 320 ms
- durées moyennes par image (16) : obtention 320 ms · lecture du texte 5464 ms · traduction 616 ms · affichage 4886 ms
- détail de la lecture (dernière image) : ML Kit 2996 ms · Paddle 7055 ms · détecteur 4225 ms · total 7055 ms (en parallèle)
- bascule Original/Traduit : 16 images traitées sur 12 repérées ; ['bascule Original puis Traduit à 7 s (total/traitées/échecs avant : 12/0/0)']
- traductions regroupées avec d'autres pages : 0/16 images
- mémoire de l'application (PSS) : 1019 Mo
- lecture Paddle :  [y=0 langue=en boîtes=8 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=4 dont_étroites=4 bords=2] [y=1184 langue=en boîtes=12 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=4 dont_étroites=2 bords=0] [zones : bulles=7 texte_bulle=7 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 199 lignes (127 utilisées, 72 écartées) · bulles affichées 42 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| Oh shoot, I fell asleep with the window open, again... | Oh tirer, je me suis endormi avec la fenêtre ouverte, encore une fois ... |
| ..it's so windy... | ... c'est tellement venteux ... |
| ...and why can I see Komona through the window? | ... Et pourquoi puis-je voir Komona à travers la fenêtre? |
| The Potion Contest! | Le concours de potion! |
| I must've... must've accidentally fallen asleep! | J'ai dû ... Doit être endormi accidentellement! |
| ...but? | ... mais? |
| Where am I ?!? | Où suis-je?!? |

## pc_ja_mlkit
- durée 63s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · JA→FR
- note : modèle ja : ready (6003 ms)
- note : modèle fr : ready (1503 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 35.4s (max 44.1s)
- rendu : 3/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 3 · durée moyenne d'obtention 635 ms
- durées moyennes par image (3) : obtention 635 ms · lecture du texte 13797 ms · traduction 786 ms · affichage 4380 ms
- détail de la lecture (dernière image) : ML Kit 1658 ms · Paddle 12163 ms · détecteur 7758 ms · total 12166 ms (en parallèle)
- mémoire de l'application (PSS) : 986 Mo
- lecture Paddle :  [y=0 langue=ja boîtes=2 colonnes=0 manga(dispo=-, lues=0) ] [y=1184 langue=ja boîtes=3 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=1 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 20 lignes (14 utilisées, 6 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| …これで出来上がり | ... c'est fait |
| は5は5 | 5 est 5 |
| .う-ん足りなかったかも | Hmmm, ce n'était pas assez |
| どはどは | Comment |
| さん | San |
| うん… カンペキ | Ouais ... Campeki |
| ダメ! そんなことしちゃだめなんだから | Pas bien! Parce que ce n'est pas une telle chose |
| これで満足?! | Est-ce satisfait ?! |

## préparation
- modèle fr : ready (37644 ms)
- modèle ja : ready (39132 ms)
- modèle ko : ready (37685 ms)
- modèle zh : ready (36239 ms)
- gemma prêt : E2B=false E4B=false

## seam_mlkit
- durée 61s · images 4 · traitées 4 · échecs 0 · sans texte 2 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7511 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 36.3s (max 42.3s)
- rendu : 2/2 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×1, baloo2-w700×1 ; classes : sans×1, comic×1
- origine des octets des images : page × 4 · durée moyenne d'obtention 470 ms
- durées moyennes par image (2) : obtention 472 ms · lecture du texte 8285 ms · traduction 344 ms · affichage 4385 ms
- détail de la lecture (dernière image) : ML Kit 1257 ms · Paddle 5085 ms · détecteur 3616 ms · total 5087 ms (en parallèle)
- jonction A : 1 bloc(s), dont 1 lu(s) en entier ; image du dessus recouverte : oui
- jonction B : 1 bloc(s), dont 1 lu(s) en entier ; image du dessus recouverte : oui
- textes coupés lus en entier : 2/2 (avec la jonction)
- mémoire de l'application (PSS) : 892 Mo
- lecture Paddle :  [y=0 langue=en boîtes=4 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 : aucune boîte] [zones : bulles=1 texte_bulle=1 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 14 lignes (8 utilisées, 6 écartées) · bulles affichées 2 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| I WILL NEVER FORGIVE YOU FOR WHAT YOU DID TO HER. | JE NE TE PARDONNERAI JAMAIS DE CE QUE TU L'AS FAIT. |
| YOU HAVE COME SO FAR ALREADY, BUT THE JOURNEY HAS JUST BEGUN. | VOUS ÊTES DÉJÀ VENU DÉJÀ, MAIS LE VOYAGE VIENT DE COMMENCER. |

## seam_off_mlkit
- durée 58s · images 4 · traitées 4 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6055 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 30.6s (max 39.5s)
- rendu : 4/4 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×2, baloo2-w700×2 ; classes : sans×2, comic×2
- origine des octets des images : page × 4 · durée moyenne d'obtention 623 ms
- durées moyennes par image (4) : obtention 623 ms · lecture du texte 9258 ms · traduction 380 ms · affichage 3528 ms
- détail de la lecture (dernière image) : ML Kit 677 ms · Paddle 4864 ms · détecteur 4456 ms · total 4865 ms (en parallèle)
- jonction A : 2 bloc(s), dont 0 lu(s) en entier ; image du dessus recouverte : non
- jonction B : 2 bloc(s), dont 0 lu(s) en entier ; image du dessus recouverte : non
- textes coupés lus en entier : 0/2 (sans la jonction)
- mémoire de l'application (PSS) : 906 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 : aucune boîte] [zones : bulles=1 texte_bulle=1 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 11 lignes (11 utilisées, 0 écartées) · bulles affichées 4 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| I WILL NEVER DD eVE | JE NE VAIS JAMAIS DD VEILLE |
| NGIvL iUU i WHAT YOU DID TO HER. | NGIVL IUU I CE QUE TU AS FAIT À ELLE. |
| YOU HAVE COME SO FAR ALREADY, | VOUS ÊTES DÉJÀ VENU DÉJÀ, |
| BUT THE JOURNEY HAS JUST BEGUN. | MAIS LE VOYAGE VIENT DE COMMENCER. |

## synth_atypical_combined
- durée 68s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6004 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 31.9s (max 47.7s)
- rendu : 3/10 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×3, archivo-w900-d62×3, baloo2-w700×3, chewy×1 ; classes : comic×4, sans×3, condensed×3
- filigrane contre une bulle : 1 bloc(s) traduit(s)
- bulle ouverte : texte dans l ellipse
- origine des octets des images : page × 6 · durée moyenne d'obtention 302 ms
- durées moyennes par image (6) : obtention 302 ms · lecture du texte 5608 ms · traduction 572 ms · affichage 14217 ms
- détail de la lecture (dernière image) : ML Kit 1521 ms · Paddle 3272 ms · détecteur 2199 ms · total 3284 ms (en parallèle)
- mémoire de l'application (PSS) : 752 Mo
- lecture Paddle :  [y=0 langue=en boîtes=8 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=1 dont_étroites=0 bords=0] [zones : bulles=2 texte_bulle=4 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 69 lignes (40 utilisées, 29 écartées) · bulles affichées 10 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| WHATEVER THE CASE IS, I MUST GATHER MORE SOULS. | QUOI QU'IL EN SOIT, JE DOIS RASSEMBLER PLUS D'ÂMES. |
| IF I KEEP DOING THAT, THEN ONE DAY... | SI JE CONTINUE À FAIRE ÇA, ALORS UN JOUR ... |
| IN THE WAKE OF THEIR DECEITFUL TEMPTATIONS. | À LA SUITE DE LEURS TENTATIONS TROMPEUSES. |
| THE WORLD'S BALANCE WAS TEETERING PRECARIOUSLY. | LE SOLDE DU MONDE SE FAIT PREUVE DE PRÉCARITÉ. |
| YES, SIR! I'LL SHUT MY MOUTH BY PUTTING A BOULDER | OUI, MONSIEUR! JE VAIS FERMER LA BOUCHE EN METTANT UN ROCHER |
| PLEASE JUST SHUT UP ALREADY, YOU CRAZY BASTARD... | S'IL VOUS PLAÎT, TAISEZ-VOUS DÉJÀ, BÂTON FOU ... |
| SHUT UP, THAT SOUNDS GROSS. | TAIS-TOI, ÇA SONNE BRUT. |
| WANT ME TO PUT A RESTRICTION ON YOUR MOUTH? | VOUS VOULEZ QUE JE METCE UNE RESTRICTION SUR VOTRE BOUCHE? |
| ALL I DID WAS WATCH I OVER THE STORAGE. HAHA. | TOUT CE QUE J'AI FAIT ÉTAIT REGARDER I SUR LE STOCKAGE. HAHA. |
| ALL I DID WAS WATCH OVER THE STORAGE. HAHA. | TOUT CE QUE J'AI FAIT ÉTAIT SURVEILLE LE STOCKAGE. HAHA. |
| THAT DOESN'T SEEM TO BE THE CASE. | CELA NE SEMBLE PAS ÊTRE LE CAS. |

## synth_en_caps_mlkit
- durée 41s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7503 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 21.4s (max 21.4s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w900-d62×6 ; classes : condensed×6
- origine des octets des images : page × 1 · durée moyenne d'obtention 384 ms
- durées moyennes par image (1) : obtention 384 ms · lecture du texte 12824 ms · traduction 387 ms · affichage 5878 ms
- détail de la lecture (dernière image) : ML Kit 2828 ms · Paddle 12728 ms · détecteur 7146 ms · total 12748 ms (en parallèle)
- mémoire de l'application (PSS) : 656 Mo
- lecture Paddle :  [y=0 langue=en boîtes=24 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=1] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=7 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 22 lignes (21 utilisées, 1 écartées) · bulles affichées 6 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| bubble: PLEASE... TAKE ME AS YOUR DISCIPLE! | 100 % | oui | PLAÎT ... PRENDS-MOI COMME DISCIPLE! |
| bubble: I CAN'T BELIEVE YOU CAME ALL THE WAY HERE. | 100 % | oui | JE NE PEUX PAS CROIRE QUE TU VIENNES TOUT LE CHEMIN ICI. |
| bubble: WHO ARE YOU? WHAT DO YOU WANT FROM ME? | 100 % | oui | QUI ES-TU? QU'ATTENDS-TU DE MOI? |
| bubble: THE MASTER WILL NOT SEE ANYONE TODAY. | 100 % | oui | LE MAÎTRE NE VERRA PERSONNE AUJOURD'HUI. |
| bubble: DO I HAVE NO CHOICE BUT TO KILL HIM? | 100 % | oui | EST-CE QUE JE N'AI PAS D'AUTRE CHOIX QUE DE LE TUER? |
| free: NO CHOICE BUT TO KILL HIM? | 100 % | oui | PAS D'AUTRE CHOIX QUE DE LE TUER? |
| sfx: THUD! | 100 % | laissée telle quelle |  |

**Lecture OCR correcte : 7/7 · éléments traités comme attendu (traduits, onomatopées laissées) : 7/7**

## synth_en_fancy_combined
- durée 48s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6007 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 30.5s (max 30.5s)
- rendu : 2/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×3, fredoka-w600-d100×2 ; classes : sans×3, comic×2
- origine des octets des images : page × 1 · durée moyenne d'obtention 476 ms
- durées moyennes par image (1) : obtention 476 ms · lecture du texte 12055 ms · traduction 354 ms · affichage 15950 ms
- détail de la lecture (dernière image) : ML Kit 2666 ms · Paddle 11993 ms · détecteur 7688 ms · total 12002 ms (en parallèle)
- mémoire de l'application (PSS) : 682 Mo
- lecture Paddle :  [y=0 langue=en boîtes=16 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=3 texte_bulle=5 texte_libre=3]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 15 lignes (14 utilisées, 1 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| free: NO CHOICE BUT | 100 % | oui | PAS D'AUTRE CHOIX QUE DE LE TUER? |
| free: TO KILL HIM? | 100 % | oui | PAS D'AUTRE CHOIX QUE DE LE TUER? |
| sfx: CRACK! | 80 % | laissée telle quelle |  |
| narration: THREE DAYS LATER, AT THE MOUNTAIN GATE. | 100 % | oui | TROIS JOURS PLUS TARD, À LA PORTE DE MONTAGNE. |
| bubble: I HEARD MANY PEOPLE WITH SEVERED MERIDIANS WERE GENIUSES. | 100 % | oui | J'AI ENTENDU DE NOMBREUSES PERSONNES SOUFFRANT DE MÉRIDIENS COUPÉS ÉTAIENT DES GÉNIES. |
| whisper: ...he is still alive. | 100 % | oui | ... il est toujours en vie. |
| free: HEAVENLY DEMON | 100 % | oui | DÉMON CÉLESTE |

**Lecture OCR correcte : 7/7 · éléments traités comme attendu (traduits, onomatopées laissées) : 7/7**

## synth_en_fancy_mlkitonly
- durée 37s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7507 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 17.2s (max 17.2s)
- rendu : 0/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×3, fredoka-w600-d100×2 ; classes : sans×3, comic×2
- origine des octets des images : page × 1 · durée moyenne d'obtention 385 ms
- durées moyennes par image (1) : obtention 385 ms · lecture du texte 1263 ms · traduction 354 ms · affichage 13740 ms
- mémoire de l'application (PSS) : 243 Mo
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 12 lignes (11 utilisées, 1 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| free: NO CHOICE BUT | 91 % | oui | PAS D'AUTRE CHOIX QUE DE LE TUER? |
| free: TO KILL HIM? | 100 % | oui | PAS D'AUTRE CHOIX QUE DE LE TUER? |
| sfx: CRACK! | 80 % | laissée telle quelle |  |
| narration: THREE DAYS LATER, AT THE MOUNTAIN GATE. | 100 % | oui | TROIS JOURS PLUS TARD, À LA PORTE DE MONTAGNE. |
| bubble: I HEARD MANY PEOPLE WITH SEVERED MERIDIANS WERE GENIUSES. | 100 % | oui | ENTENDU BEAUCOUP DE GENS SOUFFRANT DE MÉRIDIENS COUPÉS ÉTAIENT DES GÉNIES. |
| whisper: ...he is still alive. | 100 % | oui | Oodhe est toujours en vie. |
| free: HEAVENLY DEMON | 100 % | oui | DÉMON CÉLESTE |

**Lecture OCR correcte : 7/7 · éléments traités comme attendu (traduits, onomatopées laissées) : 7/7**

## synth_en_mixed_mlkit
- durée 42s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6002 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.3s (max 23.3s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : baloo2-w700×6 ; classes : comic×6
- origine des octets des images : page × 1 · durée moyenne d'obtention 350 ms
- durées moyennes par image (1) : obtention 350 ms · lecture du texte 12584 ms · traduction 412 ms · affichage 8479 ms
- détail de la lecture (dernière image) : ML Kit 2413 ms · Paddle 12524 ms · détecteur 6974 ms · total 12525 ms (en parallèle)
- mémoire de l'application (PSS) : 624 Mo
- lecture Paddle :  [y=0 langue=en boîtes=20 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=6 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 18 lignes (17 utilisées, 1 écartées) · bulles affichées 6 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| bubble: Please... take me as your disciple! | 100 % | oui | Plaît ... Prends-moi comme disciple! |
| bubble: I can't believe you came all the way here. | 100 % | oui | Je ne peux pas croire que tu viennes tout le chemin ici. |
| bubble: Who are you? What do you want from me? | 100 % | oui | Qui es-tu? Qu'attends-tu de moi? |
| bubble: The master will not see anyone today. | 100 % | oui | Le maître ne verra personne aujourd'hui. |
| bubble: Do I have no choice but to kill him? | 100 % | oui | Est-ce que je n'ai pas d'autre choix que de le tuer? |
| free: You will regret this. | 100 % | oui | Vous le regretterez. |
| sfx: Boom! | 100 % | laissée telle quelle |  |

**Lecture OCR correcte : 7/7 · éléments traités comme attendu (traduits, onomatopées laissées) : 7/7**

## synth_en_styles_mlkit
- durée 47s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7501 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 28.4s (max 28.4s)
- rendu : 0/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×5 ; classes : sans×5
- origine des octets des images : page × 1 · durée moyenne d'obtention 355 ms
- durées moyennes par image (1) : obtention 355 ms · lecture du texte 13590 ms · traduction 410 ms · affichage 12265 ms
- détail de la lecture (dernière image) : ML Kit 1960 ms · Paddle 13530 ms · détecteur 6666 ms · total 13531 ms (en parallèle)
- mémoire de l'application (PSS) : 644 Mo
- lecture Paddle :  [y=0 langue=en boîtes=13 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=1] [y=1184 langue=en boîtes=7 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=1] [zones : bulles=7 texte_bulle=6 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 18 lignes (18 utilisées, 0 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| glow-inverse: WE SHALL POUR THE HEAVENLY PEACH WINE, AND GREET OUR NEW IMMORTAL. | 100 % | oui | NOUS VERRONS LE VIN DE PÊCHE CÉLESTE ET NOUS SALUONS NOTRE NOUVEL IMMORTEL. |
| glow-inverse: THE FIVE MASTER SWORDS FORGED BY HEAVEN AND MAN. | 100 % | oui | LES CINQ ÉPÉES DE MAÎTRE FORGÉES PAR LE CIEL ET L'HOMME. |
| gradient: EVERY MAN HAS DREAMED OF BEING A MARTIAL MASTER. | 100 % | oui | CHAQUE HOMME A RÊVÉ D'ÊTRE UN MAÎTRE MARTIAL. |
| glow: ALL OUGHT TO PRAISE THEIR GLORY. | 100 % | oui | TOUS DOIVENT LOUER LEUR GLOIRE. |
| plain: LET ME BREW SOME MEDICINE. | 100 % | oui | LAISSEZ-MOI PRÉPARER DES MÉDICAMENTS. |

**Lecture OCR correcte : 5/5 · éléments traités comme attendu (traduits, onomatopées laissées) : 5/5**

| lettrage d'origine | peinture de la traduction | attendu |
|---|---|---|
| glow-inverse: WE SHALL POUR THE HEAVENLY PEACH WINE, A | lueur, lettres révélées par leur lueur | lueur, révélées |
| glow-inverse: THE FIVE MASTER SWORDS FORGED BY HEAVEN  | lueur, lettres révélées par leur lueur | lueur, révélées |
| gradient: EVERY MAN HAS DREAMED OF BEING A MARTIAL | corps des traits, dégradé | dégradé |
| glow: ALL OUGHT TO PRAISE THEIR GLORY. | lueur | lueur |
| plain: LET ME BREW SOME MEDICINE. | (rien de particulier) | rien |

**Lettrages de couleur repris : 5/5**

## synth_en_variety_combined
- durée 43s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7505 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 25.0s (max 25.0s)
- rendu : 3/4 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×2, archivo-w900-d62×2 ; classes : sans×2, condensed×2
- origine des octets des images : page × 1 · durée moyenne d'obtention 266 ms
- durées moyennes par image (1) : obtention 266 ms · lecture du texte 13543 ms · traduction 457 ms · affichage 8694 ms
- détail de la lecture (dernière image) : ML Kit 2513 ms · Paddle 13459 ms · détecteur 7563 ms · total 13489 ms (en parallèle)
- mémoire de l'application (PSS) : 675 Mo
- lecture Paddle :  [y=0 langue=en boîtes=14 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=5 texte_bulle=4 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 14 lignes (14 utilisées, 0 écartées) · bulles affichées 4 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| bubble: I HEARD THAT MANY PEOPLE WITH SEVERED MERIDIANS WERE GENIUSES. | 100 % | oui | J'AI ENTENDU DIRE QUE BEAUCOUP DE GENS SOUFFRANT DE MÉRIDIENS COUPÉS ÉTAIENT DES GÉNIES. |
| dark: THERE ARE COUNTLESS PEOPLE WHO DESTROYED THEIR OWN SECTS. | 100 % | oui | IL Y A D'INNOMBRABLES PERSONNES QUI ONT DÉTRUIT LEURS PROPRES SECTES. |
| gradient: ALL I DID WAS WATCH OVER THE STORAGE. | 100 % | oui | TOUT CE QUE J'AI FAIT ÉTAIT SURVEILLE LE STOCKAGE. |
| free-white: HE THINKS I AM JUST A MARTIAL ARTIST HIDING MY ABILITIES... IS THAT SO? | 100 % | oui | IL PENSE QUE JE SUIS JUSTE UN ARTISTE MARTIAL CACHANT MES CAPACITÉS ... EST-CE QUE ÇA? |

**Lecture OCR correcte : 4/4 · éléments traités comme attendu (traduits, onomatopées laissées) : 4/4**

## synth_ja_vert_mlkit
- durée 43s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · JA→FR
- note : modèle ja : ready (7502 ms)
- note : modèle fr : ready (1500 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 22.0s (max 22.0s)
- rendu : 4/4 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 1 · durée moyenne d'obtention 612 ms
- durées moyennes par image (1) : obtention 612 ms · lecture du texte 17278 ms · traduction 590 ms · affichage 2551 ms
- détail de la lecture (dernière image) : ML Kit 2724 ms · Paddle 17274 ms · détecteur 7284 ms · total 17275 ms (en parallèle)
- mémoire de l'application (PSS) : 766 Mo
- lecture Paddle :  [y=0 langue=ja boîtes=13 colonnes=9 manga(dispo=true, lues=9) ] [y=1184 langue=ja boîtes=1 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=4 texte_bulle=4 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 10 lignes (10 utilisées, 0 écartées) · bulles affichées 4 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| vertical: お願いします…弟子にしてください！ | 73 % | oui | S'il vous plaît ... s'il vous plaît soyez un disciple! |
| vertical: ここまで来るとは信じられない。 | 57 % | oui | Je ne peux pas croire que ça viendra ici |
| vertical: お前は誰だ？何が望みだ？ | 50 % | oui | Qui es-tu? Quel est l'espoir? |
| vertical: 師匠は今日は誰とも会わない。 | 46 % | oui | Le maître rencontre également n'importe qui aujourd'hui |

**Lecture OCR correcte : 0/4 · éléments traités comme attendu (traduits, onomatopées laissées) : 4/4**

## synth_ko_mlkit
- durée 39s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · KO→FR
- note : modèle ko : ready (6008 ms)
- note : modèle fr : ready (1501 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 19.5s (max 19.5s)
- rendu : 5/7 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 1 · durée moyenne d'obtention 405 ms
- durées moyennes par image (1) : obtention 405 ms · lecture du texte 9307 ms · traduction 676 ms · affichage 7685 ms
- détail de la lecture (dernière image) : ML Kit 1926 ms · Paddle 9303 ms · détecteur 6782 ms · total 9304 ms (en parallèle)
- mémoire de l'application (PSS) : 619 Mo
- lecture Paddle :  [y=0 langue=ko boîtes=14 colonnes=0 manga(dispo=-, lues=0) ] [y=1184 langue=ko boîtes=1 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=5 texte_bulle=6 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 14 lignes (14 utilisées, 0 écartées) · bulles affichées 7 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| bubble: 제발... 저를 제자로 받아주세요! | 100 % | oui | S'il vous plaît, acceptez-moi comme disciple! |
| bubble: 여기까지 오시다니 믿을 수 없군요. | 100 % | oui | Je ne peux pas y croire. |
| bubble: 당신은 누구십니까? 저에게 무엇을 원하시나요? | 100 % | oui | Qui es-tu? Que veux-tu que je suis? |
| bubble: 스승님은 오늘 아무도 만나지 않으실 겁니다. | 100 % | oui | Maître ne rencontrera personne aujourd'hui. |
| bubble: 그를 죽일 수밖에 없는 건가? | 100 % | oui | Avez-vous de le tuer? |
| free: 후회하게 될 거다. | 100 % | oui | Je vais le regretter. |
| free: 털썩 | 100 % | oui | Flumping |

**Lecture OCR correcte : 7/7 · éléments traités comme attendu (traduits, onomatopées laissées) : 7/7**

## synth_layouts_aierase_combined
- durée 87s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7503 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 36.8s (max 50.4s)
- rendu : 32/38 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×20, archivo-w900-d62×18 ; classes : sans×20, condensed×18
- regroupement : 39 blocs lus pour 42 blocs réels · fusions à tort 0 · scissions 0
- origine des octets des images : page × 6 · durée moyenne d'obtention 424 ms
- durées moyennes par image (6) : obtention 424 ms · lecture du texte 8665 ms · traduction 846 ms · affichage 10551 ms
- détail de la lecture (dernière image) : ML Kit 2620 ms · Paddle 6344 ms · détecteur 4150 ms · total 6345 ms (en parallèle)
- mémoire de l'application (PSS) : 1106 Mo
- lecture Paddle :  [y=0 langue=en boîtes=15 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=10 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=7 texte_bulle=7 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 140 lignes (107 utilisées, 33 écartées) · bulles affichées 38 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| YOU CALL THAT A. TECHNIQUE | VOUS APPELEZ CELA A. TECHNIQUE |
| YOU CALL THAT A TECHNIQUE | VOUS APPELEZ CELA UNE TECHNIQUE |
| THIS IS THE END OF THE ROAD | C'EST LA FIN DE LA ROUTE |
| THEY WILL PAY-FOR WHAT THEY DID | ILS PAIERONT CE QU'ILS ONT FAIT |
| THE GATE WILL OPEN AT SUNSET | LA PORTE S'OUVRIRA AU COUCHER DU SOLEIL |
| THE MASTER WILL NOT SEE ANYONE TODAY | LE MAÎTRE NE VERRA PERSONNE AUJOURD'HUI |
| I NEVER THOUGHT I WOULD SEE YOU AGAIN | JE N'AI JAMAIS PENSÉ TE REVOIR |
| LET ME HANDLE THE REST | LAISSEZ-MOI GÉRER LE RESTE |
| SOMEONE IS WATCHING US FROM THE ROOF | QUELQU'UN NOUS REGARDE DU TOIT |
| THEY WILL PAY FOR WHAT THEY DID | ILS PAIERONT POUR CE QU'ILS ONT FAIT |
| THEY WILL PAY FOR WHAT THEY DID | ILS PAIERONT POUR CE QU'ILS ONT FAIT |
| DON'T NDERESTIMATE THE OLD MAN | DON'T NDERESTIMATE THE OLD MAN |
| SOMEONE IS WATCHING US FROM THE ROOF | QUELQU'UN NOUS REGARDE DU TOIT |
| WE MUST LEAVE BEFORE DAWN | NOUS DEVONS PARTIR AVANT L'AUBE |

## synth_layouts_combined
- durée 77s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7504 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 34.5s (max 49.6s)
- rendu : 32/38 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×20, archivo-w900-d62×18 ; classes : sans×20, condensed×18
- regroupement : 39 blocs lus pour 42 blocs réels · fusions à tort 0 · scissions 0
- origine des octets des images : page × 6 · durée moyenne d'obtention 294 ms
- durées moyennes par image (6) : obtention 294 ms · lecture du texte 8144 ms · traduction 832 ms · affichage 10543 ms
- détail de la lecture (dernière image) : ML Kit 2474 ms · Paddle 6272 ms · détecteur 3894 ms · total 6273 ms (en parallèle)
- mémoire de l'application (PSS) : 868 Mo
- lecture Paddle :  [y=0 langue=en boîtes=15 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=10 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=7 texte_bulle=7 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 140 lignes (107 utilisées, 33 écartées) · bulles affichées 38 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| YOU CALL THAT A. TECHNIQUE | VOUS APPELEZ CELA A. TECHNIQUE |
| YOU CALL THAT A TECHNIQUE | VOUS APPELEZ CELA UNE TECHNIQUE |
| THIS IS THE END OF THE ROAD | C'EST LA FIN DE LA ROUTE |
| THEY WILL PAY-FOR WHAT THEY DID | ILS PAIERONT CE QU'ILS ONT FAIT |
| THE GATE WILL OPEN AT SUNSET | LA PORTE S'OUVRIRA AU COUCHER DU SOLEIL |
| THE MASTER WILL NOT SEE ANYONE TODAY | LE MAÎTRE NE VERRA PERSONNE AUJOURD'HUI |
| I NEVER THOUGHT I WOULD SEE YOU AGAIN | JE N'AI JAMAIS PENSÉ TE REVOIR |
| LET ME HANDLE THE REST | LAISSEZ-MOI GÉRER LE RESTE |
| SOMEONE IS WATCHING US FROM THE ROOF | QUELQU'UN NOUS REGARDE DU TOIT |
| THEY WILL PAY FOR WHAT THEY DID | ILS PAIERONT POUR CE QU'ILS ONT FAIT |
| THEY WILL PAY FOR WHAT THEY DID | ILS PAIERONT POUR CE QU'ILS ONT FAIT |
| DON'T NDERESTIMATE THE OLD MAN | DON'T NDERESTIMATE THE OLD MAN |
| SOMEONE IS WATCHING US FROM THE ROOF | QUELQU'UN NOUS REGARDE DU TOIT |
| WE MUST LEAVE BEFORE DAWN | NOUS DEVONS PARTIR AVANT L'AUBE |

## synth_zh_mlkit
- durée 37s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · ZH_HANS→FR
- note : modèle zh : ready (6002 ms)
- note : modèle fr : ready (1500 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 17.6s (max 17.6s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 1 · durée moyenne d'obtention 687 ms
- durées moyennes par image (1) : obtention 687 ms · lecture du texte 8713 ms · traduction 759 ms · affichage 6433 ms
- détail de la lecture (dernière image) : ML Kit 1765 ms · Paddle 8692 ms · détecteur 6468 ms · total 8711 ms (en parallèle)
- mémoire de l'application (PSS) : 628 Mo
- lecture Paddle :  [y=0 langue=zh boîtes=12 colonnes=0 manga(dispo=-, lues=0) ] [y=1184 langue=zh boîtes=1 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=5 texte_bulle=6 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~CoN-K7aRjkmWaMidCSRtAA==/app.manhwa.translator-K7v3ylYnHREpd_U_D4PbUQ==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 12 lignes (12 utilisées, 0 écartées) · bulles affichées 6 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| bubble: 求求你……收我为徒吧！ | 100 % | oui | Je vous prie de vous ... je vais me recevoir! |
| bubble: 没想到你竟然大老远跑到这里来。 | 100 % | oui | Je ne m'attendais pas à ce que vous veniez ici. |
| bubble: 你是谁？你想从我这里得到什么？ | 100 % | oui | Qui es-tu? Que veux-tu de me tirer de moi? |
| bubble: 师父今天不见任何人。 | 100 % | oui | Le maître ne verra personne aujourd'hui. |
| bubble: 难道我别无选择，只能杀了他吗？ | 100 % | oui | Je ne choisis pas, puis-je seulement le tuer? |
| free: 你会后悔的。 | 100 % | oui | Vous le regretterez. |
| free: 咚！ | 100 % | oui | 咚! |

**Lecture OCR correcte : 7/7 · éléments traités comme attendu (traduits, onomatopées laissées) : 7/7**


## Bloqueur de publicités (émulateur)

| vérification | résultat |
|---|---|
| moteur : les règles de test sont chargées | oui |
| réseau : le script publicitaire n'est pas exécuté | oui |
| réseau : le cadre publicitaire est vide | oui |
| réseau : la bannière d'une régie tierce est remplacée par un pixel | oui |
| réseau : l'image d'une règle de domaine (cdn.test/ads/) est bloquée | oui |
| images : les images du chapitre servies par un CDN tiers s'affichent | oui |
| images : une règle générique ne bloque pas une image tierce | oui |
| images : l'image du site lui-même s'affiche | oui |
| pop-up : window.open par script est neutralisé | oui |
| redirection : le changement de site automatique est refusé | oui |
| superposition : un lien invisible plein écran est retiré au premier appui | oui |
| pop-up : window.open après un vrai geste est neutralisé | oui |
| liste : un lien vers une régie connue est refusé même touché | oui |
| lien : un vrai lien visible vers un autre site est suivi | oui |
| lien : un lien du site en nouvel onglet s'ouvre dans la page | oui |
| site exclu : bloqueur éteint, le script publicitaire s'exécute | oui |
| site exclu : on peut le réactiver | oui |

**Bloqueur : 17/17 vérifications réussies**

Requêtes tierces servies par le faux site (donc non bloquées) : http://cdn.test/images/p1.png, http://cdn.test/images/p2.png, http://cdn.test/bannieres-generiques/ok.png, http://friend.test/page.html, http://friend.test/favicon.ico, http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p2.png, http://cdn.test/images/p1.png, http://cdn.test/images/p1.png, http://cdn.test/images/p2.png, http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p1.png, http://adnet.test/banner.gif, http://cdn.test/ads/ad.png, http://cdn.test/bannieres-generiques/ok.png, http://adnet.test/ad.js, http://cdn.test/images/p2.png, http://adnet.test/frame.html, http://popunder.test/landing, http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p2.png, http://cdn.test/images/p1.png

<details><summary>journal du bloqueur</summary>

```
Journal du bloqueur — 28 action(s)
  cadre : 4
  image : 8
  pop-up : 4
  redirection (liste) : 5
  requête : 1
  script : 4
  superposition : 2

13:00:30  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:30  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
13:00:30  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:30  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:25  pop-up  http://popunder.test/p1  (page : 10.0.2.2)
13:00:24  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:24  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
13:00:24  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:24  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:21  redirection (liste)  http://popunder.test/clicked  ←  ||popunder.test^  (page : 10.0.2.2)
13:00:21  superposition  http://popunder.test/overlay  (page : 10.0.2.2)
13:00:21  redirection (liste)  http://popunder.test/landing  ←  ||popunder.test^  (page : 10.0.2.2)
13:00:20  pop-up  http://popunder.test/p1  (page : 10.0.2.2)
13:00:19  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:18  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
13:00:18  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:18  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:14  redirection (liste)  http://popunder.test/clicked  ←  ||popunder.test^  (page : 10.0.2.2)
13:00:13  pop-up  http://popunder.test/btn  (page : 10.0.2.2)
13:00:12  redirection (liste)  http://popunder.test/clicked  ←  ||popunder.test^  (page : 10.0.2.2)
13:00:12  superposition  http://popunder.test/overlay  (page : 10.0.2.2)
13:00:10  requête  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:09  redirection (liste)  http://popunder.test/landing  ←  ||popunder.test^  (page : 10.0.2.2)
13:00:08  pop-up  http://popunder.test/p1  (page : 10.0.2.2)
13:00:07  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:07  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
13:00:07  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
13:00:07  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)

```
</details>
- état de la page : "{\"adLoaded\":false,\"frameLoaded\":false,\"bannerReal\":false,\"adImgReal\":false,\"genericReal\":true,\"cdn1Real\":true,\"cdn2Real\":true,\"sameReal\":true,\"popupFake\":true}"

## Interface (émulateur)

| vérification | résultat |
|---|---|
| effacement par IA : le module posé dans l'application reconstruit les textes posés sur un dessin (ONNX Runtime Android, journal) | oui |

**Interface : 1/1 vérifications réussies**

# Problèmes détectés
- synth_ja_vert_mlkit: OCR 0/4