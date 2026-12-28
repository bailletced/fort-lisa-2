# Mouvement

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

Les unités marchent vers leur cible, s'arrêtent à portée, s'écartent de leurs alliés trop proches et ne se chevauchent pas : la mêlée reste lisible, une ligne de piquiers tient sa forme et un troll projeté vole sans traverser les murs. Si ça ne marche pas, les armées se fondent en un seul point, ou glissent à travers la bordure.

## Règles

- La requête spatiale reconstruite en phase 2 renvoie les unités vivantes à moins de `radius`, triées par id, jusqu'à la phase 6 (`SpatialSystem`, `GridSpatialQuery`, engine.md §2, §8).
- Le mouvement ne lit que ce que le combat a posé : l'intent (phase 3, ou phase 4 pour une onde de terreur), la projection et la charge en cours ; il ne décide rien d'autre (`MovementSystem`, engine.md §8).
- Au début de la phase 6, une photo des positions est prise ; vitesse désirée, séparation et plafond la lisent, si bien que l'ordre d'intégration ne change rien aux vitesses (`Photo`, engine.md §8).
- `HOLD` : vitesse nulle, sans séparation. `SEPARATE_ONLY` : séparation seule. `APPROACH` : vers la position de la cible, ou vers un lieu (`ADVANCE`), ralentie sur la zone d'arrivée, nulle à `stopDistance` bord à bord, et jamais au-delà de sa cible ; l'intent vise la prochaine case si l'unité suit une route ([traversée](traversal.md)) (`MovementSystem`, engine.md §8 étape 1).
- La séparation ne compte que les alliés vivants qui la poussent (`UnitState.pushes`, [traversée](traversal.md)), sommés par id croissant ; deux centres confondus s'écartent sur X, l'id le plus grand vers +X (`MovementSystem`, engine.md §8 étape 2).
- La vitesse est plafonnée à la vitesse par tick de l'unité, réduite si elle est ralentie ([demeure](dwelling.md)), divisée par le coût du terrain sous son centre (`UnitPaths`) ; le `yaw` suit la vitesse quand elle dépasse un seuil infime, sinon il est gardé ; une unité à portée, qui attend sa recharge, regarde sa cible même si ses alliés la poussent ; un héros regarde où regarde son joueur (`MovementSystem`, engine.md §8 étape 3).
- Une position invalide est refusée : on essaie le pas complet, puis X seul, puis Z seul, sinon l'unité reste sur place ; même repli pour la projection et les collisions (`moveWithFallback`, engine.md §8 étape 4).
- Une unité effrayée court à l'opposé de la source de sa peur, à pleine vitesse, et glisse le long des murs ; une unité en charge va tout droit, sans séparation, et s'arrête contre un mur (`MovementSystem`, engine.md §8 étapes 1 et 6).
- Une unité projetée ignore son intent, garde son `yaw`, a une vitesse nulle et suit une parabole de hauteur `height` au-dessus de ce qui la porte (`MovementSystem`, `Climbing`, engine.md §8 étapes 0 et 5). La fin de la projection (`elapsed == totalTicks`) est traitée en phase 3 par la décision, pas par le mouvement (engine.md §5.5).
- Collisions : un nombre fixe de passes, chacune sur une nouvelle photo ; chaque paire vivante qui se pousse (`UnitState.pushes`) et se chevauche pousse ses deux unités selon le carré des rayons, sauf la bannière d'un [siège](siege.md), que rien ne pousse ; les poussées sont sommées puis appliquées par id. Le résultat est identique, bit pour bit, au parcours exhaustif des paires (`Collisions`, engine.md §8).
- Position valide : la case du centre est ouverte à l'unité, selon son type et ce sur quoi elle se tient ([traversée](traversal.md)), et aucun carré fermé, hors grille compris, n'est à moins du rayon (`NavGrid`, engine.md §1, §8 « Grille »).
- Les unités mortes (`hp ≤ 0`), même pas encore `DEAD`, ne bougent pas, ne poussent pas et ne sont pas trouvées par la requête spatiale (`MovementSystem`, `Collisions`, `GridSpatialQuery`, engine.md §1 « Vivant »).

## Contrat observable

- Aucun `BattleEvent` : le mouvement ne change que `x`, `z`, `y`, `yaw`, `vx`, `vz`, `KnockbackMotion.elapsed` et `ChargeMotion.elapsed`, qui entrent dans le hash, ainsi que `footing` et `elevation`, qui n'y entrent pas : `y` en découle.
- Trace : champs `x`, `y`, `z`, `yaw` du tuple d'unité ; en debug, une entrée `steering` (`SteeringTrace`) par unité vivante ni projetée ni en charge, par id.
- YAML : `radius`, `speed` et `altitude` de l'unité ; `knockback.distance`, `.height`, `.ticks` d'un `cleave_knockback` ou d'une `charge` ; `charge.speed`, `.overrun`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Système (phase 2) | `SpatialSystem` |
| Requête spatiale | `GridSpatialQuery`, `UniformGrid` |
| Système (phase 6) | `MovementSystem` |
| Collisions | `Collisions` |
| Montée, puis `y` de chaque unité | `Climbing` |
| Photo des positions | `Photo` |
| Grille de navigation | `NavGrid` |
| Intent (écrit par le combat) | `MovementIntent` |

## Tests de référence

- Unit/Domain : `MovementSystemTest` (intents, séparation, plafond, `yaw`, murs, projection, debug), `CollisionsTest` (poussées, masses, passes, murs), `CollisionTest` (200 unités, 100 ticks, égalité par `toRawBits` avec le parcours exhaustif), `SpatialSystemTest` (égalité avec la requête exhaustive), `NavGridTest` (validité contre la définition du §1, obstacles compris).
- Arènes de test : `asciiArena` (testFixtures).

## Décisions

- Une unité à portée regarde sa cible plutôt que sa vitesse : la séparation, qui la pousse pendant la recharge, retournait les archers.
- La grille uniforme remplace le parcours exhaustif sans en changer les résultats : la requête renvoie un sur-ensemble trié par id, filtré à la distance exacte.
- Les collisions parcourent les paires (i, j > i) dans l'ordre lexicographique grâce aux candidats triés de la grille : chaque somme reçoit les mêmes termes dans le même ordre que le parcours exhaustif, d'où l'égalité bit pour bit.
- `NavGrid` calcule la clearance de chaque case depuis la praticabilité, pour le raccourci de `isValid`. La marge (demi-diagonale arrondie au-dessus) dépasse toute erreur d'arrondi. Elle est plafonnée, car seules les cases proches sont lues : comparer chaque case à toutes les cases bloquées coûterait trop sur une grande arène. Au-delà, `isValid` parcourt les carrés.
