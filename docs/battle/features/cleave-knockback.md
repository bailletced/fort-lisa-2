# Coup en arc et projection (`cleave_knockback`)

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

Le troll balaie un arc devant lui : il touche plusieurs ennemis, les plus proches d'abord, et projette les survivants,
ce qui interrompt leurs attaques. C'est ce qui rend un troll dangereux pour l'infanterie groupée.

## Règles

- Direction de frappe : vers la cible principale vivante, sinon selon le `yaw` (aussi quand leurs centres sont
  confondus) (`CleaveKnockbackKind`, engine.md §6.3).
- Cibles : ennemis vivants à `edge ≤ range`, dans la portée en hauteur (`reachesInHeight`, engine.md §5.3), dont l'angle avec la direction de frappe est ≤ `arc / 2` ; un ennemi sur le
  centre de l'attaquant est dans l'arc. Triées par `edge` puis id, au plus `maxTargets`. Pas de tir ami.
- Pour chaque cible, dans cet ordre : dégâts (§7) ; si la capacité a un `knockback`, et que la cible survit, n'est ni la bannière d'un [siège](siege.md) ni inébranlable (`steady`), ni gelée ([demeure](dwelling.md)), projection à `distance / ticks` par tick, la distance étant allongée par un don (`pushFactor`, [demeure](dwelling.md)), depuis
  l'attaquant (ou selon la direction de frappe si les centres sont confondus), et passage en `KNOCKED_BACK`.
- Le dernier coup d'une chaîne (`next`, [siège](siege.md)) peut aussi geler ou lancer un feu, selon les dons de qui frappe ([demeure](dwelling.md)).
- La projection annule un windup ou une charge, sans impact ni remboursement de recharge, et redémarre une projection en cours, sauf un gel
  (`AbilitySystem`, `DecisionSystem`, §5.5). Elle se termine quand `elapsed == totalTicks` (avancé par le mouvement) ; une unité
  effrayée fuit alors (voir [terror-wave](terror-wave.md)).
- Utilité : N = ennemis autres que la cible que l'impact toucherait maintenant, plafonné à `maxTargets − 1`
  (`CleaveKnockbackKind`, §5.3).

## Contrat observable

- Phase 4, par cible : `Damaged`, puis pour un survivant `KnockedBack(unitId, sourceId, dirX, dirZ, distance, ticks)` et
  `StateChanged(→KNOCKED_BACK)` ; enfin `StateChanged(→RECOVER)` de l'attaquant.
- Les effets des [dons](dwelling.md) viennent entre le `Damaged` de la cible et son `KnockedBack` ; seul l'`Afflicted` du gel le suit.
- Clés YAML : `kind: cleave_knockback`, `heightRange`, `arc`, `maxTargets`, `next`, `knockback` facultatif (`.distance`, `.height`, `.ticks`), `steady` de la cible,
  `utility.perExtraTarget`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Kind | `CleaveKnockbackKind` |
| Mouvement imposé | `KnockbackMotion` |
| Fin de projection | `DecisionSystem` |

## Tests de référence

- Unit/Domain : `CleaveKnockbackKindTest` (`a cleave keeps the maxTargets nearest, the lowest id first on equal edges`,
  `survivors are knocked back away from the attacker, the slain are not`), `AbilitySystemTest` (`a unit knocked back
  earlier in the tick loses its windup without refund`).

## Décisions

- Les cibles se cherchent par `SpatialQuery` (`unitsNear`), comme pour la charge et l'onde de terreur : le choix de capacité
  compte les cibles à chaque décision, et parcourir toutes les unités coûterait trop dans une grande bataille.
