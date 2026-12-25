# Traversée

> Contexte : battle · Statut : implémentée · Jalon : avancée du J3 ([ADR 0025](../../decisions/0025-terrain-et-chemins.md), [0028](../../decisions/0028-unites-volantes.md))

## But

Selon son YAML, une unité grimpe à l'échelle, nage, vole, contourne ou renonce. Si ça ne marche pas, les unités restent collées à un mur, ou deux types réglés différemment se déplacent pareil.

## Règles

- Le terrain d'une case est celui de la dernière zone qui la couvre, sinon le sol (`ArenaDef`, engine.md §8 « Grille »).
- Au sol, une unité ne franchit que les terrains de sa `traversal` ; les autres lui sont des murs, même poussée ou projetée (`Navigation`, `NavGrid`).
- Une unité qui a une `altitude` vole : elle franchit tout au coût du sol, sauf les tours, qu'elle contourne (`UnitDef.crossings`, §8 « Vol »). Elle passe au moins aussi haut que les murs (`UnitsFlyAboveTheWallsRule`).
- Au sol et en l'air, les unités ne se poussent pas et ne s'attendent pas (`MovementSystem`, `Collisions`, `DecisionSystem`, §8 « Vol »).
- Le nombre d'un terrain ralentit l'unité et pèse dans son choix : elle prend le chemin le plus rapide pour elle (`UnitPaths`, `PathFinder`, §8 « Chemin »).
- Pour `ENGAGE`, un ennemi sans chemin laisse sa place au suivant (`TargetChoice`, §5.2). Si aucun n'est accessible, ou sans chemin vers le lieu d'un `ADVANCE`, la liste passe au comportement suivant (`BehaviorChoice`, §5.1). `AVOID` n'exige aucun chemin.
- Une capacité n'est choisie que si un chemin mène à sa portée : un tireur tire d'une rive à l'autre, un cavalier y préfère son onde à son épée (`AbilityChoice`, §5.3).
- Une route s'arrête dès que l'unité est à portée, et une unité à portée n'entre pas dans l'eau pour se rapprocher (`PathFinder`, §8 « But »).
- Une unité trop large pour un passage ne le prend pas ; il doit être un peu plus large qu'elle (`UnitCells`).
- Deux alliés voisins, en route vers la même case, passent l'un après l'autre, le plus proche d'abord ; qui se bat ne retient personne (§8 « Priorité »).
- Une charge exige une ligne droite libre (`ChargeKind`, §5.3).
- Limites : une unité large peut refuser un passage où elle tiendrait de peu, car une case ne compte que si l'unité tient en son centre (§8 « Graphe ») ; déployée là, elle ne bouge plus. Deux alliés qui se croisent sur une échelle se gênent.
- Non traité : étages, capacités réservées au sol ou à l'air (une épée atteint une unité volante), ligne de vue des tirs, contournement en fuyant (`AVOID`, `FLEE`).

## Contrat observable

- Aucun événement : la traversée se voit aux positions. L'en-tête de trace porte `arena.terrain`.
- Clés YAML : `traversal` et `altitude` d'une unité, `terrain` d'une arène.
- En jeu : murs, tours, échelles et eau sont des blocs ; une unité volante est affichée à son altitude, et meurt au sol ; l'unité nage à la surface et franchit l'échelle au niveau du sol.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Chemins d'un type d'unité | `Navigation`, `UnitPaths` |
| Décision, suivi de la route, priorité | `DecisionSystem` |
| Recherche | `PathFinder`, `UnitCells`, `RegionCells`, `StraightLines` |
| Route d'une unité | `Route` |
| Règle | `UnitsFlyAboveTheWallsRule` |
| Lecture | `ArenaYaml`, `TraversalYaml` |
| Blocs | `ArenaGenerator` |

## Tests de référence

- `TraversalTest` (Unit/Domain) : deux unités qui ne diffèrent que par un coût, nageur, grimpeur, marcheur, renoncement, file à l'échelle, angle d'un mur épais.
- `FlightTest` (Unit/Domain) : survol, tours, renoncement, altitude, échelle partagée avec un grimpeur.
- `UnitPathsTest` (Unit/Domain) : routes ; sur 200 grilles tirées au sort, le chemin trouvé est le moins cher.
- `CrossingsTest` (Acceptance) : quel type franchit quel terrain dans `crossings` ; golden du même nom.
- `StrongholdTest` (Acceptance) : sept types, dans `assault` et `exodus`, prennent chacun leur suite de passages dans l'arène `stronghold` ; goldens des mêmes noms.

## Décisions

- Un seul nombre par terrain : le choix d'une unité s'explique toujours par le temps qu'elle gagne.
- `RegionCells` écarte d'un coup un ennemi hors d'atteinte : sinon, dans une arène coupée en deux, chaque unité relirait des centaines de cases par ennemi.
- Une route est gardée tant que son but a peu bougé, au regard de la distance restante : mesures dans l'[ADR 0025](../../decisions/0025-terrain-et-chemins.md).
