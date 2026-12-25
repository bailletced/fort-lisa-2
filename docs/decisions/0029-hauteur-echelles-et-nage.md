# 0029 — Hauteur : on monte sur les murs par des échelles, et l'eau est profonde

**Statut :** Acceptée (2026-12-25). Complète l'[ADR 0025](0025-terrain-et-chemins.md) et l'[ADR 0028](0028-unites-volantes.md).

## Contexte
Avec l'ADR 0025, une échelle est une case du mur franchie à hauteur de sol, et un nageur marche sur l'eau. En jeu, les échelles paraissent mal placées, et rien ne monte ni ne nage. On veut des unités qui grimpent et se battent en hauteur.

## Décision
- **Le dessus d'un mur est un sol**, à la hauteur de ce mur (`height` dans l'arène, sinon celle de la bordure), pour les unités qui ont `ladder` dans leur `traversal`.
- **Seule une échelle y mène.** Elle est devant le mur et s'y appuie ; une échelle sans mur voisin, ou entre des murs de hauteurs différentes, est refusée. Deux murs de hauteurs différentes ne communiquent pas par le haut. L'unité monte à la verticale, sans quitter sa case.
- **Une case garde une seule surface.** Elle offre un appui (`Footing`) : sol, dessus de mur ou échelle, qui joint les deux. Tout le reste de la recherche de chemin est inchangé, et une montée coûte sa hauteur.
- **Sur une échelle, deux alliés se laissent passer** tant que l'un des deux avance : dans une seule case, l'un qui monte et l'autre qui descend se bloqueraient pour toujours.
- **À bout de bras, il faut être à peu près à la même hauteur** : épée, coup circulaire et charge n'atteignent pas une cible à plus de `BODY_HEIGHT` au-dessus ou au-dessous. L'[ADR 0030](0030-portee-en-hauteur.md) rend cette portée réglable.
- **On voit l'unité grimper et nager** : `animations.climb` et `animations.swim`, facultatifs, remplacent le clip de marche. Sur l'échelle, l'unité regarde le mur.
- **Un nageur s'enfonce** de `SWIM_DEPTH` : c'est de l'affichage, les règles ne changent pas dans l'eau.

## Conséquences
- Les batailles sur terrain plat ne changent pas, tick par tick.
- Un tireur posté sur un mur n'est à portée d'épée que de ceux qui savent grimper.
- Mesuré à 1 000 unités aux comportements variés, sur une arène de 128 × 80 avec rivière, remparts, échelles et tours (`stress-highlands`) : 1,9 ms par tick pour le moteur seul ; 4,5 ms pour le serveur, joueur au-dessus de la mêlée, et 11 ms au 99ᵉ centile, sans aucun tick en retard.
- **Limites.** Personne ne tombe ni n'est poussé d'un mur. On n'attaque pas depuis le milieu d'une échelle. Rien ne passe sous un mur : les étages superposés restent à faire (ADR 0024 §4).

## Alternatives écartées
- **Plusieurs surfaces par case :** ponts et étages, mais des chemins et des collisions en trois dimensions ; inutile pour des remparts.
- **Hauteur libre par case, avec des pentes :** à reprendre avec le relief du J3.
- **Tomber d'un mur :** demande des dégâts de chute, une décision d'équilibrage.
