# 0032 — Demeure : une lumière qui guide, des ruines qu'on relève, des dons

**Statut :** Proposée (2026-12-26). Prototype « la première demeure », branche `feat/first-dwelling`.

## Contexte
Le siège ([ADR 0031](0031-siege-heros-et-ordres.md)) a été joué : une horde de plusieurs centaines d'unités est illisible à la première personne, le joueur n'y sent pas son poids, et ses compétences ne se voient pas. Le jeu change de forme : les joueurs suivent une lumière dans un château endormi, salle après salle. Il faut une première salle jouable en cinq minutes, qui réponde à trois questions : suivre et garder la lumière est-il un plaisir ou une corvée ? Choisir ce qu'on relève change-t-il l'assaut ? Sent-on un don dans son arme ?

## Décision
- **Une demeure est une option du siège** (`SiegeDef.dwelling`). Sans elle, ni règle ni hash ne changent.
- **La lumière est la bannière du siège**, donc une unité : ses points de vie sont son éclat, la perdre perd la partie. C'est une nuée de feu que personne ne porte : elle va d'elle-même au foyer, attend ses héros, s'arrête devant l'ennemi, et peut être frappée à tout moment ; arrivée, les assauts commencent.
- **Une seule commande pour les mains, `Interact`.** Le moteur choisit ce que le héros a à portée, dans un ordre fixe, et publie ce choix à chaque tick (`HeroView.atHand`) : l'écran annonce toujours ce que la touche va faire. Aucun menu.
- **Des ennemis dangereux** : ils s'alertent les uns les autres, certains (`quencher`) ne veulent que la lumière, les géants (`brute`) ne se laissent pas projeter. Le coup de base est une chaîne dont seul le dernier coup projette : sans cela, frapper en boucle suffit à empêcher tout ennemi d'agir.
- **Une ruine relevée change le terrain pendant la bataille.** L'arène du monde devient mutable (`World.arena`), et la navigation est reconstruite entière : cela arrive trois fois par partie, sur une petite arène. Une ruine peut aussi amener des défenseurs.
- **Une arme trouvée remplace le coup de base** par une autre capacité du héros, écrite dans son YAML. **Un don change l'effet de tous ses coups, et ceux de ses soldats** : un feu, un éclair ou du gel, pas un pourcentage qu'on ne voit pas. L'arme donne la forme, le don l'effet : trois dons et deux armes donnent six façons de frapper sans une capacité de plus.
- **Peu d'ennemis** : quelques dizaines par assaut, chacun assez solide pour qu'on le voie reculer.

## Options écartées
- **Une commande par geste** (`TakeLight`, `RaiseRuin`…) : le serveur devrait savoir ce qui est à portée, donc refaire le calcul du moteur.
- **La lumière comme objet abstrait** (position et jauge hors des unités) : il faudrait lui réécrire le ciblage, les dégâts, la mort et l'affichage.
- **Une lumière portée par un joueur ou, seul, par un compagnon** : c'était la première version, jouée. Porter prenait les mains du joueur sans rien lui donner à faire, et l'usage de la touche ne se devinait pas.
- **Mettre à jour la grille case par case :** régions, lignes droites et échelles en dépendent ; tout reconstruire est plus sûr, et assez rapide.
- **Des dons écrits en YAML** (effets composables) : trois dons ne disent pas encore quelle grammaire il faudrait. Leurs nombres sont dans `Tuning`.

## Conséquences
- Tout ce qui lit l'arène pendant la bataille lit `World.arena` ; `definition.arena` reste l'arène de départ, celle des règles et de l'en-tête de trace.
- Le visualiseur ne montre pas encore les ruines relevées : les unités y traversent un mur absent ou s'arrêtent devant un mur invisible.
- Hors du prototype : le boss, les autres salles, les autres dons, l'histoire, les groupes d'unités.
