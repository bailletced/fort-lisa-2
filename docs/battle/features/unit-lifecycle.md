# Cycle de vie d'une unité

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

Une unité naît au déploiement, choisit une cible et une capacité, s'engage quand la cible est à portée, frappe à
l'impact, se remet, puis meurt et disparaît après son animation. Sans ce cycle, les armées restent immobiles ou se
battent dans un ordre illisible, et le replay diverge.

## Règles

- Seules les unités vivantes en `IDLE` ou `APPROACH` décident : tous les `DECISION_PERIOD` ticks selon `(tick + id)`, ou aussitôt que
  leur cible est nulle, morte ou retirée (`DecisionSystem`, engine.md §5.1). En `WINDUP`, `RECOVER`, `KNOCKED_BACK`,
  cible et capacité restent figées.
- Cible : l'ennemi vivant de plus petit score, `edge − hystérésis − préférences de tags` ; à égalité, le plus petit id
  (`DecisionSystem`, §5.2). Perception : toute l'arène.
- Capacité : la plus haute utilité parmi celles prêtes (la première à égalité) ; si toutes rechargent, celle qui sera
  prête la première (`DecisionSystem`, §5.3). Sans cible, aucune capacité.
- Phase 3, une transition au plus par unité et par tick : fin de `RECOVER`/`KNOCKED_BACK`, sinon décision, sinon
  engagement ; l'intent suit toujours l'état final (`DecisionSystem`, §5.4–5.5).
- Engagement : en `APPROACH`, cible vivante à `edge ≤ range` et recharge à 0 ⇒ `WINDUP`, recharge armée, `yaw` vers la
  cible (conservé si les centres sont confondus) (`DecisionSystem`, §5.5).
- Clip : celui de l'état, posé à l'entrée (`World`, §5.6) ; en `APPROACH`, une unité à portée de sa cible qui attend sa
  recharge joue `idle`, hors de portée `move` ; seul un changement de clip le redémarre (`DecisionSystem`, §5.4 étape 4).
- Phase 4 : les recharges des unités vivantes baissent d'abord toutes, puis les impacts ont lieu par id, à
  `stateTicks == windupTicks` ; un attaquant mort ne frappe pas mais passe quand même en `RECOVER` (`AbilitySystem`, §5.5, §6).
- Dégâts : `base × (1 − armure) × Π bonus`, tags dans l'ordre de `UnitTag` ; une cible déjà morte n'en reçoit plus ; le
  coup qui fait passer `hp` à ≤ 0 nomme le tueur (`Damage`, §7).
- Phase 7, un seul passage par id : `hp ≤ 0` ⇒ `DEAD` (pieds au sol, projection annulée) ; `DEAD` depuis `deathTicks`
  ⇒ retirée (`DeathSystem`, §5.5).
- Une définition dont une capacité a un kind inconnu, ou les paramètres d'un autre kind, est refusée à la création
  (`AbilitiesMatchAKnownKindRule`).

## Contrat observable

- Phase 3 : `StateChanged` (`IDLE↔APPROACH`, fin de `RECOVER`/`KNOCKED_BACK`), puis à l'engagement
  `StateChanged(→WINDUP)` et `AttackStarted`. Avec `debug`, une `DecisionTrace` par décision.
- Phase 4 : événements de l'impact (voir les pages des kinds), puis `StateChanged(→RECOVER)`.
- Phase 7 : `StateChanged(→DEAD)` puis `Died(unitId, killerId)`, ou bien `Removed`.
- Trace : champs `state`, `hp`, `targetId`, `animation`, `animationStartTick` des tuples `u` de chaque ligne `tick` ; clés YAML `targeting.preferTags`,
  `abilities[].utility`, `cooldownTicks`, `windupTicks`, `recoverTicks`, `deathTicks`, `armor`, `bonus`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Système (phase 3) | `DecisionSystem` |
| Système (phase 4) | `AbilitySystem` |
| Système (phase 7) | `DeathSystem` |
| Dégâts | `Damage` |
| Résolution des kinds | `AbilityKinds` |
| Règle | `AbilitiesMatchAKnownKindRule` |

## Tests de référence

- Unit/Domain : `DecisionSystemTest` (`a pikeman prefers a large target`, `the current target keeps its HYSTERESIS
  bonus…`, `an approaching unit waiting in range for its cooldown plays idle…`), `AbilityChoiceTest`, `AbilitySystemTest` (`impacts go by id…`), `DamageTest`, `DeathSystemTest`,
  `AbilitiesMatchAKnownKindRuleTest`.
- Unit/Domain, partie entière : `CombatScenarioTest` (`two footmen in reach trade blows…`).

## Décisions

- Une unité en `APPROACH` qui attend sa recharge à portée joue `idle`, pas `move` : sinon l'archer marche sur place
  entre deux tirs. Le critère est la portée de la capacité en attente, pas la vitesse réelle : `ARRIVE_ZONE` fait
  approcher `stopDistance` sans jamais l'atteindre, et la séparation pousse les unités, un clip piloté par la vitesse
  clignoterait.

- Le ciblage parcourt toutes les unités plutôt que `SpatialQuery` : au J1 la perception couvre l'arène entière, une
  requête spatiale n'élaguerait rien.
- `AbilitiesMatchAKnownKindRule` est la quatrième règle d'engine.md §4 : un kind inconnu, ou des paramètres d'un autre
  kind, doivent échouer au chargement, jamais au premier impact.
