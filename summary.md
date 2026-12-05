# Rapport de test automatique

## adblock_mlkit
- durée 43s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7502 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.9s (max 23.9s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w900-d62×6 ; classes : condensed×6
- origine des octets des images : page × 1 · durée moyenne d'obtention 508 ms
- durées moyennes par image (1) : obtention 508 ms · lecture du texte 13354 ms · traduction 420 ms · affichage 8225 ms
- détail de la lecture (dernière image) : ML Kit 2538 ms · Paddle 13286 ms · détecteur 7334 ms · total 13287 ms (en parallèle)
- blocage des publicités : 5 requêtes ou redirections bloquées · adresse finale http://10.0.2.2:8000/adtest.html
- mémoire de l'application (PSS) : 673 Mo
- lecture Paddle :  [y=0 langue=en boîtes=23 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=6 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 117s · images 9 · traitées 9 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6004 ms)
- note : gemma prêt : E2B=false E4B=false
- note : fin de chapitre : {"latched":true,"latchedAfterMs":3011,"totalBefore":2,"totalAfterStack":3,"doneAfterStack":3,"latchedAfterStack":true,"totalAfterLate":3,"stillLatched":true,"lateImages":2,"offer":true,"running":false,"totalAfterButton":9,"doneAfterButton":9,"buttonMs":44030}
- temps moyen par image : 24.5s (max 37.2s)
- rendu : 45/54 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w900-d62×25, baloo2-w700×20, archivo-w700-d100×5, notosans-w700-d100×4 ; classes : condensed×25, comic×20, sans×9
- origine des octets des images : page × 9 · durée moyenne d'obtention 189 ms
- durées moyennes par image (9) : obtention 189 ms · lecture du texte 6746 ms · traduction 779 ms · affichage 9030 ms
- détail de la lecture (dernière image) : ML Kit 1983 ms · Paddle 5959 ms · détecteur 3484 ms · total 5959 ms (en parallèle)
- fin de chapitre : 2 image(s) repérée(s) (2 pages attendues, les vignettes et l'image de commentaire en dessous ne comptent pas)
- arrêt de fin de chapitre : {'latched': True, 'latchedAfterMs': 3011, 'totalBefore': 2, 'totalAfterStack': 3, 'doneAfterStack': 3, 'latchedAfterStack': True, 'totalAfterLate': 3, 'stillLatched': True, 'lateImages': 2, 'offer': True, 'running': False, 'totalAfterButton': 9, 'doneAfterButton': 9, 'buttonMs': 44030}
- mémoire de l'application (PSS) : 886 Mo
- lecture Paddle :  [y=0 langue=en boîtes=23 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=6 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 194 lignes (173 utilisées, 21 écartées) · bulles affichées 54 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| Please... take me as your disciple! | Plaît ... Prends-moi comme disciple! |
| I can't believe you came all the way here. | Je ne peux pas croire que tu viennes tout le chemin ici. |
| Who are you? What do you want from me? | Qui es-tu? Qu'attends-tu de moi? |
| The master will not see anyone today. | Le maître ne verra personne aujourd'hui. |
| Do I have no choice but to kill him? | Est-ce que je n'ai pas d'autre choix que de le tuer? |
| You will I regret this. | Vous allez le regretter. |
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
- note : modèle fr : ready (7505 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 29.5s (max 34.1s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 604 ms
- durées moyennes par image (3) : obtention 604 ms · lecture du texte 8116 ms · traduction 419 ms · affichage 7178 ms
- détail de la lecture (dernière image) : ML Kit 1217 ms · Paddle 3615 ms · détecteur 2654 ms · total 3616 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 1180 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_batch_anim_mlkit
- durée 49s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (9002 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 24.8s (max 27.1s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 1026 ms
- durées moyennes par image (3) : obtention 1026 ms · lecture du texte 7718 ms · traduction 574 ms · affichage 3131 ms
- détail de la lecture (dernière image) : ML Kit 1092 ms · Paddle 3456 ms · détecteur 2650 ms · total 3456 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 950 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_batch_mlkit
- durée 47s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7523 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 26.0s (max 27.3s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 694 ms
- durées moyennes par image (3) : obtention 694 ms · lecture du texte 7207 ms · traduction 495 ms · affichage 5128 ms
- détail de la lecture (dernière image) : ML Kit 1701 ms · Paddle 3805 ms · détecteur 3064 ms · total 3807 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 949 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_lazy_mlkit
- durée 50s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6002 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 27.2s (max 30.3s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 770 ms
- durées moyennes par image (3) : obtention 770 ms · lecture du texte 9198 ms · traduction 399 ms · affichage 3132 ms
- détail de la lecture (dernière image) : ML Kit 902 ms · Paddle 3253 ms · détecteur 2517 ms · total 3253 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 994 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_long_mlkit
- durée 208s · images 31 · traitées 31 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6003 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 22.3s (max 40.2s)
- rendu : 67/107 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : comicneue-bold×75, boogaloo×20, caveatbrush×10, chewy×2 ; classes : comic×97, brush×10
- origine des octets des images : page × 31 · durée moyenne d'obtention 251 ms
- durées moyennes par image (31) : obtention 251 ms · lecture du texte 5725 ms · traduction 693 ms · affichage 4568 ms
- détail de la lecture (dernière image) : ML Kit 3859 ms · Paddle 6206 ms · détecteur 4795 ms · total 6207 ms (en parallèle)
- long chapitre : durée moyenne des 12 premières 23.9s, des 12 dernières 21.0s
- débit : 8.9 images par minute
- traductions regroupées avec d'autres pages : 0/31 images
- mémoire de l'application (PSS) : 1016 Mo
- lecture Paddle :  [y=0 langue=en boîtes=14 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=4 dont_étroites=3 bords=0] [y=1184 langue=en boîtes=6 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=1 dont_étroites=1 bords=0] [zones : bulles=4 texte_bulle=4 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 45s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7502 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 24.2s (max 25.7s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 915 ms
- durées moyennes par image (3) : obtention 915 ms · lecture du texte 7242 ms · traduction 514 ms · affichage 3899 ms
- détail de la lecture (dernière image) : ML Kit 1306 ms · Paddle 4069 ms · détecteur 3541 ms · total 4073 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 996 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_once_mlkit
- durée 43s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7510 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.3s (max 24.8s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 611 ms
- durées moyennes par image (3) : obtention 611 ms · lecture du texte 6598 ms · traduction 598 ms · affichage 4571 ms
- détail de la lecture (dernière image) : ML Kit 1250 ms · Paddle 4476 ms · détecteur 2926 ms · total 4477 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 946 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_ref_mlkit
- durée 47s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7504 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 25.9s (max 28.3s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : page × 3 · durée moyenne d'obtention 872 ms
- durées moyennes par image (3) : obtention 872 ms · lecture du texte 8324 ms · traduction 386 ms · affichage 3171 ms
- détail de la lecture (dernière image) : ML Kit 1126 ms · Paddle 3543 ms · détecteur 2835 ms · total 3549 ms (en parallèle)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 951 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_strict_mlkit
- durée 49s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7504 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 26.2s (max 28.9s)
- rendu : 4/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : chewy×2, caveatbrush×2, comicneue-bold×1 ; classes : comic×3, brush×2
- origine des octets des images : réseau × 3 · durée moyenne d'obtention 441 ms
- durées moyennes par image (3) : obtention 441 ms · lecture du texte 8298 ms · traduction 553 ms · affichage 3213 ms
- détail de la lecture (dernière image) : ML Kit 1132 ms · Paddle 3385 ms · détecteur 2879 ms · total 3385 ms (en parallèle)
- lecture dans la WebView impossible, motif : lecture par la WebView coupée (test)
- traductions regroupées avec d'autres pages : 0/3 images
- mémoire de l'application (PSS) : 1000 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=3 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=2 bords=0] [zones : bulles=2 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 25 lignes (11 utilisées, 14 écartées) · bulles affichées 5 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| .and the last touch. | ... et la dernière touche. |
| ...mmm probably not strong enough. | ... mmm probablement pas assez fort. |
| ha... perfect. | ha ... parfait. |
| NO! Don't even think about it. | Non! Ne pense même pas à ça. |
| Happy?! | Heureux ?! |

## pc_en_toggle_mlkit
- durée 117s · images 12 · traitées 12 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7508 ms)
- note : gemma prêt : E2B=false E4B=false
- note : bascule Original puis Traduit à 7 s (total/traitées/échecs avant : 12/0/0)
- temps moyen par image : 20.4s (max 34.3s)
- rendu : 26/42 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : comicneue-bold×30, boogaloo×6, caveatbrush×4, chewy×2 ; classes : comic×38, brush×4
- origine des octets des images : page × 16 · durée moyenne d'obtention 392 ms
- durées moyennes par image (16) : obtention 392 ms · lecture du texte 5634 ms · traduction 655 ms · affichage 4018 ms
- détail de la lecture (dernière image) : ML Kit 3420 ms · Paddle 7345 ms · détecteur 4800 ms · total 7345 ms (en parallèle)
- bascule Original/Traduit : 16 images traitées sur 12 repérées ; ['bascule Original puis Traduit à 7 s (total/traitées/échecs avant : 12/0/0)']
- traductions regroupées avec d'autres pages : 0/16 images
- mémoire de l'application (PSS) : 1002 Mo
- lecture Paddle :  [y=0 langue=en boîtes=8 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=4 dont_étroites=4 bords=2] [y=1184 langue=en boîtes=12 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=4 dont_étroites=2 bords=0] [zones : bulles=7 texte_bulle=7 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 69s · images 3 · traitées 3 · échecs 0 · sans texte 0 · moteur MLKIT · JA→FR
- note : modèle ja : ready (7510 ms)
- note : modèle fr : ready (1502 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 36.4s (max 47.8s)
- rendu : 3/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 3 · durée moyenne d'obtention 1201 ms
- durées moyennes par image (3) : obtention 1201 ms · lecture du texte 15047 ms · traduction 808 ms · affichage 4095 ms
- détail de la lecture (dernière image) : ML Kit 1854 ms · Paddle 15155 ms · détecteur 7905 ms · total 15155 ms (en parallèle)
- mémoire de l'application (PSS) : 981 Mo
- lecture Paddle :  [y=0 langue=ja boîtes=2 colonnes=0 manga(dispo=-, lues=0) ] [y=1184 langue=ja boîtes=3 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=1 texte_bulle=2 texte_libre=4]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- modèle fr : ready (43816 ms)
- modèle ja : ready (46689 ms)
- modèle ko : ready (33242 ms)
- modèle zh : ready (28557 ms)
- gemma prêt : E2B=false E4B=false

## seam_mlkit
- durée 59s · images 4 · traitées 4 · échecs 0 · sans texte 2 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7510 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 34.7s (max 39.3s)
- rendu : 2/2 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×1, baloo2-w700×1 ; classes : sans×1, comic×1
- origine des octets des images : page × 4 · durée moyenne d'obtention 489 ms
- durées moyennes par image (2) : obtention 510 ms · lecture du texte 7590 ms · traduction 334 ms · affichage 3626 ms
- détail de la lecture (dernière image) : ML Kit 1322 ms · Paddle 3416 ms · détecteur 2699 ms · total 3417 ms (en parallèle)
- jonction A : 1 bloc(s), dont 1 lu(s) en entier ; image du dessus recouverte : oui
- jonction B : 1 bloc(s), dont 1 lu(s) en entier ; image du dessus recouverte : oui
- textes coupés lus en entier : 2/2 (avec la jonction)
- mémoire de l'application (PSS) : 900 Mo
- lecture Paddle :  [y=0 langue=en boîtes=4 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 : aucune boîte] [zones : bulles=1 texte_bulle=1 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 14 lignes (8 utilisées, 6 écartées) · bulles affichées 2 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| I WILL NEVER FORGIVE YOU FOR WHAT YOU DID TO HER. | JE NE TE PARDONNERAI JAMAIS DE CE QUE TU L'AS FAIT. |
| YOU HAVE COME SO FAR ALREADY, BUT THE JOURNEY HAS JUST BEGUN. | VOUS ÊTES DÉJÀ VENU DÉJÀ, MAIS LE VOYAGE VIENT DE COMMENCER. |

## seam_off_mlkit
- durée 57s · images 4 · traitées 4 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7505 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 30.3s (max 38.9s)
- rendu : 4/4 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×2, baloo2-w700×2 ; classes : sans×2, comic×2
- origine des octets des images : page × 4 · durée moyenne d'obtention 339 ms
- durées moyennes par image (4) : obtention 339 ms · lecture du texte 9151 ms · traduction 435 ms · affichage 2746 ms
- détail de la lecture (dernière image) : ML Kit 571 ms · Paddle 3688 ms · détecteur 3181 ms · total 3689 ms (en parallèle)
- jonction A : 2 bloc(s), dont 0 lu(s) en entier ; image du dessus recouverte : non
- jonction B : 2 bloc(s), dont 0 lu(s) en entier ; image du dessus recouverte : non
- textes coupés lus en entier : 0/2 (sans la jonction)
- mémoire de l'application (PSS) : 943 Mo
- lecture Paddle :  [y=0 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 : aucune boîte] [zones : bulles=1 texte_bulle=1 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 11 lignes (11 utilisées, 0 écartées) · bulles affichées 4 · hors image 0 · chevauchements 0 · texte < 10px 0

| original | traduction |
|---|---|
| I WILL NEVER DD eVE | JE NE VAIS JAMAIS DD VEILLE |
| NGIvL iUU i WHAT YOU DID TO HER. | NGIVL IUU I CE QUE TU AS FAIT À ELLE. |
| YOU HAVE COME SO FAR ALREADY, | VOUS ÊTES DÉJÀ VENU DÉJÀ, |
| BUT THE JOURNEY HAS JUST BEGUN. | MAIS LE VOYAGE VIENT DE COMMENCER. |

## synth_atypical_combined
- durée 67s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7501 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 30.7s (max 45.9s)
- rendu : 3/10 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×3, archivo-w900-d62×3, baloo2-w700×3, chewy×1 ; classes : comic×4, sans×3, condensed×3
- filigrane contre une bulle : 1 bloc(s) traduit(s)
- bulle ouverte : texte dans l ellipse
- origine des octets des images : page × 6 · durée moyenne d'obtention 406 ms
- durées moyennes par image (6) : obtention 406 ms · lecture du texte 5599 ms · traduction 561 ms · affichage 12817 ms
- détail de la lecture (dernière image) : ML Kit 1325 ms · Paddle 3005 ms · détecteur 1988 ms · total 3005 ms (en parallèle)
- mémoire de l'application (PSS) : 754 Mo
- lecture Paddle :  [y=0 langue=en boîtes=8 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=1 dont_étroites=0 bords=0] [zones : bulles=2 texte_bulle=4 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 43s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7514 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 23.9s (max 23.9s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w900-d62×6 ; classes : condensed×6
- origine des octets des images : page × 1 · durée moyenne d'obtention 525 ms
- durées moyennes par image (1) : obtention 525 ms · lecture du texte 13339 ms · traduction 430 ms · affichage 8236 ms
- détail de la lecture (dernière image) : ML Kit 2510 ms · Paddle 13262 ms · détecteur 7691 ms · total 13264 ms (en parallèle)
- mémoire de l'application (PSS) : 651 Mo
- lecture Paddle :  [y=0 langue=en boîtes=23 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=6 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 47s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7504 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 28.2s (max 28.2s)
- rendu : 2/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×3, fredoka-w600-d100×2 ; classes : sans×3, comic×2
- origine des octets des images : page × 1 · durée moyenne d'obtention 896 ms
- durées moyennes par image (1) : obtention 896 ms · lecture du texte 11351 ms · traduction 352 ms · affichage 14109 ms
- détail de la lecture (dernière image) : ML Kit 1806 ms · Paddle 11299 ms · détecteur 6946 ms · total 11300 ms (en parallèle)
- mémoire de l'application (PSS) : 649 Mo
- lecture Paddle :  [y=0 langue=en boîtes=16 colonnes=0 manga(dispo=-, lues=0)  croisées=1 relues=1 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=3 texte_bulle=5 texte_libre=3]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 33s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7507 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 15.3s (max 15.3s)
- rendu : 0/5 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×3, fredoka-w600-d100×2 ; classes : sans×3, comic×2
- origine des octets des images : page × 1 · durée moyenne d'obtention 355 ms
- durées moyennes par image (1) : obtention 355 ms · lecture du texte 1166 ms · traduction 411 ms · affichage 11879 ms
- mémoire de l'application (PSS) : 242 Mo
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 40s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (6001 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 22.5s (max 22.5s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : baloo2-w700×5, notosans-w700-d100×1 ; classes : comic×5, sans×1
- origine des octets des images : page × 1 · durée moyenne d'obtention 469 ms
- durées moyennes par image (1) : obtention 469 ms · lecture du texte 12651 ms · traduction 437 ms · affichage 7274 ms
- détail de la lecture (dernière image) : ML Kit 2138 ms · Paddle 12567 ms · détecteur 6955 ms · total 12591 ms (en parallèle)
- mémoire de l'application (PSS) : 653 Mo
- lecture Paddle :  [y=0 langue=en boîtes=18 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=2 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=2 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=6 texte_bulle=6 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 18 lignes (17 utilisées, 1 écartées) · bulles affichées 6 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| bubble: Please... take me as your disciple! | 100 % | oui | Plaît ... Prends-moi comme disciple! |
| bubble: I can't believe you came all the way here. | 100 % | oui | Je ne peux pas croire que tu viennes tout le chemin ici. |
| bubble: Who are you? What do you want from me? | 100 % | oui | Qui es-tu? Qu'attends-tu de moi? |
| bubble: The master will not see anyone today. | 100 % | oui | Le maître ne verra personne aujourd'hui. |
| bubble: Do I have no choice but to kill him? | 100 % | oui | Est-ce que je n'ai pas d'autre choix que de le tuer? |
| free: You will regret this. | 100 % | oui | Vous allez le regretter. |
| sfx: Boom! | 100 % | laissée telle quelle |  |

**Lecture OCR correcte : 7/7 · éléments traités comme attendu (traduits, onomatopées laissées) : 7/7**

## synth_en_variety_combined
- durée 41s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7546 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 22.6s (max 22.6s)
- rendu : 3/4 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×2, archivo-w900-d62×2 ; classes : sans×2, condensed×2
- origine des octets des images : page × 1 · durée moyenne d'obtention 324 ms
- durées moyennes par image (1) : obtention 324 ms · lecture du texte 12948 ms · traduction 467 ms · affichage 7282 ms
- détail de la lecture (dernière image) : ML Kit 2060 ms · Paddle 12892 ms · détecteur 6714 ms · total 12894 ms (en parallèle)
- mémoire de l'application (PSS) : 651 Mo
- lecture Paddle :  [y=0 langue=en boîtes=14 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=1 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=5 texte_bulle=4 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- note : modèle ja : ready (7504 ms)
- note : modèle fr : ready (1502 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 21.8s (max 21.8s)
- rendu : 4/4 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 1 · durée moyenne d'obtention 560 ms
- durées moyennes par image (1) : obtention 560 ms · lecture du texte 16949 ms · traduction 576 ms · affichage 2693 ms
- détail de la lecture (dernière image) : ML Kit 2213 ms · Paddle 16946 ms · détecteur 7053 ms · total 16947 ms (en parallèle)
- mémoire de l'application (PSS) : 769 Mo
- lecture Paddle :  [y=0 langue=ja boîtes=13 colonnes=9 manga(dispo=true, lues=9) ] [y=1184 langue=ja boîtes=1 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=4 texte_bulle=4 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
- OCR : 10 lignes (10 utilisées, 0 écartées) · bulles affichées 4 · hors image 0 · chevauchements 0 · texte < 10px 0

| texte attendu | lu par l'OCR | traduit ? | traduction |
|---|---|---|---|
| vertical: お願いします…弟子にしてください！ | 73 % | oui | S'il vous plaît ... s'il vous plaît soyez un disciple! |
| vertical: ここまで来るとは信じられない。 | 57 % | oui | Je ne peux pas croire que ça viendra ici |
| vertical: お前は誰だ？何が望みだ？ | 50 % | oui | Qui es-tu? Quel est l'espoir? |
| vertical: 師匠は今日は誰とも会わない。 | 46 % | oui | Le maître rencontre également n'importe qui aujourd'hui |

**Lecture OCR correcte : 0/4 · éléments traités comme attendu (traduits, onomatopées laissées) : 4/4**

## synth_ko_mlkit
- durée 41s · images 1 · traitées 1 · échecs 0 · sans texte 0 · moteur MLKIT · KO→FR
- note : modèle ko : ready (7503 ms)
- note : modèle fr : ready (1501 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 20.9s (max 20.9s)
- rendu : 5/7 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 1 · durée moyenne d'obtention 418 ms
- durées moyennes par image (1) : obtention 418 ms · lecture du texte 9423 ms · traduction 675 ms · affichage 8776 ms
- détail de la lecture (dernière image) : ML Kit 2227 ms · Paddle 9418 ms · détecteur 6852 ms · total 9420 ms (en parallèle)
- mémoire de l'application (PSS) : 634 Mo
- lecture Paddle :  [y=0 langue=ko boîtes=14 colonnes=0 manga(dispo=-, lues=0) ] [y=1184 langue=ko boîtes=1 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=6 texte_bulle=6 texte_libre=2]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 83s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7502 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 35.1s (max 45.7s)
- rendu : 32/38 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×20, archivo-w900-d62×18 ; classes : sans×20, condensed×18
- regroupement : 39 blocs lus pour 42 blocs réels · fusions à tort 0 · scissions 0
- origine des octets des images : page × 6 · durée moyenne d'obtention 295 ms
- durées moyennes par image (6) : obtention 295 ms · lecture du texte 8525 ms · traduction 878 ms · affichage 8680 ms
- détail de la lecture (dernière image) : ML Kit 3169 ms · Paddle 6565 ms · détecteur 4314 ms · total 6566 ms (en parallèle)
- mémoire de l'application (PSS) : 1091 Mo
- lecture Paddle :  [y=0 langue=en boîtes=15 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=10 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=7 texte_bulle=7 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- durée 79s · images 6 · traitées 6 · échecs 0 · sans texte 0 · moteur MLKIT · EN→FR
- note : modèle fr : ready (7506 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 33.6s (max 46.5s)
- rendu : 32/38 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- police : archivo-w700-d100×20, archivo-w900-d62×18 ; classes : sans×20, condensed×18
- regroupement : 39 blocs lus pour 42 blocs réels · fusions à tort 0 · scissions 0
- origine des octets des images : page × 6 · durée moyenne d'obtention 963 ms
- durées moyennes par image (6) : obtention 963 ms · lecture du texte 8628 ms · traduction 832 ms · affichage 6662 ms
- détail de la lecture (dernière image) : ML Kit 3001 ms · Paddle 6281 ms · détecteur 3963 ms · total 6281 ms (en parallèle)
- mémoire de l'application (PSS) : 872 Mo
- lecture Paddle :  [y=0 langue=en boîtes=15 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [y=1184 langue=en boîtes=10 colonnes=0 manga(dispo=-, lues=0)  croisées=0 relues=0 dont_étroites=0 bords=0] [zones : bulles=7 texte_bulle=7 texte_libre=0]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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
- note : modèle zh : ready (7502 ms)
- note : modèle fr : ready (1501 ms)
- note : gemma prêt : E2B=false E4B=false
- temps moyen par image : 16.4s (max 16.4s)
- rendu : 5/6 bulles à forme détectée · texte ne tenant pas dans sa zone : 0
- origine des octets des images : page × 1 · durée moyenne d'obtention 594 ms
- durées moyennes par image (1) : obtention 594 ms · lecture du texte 8848 ms · traduction 760 ms · affichage 5037 ms
- détail de la lecture (dernière image) : ML Kit 2002 ms · Paddle 8844 ms · détecteur 6709 ms · total 8846 ms (en parallèle)
- mémoire de l'application (PSS) : 625 Mo
- lecture Paddle :  [y=0 langue=zh boîtes=12 colonnes=0 manga(dispo=-, lues=0) ] [y=1184 langue=zh boîtes=1 colonnes=0 manga(dispo=-, lues=0) ] [zones : bulles=6 texte_bulle=6 texte_libre=1]
- priorité du modèle sur le GPU : indisponible : chargement : dlopen failed: library "/vendor/lib64/libOpenCL.so" not found: needed by /data/app/~~0KdhScyNaEpVYtUKtDjl9g==/app.manhwa.translator-BwbQRUmbSdlAHGBJi3UNUA==/base.apk!/lib/x86_64/libmtcl.so in namespace clns-6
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

Requêtes tierces servies par le faux site (donc non bloquées) : http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p2.png, http://cdn.test/images/p1.png, http://friend.test/page.html, http://friend.test/favicon.ico, http://cdn.test/images/p1.png, http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p2.png, http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p2.png, http://cdn.test/images/p1.png, http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p1.png, http://cdn.test/ads/ad.png, http://adnet.test/ad.js, http://cdn.test/images/p2.png, http://adnet.test/banner.gif, http://adnet.test/frame.html, http://popunder.test/landing, http://cdn.test/bannieres-generiques/ok.png, http://cdn.test/images/p2.png, http://cdn.test/images/p1.png

<details><summary>journal du bloqueur</summary>

```
Journal du bloqueur — 29 action(s)
  cadre : 4
  image : 8
  pop-up : 5
  redirection (liste) : 5
  requête : 1
  script : 4
  superposition : 2

17:16:15  pop-up  http://popunder.test/p1  (page : 10.0.2.2)
17:16:14  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:14  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
17:16:14  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:14  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:09  pop-up  http://popunder.test/p1  (page : 10.0.2.2)
17:16:08  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:08  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
17:16:08  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:08  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:04  redirection (liste)  http://popunder.test/clicked  ←  ||popunder.test^  (page : 10.0.2.2)
17:16:04  superposition  http://popunder.test/overlay  (page : 10.0.2.2)
17:16:03  redirection (liste)  http://popunder.test/landing  ←  ||popunder.test^  (page : 10.0.2.2)
17:16:03  pop-up  http://popunder.test/p1  (page : 10.0.2.2)
17:16:02  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:02  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
17:16:02  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
17:16:02  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)
17:15:58  redirection (liste)  http://popunder.test/clicked  ←  ||popunder.test^  (page : 10.0.2.2)
17:15:57  pop-up  http://popunder.test/btn  (page : 10.0.2.2)
17:15:56  redirection (liste)  http://popunder.test/clicked  ←  ||popunder.test^  (page : 10.0.2.2)
17:15:56  superposition  http://popunder.test/overlay  (page : 10.0.2.2)
17:15:55  requête  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
17:15:54  redirection (liste)  http://popunder.test/landing  ←  ||popunder.test^  (page : 10.0.2.2)
17:15:53  pop-up  http://popunder.test/p1  (page : 10.0.2.2)
17:15:52  cadre  http://adnet.test/frame.html  ←  ||adnet.test^  (page : 10.0.2.2)
17:15:52  image  http://cdn.test/ads/ad.png  ←  ||cdn.test/ads/  (page : 10.0.2.2)
17:15:52  image  http://adnet.test/banner.gif  ←  ||adnet.test^  (page : 10.0.2.2)
17:15:52  script  http://adnet.test/ad.js  ←  ||adnet.test^  (page : 10.0.2.2)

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