# Coup au corps à corps (`melee_strike`)

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

Le fantassin frappe la cible qu'il a engagée ; le coup tombe à l'impact, pas à la fin de l'animation. Une légère marge
pardonne à une cible qui recule d'un pas pendant le windup.

## Règles

- L'impact a lieu en phase 4 à `stateTicks == windupTicks`, seulement si l'attaquant est vivant (`AbilitySystem`,
  engine.md §6).
- Le coup touche si la cible est vivante et `edge ≤ range + MELEE_TOLERANCE`, dans la portée en hauteur (`reachesInHeight`, engine.md §5.3), jamais en vol ; sinon il manque, sans événement
  (`MeleeStrikeKind`, §6.1).
- Dégâts selon §7 (`Damage`). Le kind ne compte aucune cible supplémentaire pour l'utilité (N = 0, §5.3).

## Contrat observable

- `Damaged(sourceId, targetId, amount, type, hpAfter)` en phase 4, puis `StateChanged(→RECOVER)` de l'attaquant.
- Clés YAML : `kind: melee_strike`, `range`, `heightRange`, `windupTicks`, `damage`, `bonus`, `animation`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Kind | `MeleeStrikeKind` |
| Appelé par | `AbilitySystem` |
| Dégâts | `Damage` |

## Tests de référence

- Unit/Domain : `MeleeStrikeKindTest` (`a strike reaches a target that stepped back up to MELEE_TOLERANCE beyond range`,
  `a strike beyond the tolerance misses silently`).
