# Tir à distance (`ranged_shot`)

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

L'archer lance à l'impact un projectile guidé qui suit sa cible et inflige les dégâts à l'arrivée. Le joueur voit la
flèche voler ; un tir déjà parti touche même si l'archer meurt entre-temps.

## Règles

- À l'impact, si la cible est vivante : un projectile part de `y + SHOT_HEIGHT`, pour `max(1, ceil(edge / vitesse × TICKS_PER_SECOND))`
  ticks de vol (`RangedShotKind`, engine.md §6.2). Pas de contrôle de portée à l'impact, ni à plat ni en hauteur.
- La portée en hauteur d'un tir est sans limite par défaut : du sol, avec les portées par défaut, seuls lui
  et l'onde de terreur atteignent une unité qui vole à plus de `BODY_HEIGHT` (`reachesInHeight`, §5.3).
- Phase 5, par id : cible morte, retirée ou à l'abri (la lumière portée d'une [demeure](dwelling.md)) ⇒ le projectile disparaît ; sinon il parcourt `1 / ticksRemaining` du chemin
  vers la poitrine de la cible (`HIT_HEIGHT`) ; à 0, dégâts au nom du tireur (`ProjectileSystem`, §6.2).
- Le projectile garde l'équipe et la définition du tireur : il survit à sa mort et à son retrait (`Projectile`,
  `ProjectileSystem`, §6).
- Lancé en phase 4, il vole dès la phase 5 du même tick : il touche `ticksRemaining − 1` ticks après son lancement
  (`ProjectileSystem`, §2, §6.2).

## Contrat observable

- Phase 4 : `ProjectileLaunched(projectileId, ownerId, targetId)` puis `StateChanged(→RECOVER)`.
- Phase 5 : `Damaged` (avec `sourceId = ownerId`) à l'arrivée, ou `ProjectileExpired`.
- Rendu : un projectile retiré par le moteur peut rester affiché quelques ticks, le temps que le client le voie atteindre
  sa cible (`WseeRenderer`, contracts.md C4).
- Trace : champ `p` de chaque ligne `tick`, tuples `[id, ownerId, targetId, x, y, z]`. Clés YAML : `kind: ranged_shot`,
  `projectile.speed`, `heightRange`, `preferredRange`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Kind | `RangedShotKind` |
| Système (phase 5) | `ProjectileSystem` |
| État | `Projectile` |
| Rendu en jeu (C4) | `ProjectileRenderer`, `PlaceholderProjectileRenderer`, `WseeRenderer` |

## Tests de référence

- Unit/Domain : `RangedShotKindTest`, `ProjectileSystemTest` (`a projectile outlives its removed shooter and credits it
  with the kill`).
- Unit/Domain : `FlightTest` (qui atteint une unité volante, portée en hauteur d'un tir).
- Unit/Domain, partie entière : `CombatScenarioTest` (`two archers in range shoot each other dead…`).

## Décisions

- Le projectile avance de `(point visé − position) / ticksRemaining` (lecture d'engine.md §6.2 « la fraction
  1 / ticksRemaining ») : au dernier tick, il atteint le point visé, où qu'ait bougé la cible.
