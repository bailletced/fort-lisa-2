# Traversée

> Contexte : battle · Statut : implémentée · Jalon : avancée du J3 ([ADR 0025](../../decisions/0025-terrain-et-chemins.md))

## But

Selon son YAML, une unité grimpe à l'échelle, nage, contourne ou renonce. Si ça ne marche pas, les unités restent collées à un mur, ou deux types réglés différemment se déplacent pareil.

## Règles

- Le terrain d'une case est celui de la dernière zone qui la couvre, sinon le sol (`ArenaDef`, engine.md §8 « Grille »).
- Une unité ne franchit que les terrains de sa `traversal` ; les autres lui sont des murs, même poussée ou projetée (`Navigation`, `NavGrid`).
- Le nombre d'un terrain ralentit l'unité et pèse dans son choix : elle prend le chemin le plus rapide pour elle (`UnitPaths`, `PathFinder`, §8 « Chemin »).
- Sans chemin vers l'ennemi ou le lieu, le comportement n'est pas valide et la liste passe au suivant (`BehaviorChoice`, §5.1).
- Un tireur approche seulement jusqu'à portée : il peut tirer d'une rive à l'autre.
- Une unité trop large pour un passage ne le prend pas (`UnitCells`).
- Deux unités qui visent la même case passent l'une après l'autre, la plus proche d'abord (§8 « Priorité »).
- Une charge exige une ligne droite libre (`ChargeKind`, §5.3).
- Non traité : hauteur et étages, ligne de vue des tirs, contournement en fuyant (`AVOID`, `FLEE`).

## Contrat observable

- Aucun événement : la traversée se voit aux positions. L'en-tête de trace porte `arena.terrain`.
- Clés YAML : `traversal` d'une unité, `terrain` d'une arène.
- En jeu : murs, échelles et eau sont des blocs ; l'unité nage à la surface et franchit l'échelle au niveau du sol.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Chemins d'un type d'unité | `Navigation`, `UnitPaths` |
| Recherche | `PathFinder`, `UnitCells`, `StraightLines` |
| Route d'une unité | `Route` |
| Lecture | `ArenaYaml`, `UnitYaml` |
| Blocs | `ArenaGenerator` |

## Tests de référence

- `TraversalTest` (Unit/Domain) : deux unités qui ne diffèrent que par un coût, nageur, grimpeur, marcheur, renoncement, file à l'échelle.
- `UnitPathsTest` (Unit/Domain) : routes ; sur 200 grilles tirées au sort, le chemin trouvé est le moins cher.
- Golden `crossings` (Acceptance).

## Décisions

- Un seul nombre par terrain : le choix d'une unité s'explique toujours par le temps qu'elle gagne.
- Une route est gardée tant que son but a peu bougé, au regard de la distance restante : recalculer à chaque pas d'une cible lointaine coûtait 42 ms par tick à 1 000 unités, contre 16.
