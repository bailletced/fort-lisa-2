# Vague de feu (`blaze`)

> Contexte : battle · Statut : implémentée · Jalon : prototype ([ADR 0032](../../decisions/0032-demeure-lumiere-ruines-et-dons.md))

## But

Le héros envoie un feu qui court au sol devant lui et renverse tout ce qu'il atteint. À la première personne, un coup qui part au loin se voit bien mieux qu'une onde autour de soi : c'est la compétence du héros d'une [demeure](dwelling.md).

## Règles

- À l'impact, le feu part du centre du héros, droit devant son regard (`BlazeKind`, engine.md §6.6) ; il ne change plus de direction, même si le héros bouge.
- Il avance à chaque tick après les projectiles, et s'éteint à sa portée ou contre un mur, même mince ; il frappe encore qui s'y adosse. Il garde l'appui d'où il part : il ne monte ni ne descend d'un mur (`BlazeSystem`, §6.6).
- Il frappe une seule fois chaque ennemi que son front franchit, et projette les survivants dans sa propre direction, pas à partir du héros, sauf une unité inébranlable ou gelée ([coup en arc](cleave-knockback.md)) (`BlazeSystem`, `knockBack`, §6.6). Une unité trop au-dessus ou au-dessous de lui, comme une unité volante, n'est pas touchée.
- Seul le héros d'un siège en lance (`OnlyHeroesLaunchBlazesRule`, §4) : les feux font partie de la vue du siège.
- Les dons le changent : trois feux en éventail avec `COURAGE`, le gel avec `PATIENCE` ; avec `COURAGE`, le dernier coup d'une chaîne en lance aussi un (`blazeAhead`), sans `AttackStarted` propre ([demeure](dwelling.md)).
- Non traité : le visualiseur ne montre pas les feux.

## Contrat observable

- Aucun événement propre. Phase 4 : `AttackStarted` au début du geste, le feu part à l'impact. Phase 5, par ennemi touché : `Damaged`, les effets des dons, puis `KnockedBack` et `StateChanged(→KNOCKED_BACK)`. `SiegeView.blazes` donne le front de chaque feu.
- Clés YAML : `kind: blaze`, `range`, `blaze.speed`, `blaze.width`, `knockback.*`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Kind | `BlazeKind` |
| Course et dégâts | `BlazeSystem` |
| Feu en cours | `Blaze`, `BlazeView` |
| Ce que le joueur voit | `Fires` |

## Tests de référence

- Unit/Domain : `HeroSkillsTest` (`a wall stops the fire of a hero that climbs, wherever its steps fall`, `a fire throws along its way, even who stands aside of it`).
