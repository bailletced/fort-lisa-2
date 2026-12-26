# Charge (`charge`)

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

Le cavalier de l'effroi cabre sa monture, puis fonce au galop à travers la ligne ennemie : chaque ennemi touché est blessé
et projeté. Sans elle, un cavalier n'est qu'un fantassin plus gros.

## Règles

- La capacité n'est choisie qu'à `edge ≥ minRange` : trop près, il n'y a pas d'élan ; et si l'unité
  tient sur toute la ligne droite vers la cible ([traversée](traversal.md)) (`ChargeKind`, `AbilityChoice`,
  engine.md §5.3). Elle est engagée si, de plus, `edge ≤ range` (`DecisionSystem`, §5.4).
- L'impact du windup lance la course vers la position qu'a la cible à cet instant, `overrun` blocs au-delà. La direction
  ne change plus : une cible qui s'écarte évite la charge (`ChargeKind`, §6.4).
- Sans cible vivante à l'impact, ou centres confondus : pas de course, `RECOVER` directement, avec le clip d'arrêt
  (`ChargeKind`, §6.4, §5.6).
- Chaque ennemi vivant touché à l'avant, dans la portée en hauteur (`reachesInHeight`, engine.md §5.3), subit les dégâts puis, s'il survit, la projection, une seule fois par charge. Ni la bannière d'un [siège](siege.md) ni une unité inébranlable (`steady`) n'est projetée.
  Pas de tir ami (`ChargeKind`, §6.4).
- La course finit à son terme ou contre un mur ; l'unité récupère alors avec son clip d'arrêt (`MovementSystem`, §8
  étape 6 ; `AbilitySystem`, §6.4).
- Une projection ou une onde de terreur annule la charge, sans remboursement de recharge (`CleaveKnockbackKind`,
  `ChargeKind`, `TerrorWaveKind`, §5.5).

## Contrat observable

- Phase 3 : `StateChanged(→WINDUP)`, `AttackStarted`. Phase 4, à l'impact : `StateChanged(→CHARGING)`, sinon
  `StateChanged(→RECOVER)`.
- Phase 4 des ticks suivants, par ennemi touché : `Damaged` et, s'il survit, `KnockedBack` et
  `StateChanged(→KNOCKED_BACK)` ; à la fin, `StateChanged(→RECOVER)`.
- Clés YAML : `kind: charge`, `heightRange`, `charge.minRange`, `.speed`, `.overrun`, `.run`, `.stop`, `knockback.*`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Kind | `ChargeKind` |
| Course | `ChargeMotion`, `MovementSystem` |
| Fin de course | `AbilitySystem` |

## Tests de référence

- Unit/Domain : `ChargeKindTest`, `AbilityChoiceTest` (`a charge is chosen only with room for a run-up, even when nothing
  else is ready`).
- Acceptance : golden `dread-rider-vs-army`.

## Décisions

- Un état à part, `CHARGING`, plutôt qu'un windup mobile : les dégâts tombent toujours au contact, jamais « quand
  l'animation finit », et le renderer sait quand jouer le galop.
- Direction figée : la charge se lit et s'esquive ; une charge guidée toucherait toujours.
