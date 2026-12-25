# 0025 — Terrain et recherche de chemin : une grille par façon de se déplacer, un seul nombre par terrain

**Statut :** Acceptée (2026-12-25). Avance une partie du jalon J3 ; complète l'[ADR 0024](0024-comportement-des-unites.md).

## Contexte
Les unités doivent pouvoir, ou non, décider de grimper à une échelle, de nager ou de contourner, selon leur YAML. Jusqu'ici l'arène était vide et une unité marchait en ligne droite. Il faut tenir 1 000 unités, rester déterministe, et garder un réglage lisible.

## Décision
- **Quatre terrains :** sol, mur, eau, échelle. L'arène les décrit par une liste de rectangles ; le dernier qui couvre une case l'emporte.
- **`traversal` dans le YAML de l'unité** donne un nombre par terrain qu'elle sait franchir : combien de fois plus de temps y prend un bloc. Absent, le terrain lui est fermé comme un mur. **Le même nombre règle la vitesse et le choix du chemin** : l'unité prend le plus rapide pour elle. Un nageur à `4.0` ne se jette à l'eau que si le détour coûte plus que quatre fois la largeur d'eau à traverser.
- **Le comportement choisit où, la navigation par où.** S'il n'y a aucun chemin, `engage` et `advance` ne sont pas valides et la liste passe à la suite : une unité ne reste pas collée à un mur.
- **Une grille par `traversal`, des chemins par type d'unité** (`Navigation`). Tout ce qui déplace une unité, collisions et projections comprises, lit la sienne : nul n'est poussé dans l'eau s'il ne nage pas.
- **A\* par unité**, écrit dans le domaine, sur les cases où l'unité tient. Les cases reliées sont numérotées une fois par type : un but hors d'atteinte est en général écarté en temps constant, sinon seules les cases autour de lui sont lues. Sur un sol sans obstacle, rien n'est cherché.

## Conséquences
- Les arènes plates donnent les mêmes batailles qu'avant, tick par tick.
- Mesuré à 1 000 unités, arène 128 × 80 avec un mur et une rivière : 6 ms par tick pour des unités à perception bornée, 16 ms sans perception, contre environ 1 ms à plat ; 4 ms quand une rivière sans gué sépare les deux armées. Garder une route tant que son but a peu bougé a ramené le pire cas de 42 à 16 ms. Aucun test ne surveille ces chiffres : les seuils de l'ADR 0013 ne jouent que sur un sol plat. Une unité destinée à une arène accidentée doit donc avoir une `perception`. Au premier tick d'une bataille, toutes cherchent leur chemin à la fois : un à-coup est probable.
- **Limites.** Une échelle est un passage à hauteur de sol : les étages demandent plusieurs surfaces par case (ADR 0024 §4) et viendront avec le relief. Les projectiles passent au-dessus des murs, faute de ligne de vue. `avoid` et la fuite vont droit devant.

## Alternatives écartées
- **Deux nombres, vitesse et réticence :** plus fin, mais l'unité pourrait choisir un chemin plus lent sans que rien ne l'explique à l'écran. À ajouter si un réglage le demande.
- **Champ de flux par destination :** idéal quand beaucoup d'unités vont au même lieu, mais ici chacune suit sa cible, qui bouge. À reprendre pour les voies du J5.
- **Bibliothèque de pathfinding :** l'ordre d'exploration doit être fixé pour les replays, et l'algorithme tient en un fichier.
