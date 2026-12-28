# Cycle de vie d'une unité

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

Une unité naît au déploiement, ou pendant la bataille dans un [siège](siege.md), choisit une cible et une capacité, s'engage quand la cible est à portée, frappe à
l'impact, se remet, puis meurt et disparaît après son animation. Sans ce cycle, les armées restent immobiles ou se
battent dans un ordre illisible, et le replay diverge.

## Règles

- Toute unité vivante en `IDLE` ou `MOVING` que la peur ne force pas à fuir décide, tous les `DECISION_PERIOD` ticks selon
  `(tick + id)`, ou plus tôt (`DecisionSystem`, engine.md §5.1). Sinon, cible et capacité restent figées ; seules
  la peur et la fin d'une action (§5.4, étape 1) changent alors le comportement.
- Un héros de [siège](siege.md) ne décide pas : son joueur le conduit, et il frappe sans cible, au comportement `ADVANCE` (`DecisionSystem`, §11).
- Cible : l'ennemi vivant perçu de plus petit score, `edge − hystérésis − préférences de tags` ; dans une [demeure](dwelling.md), un ennemi marqué est préféré (§12) ; à égalité, le plus petit id
  (`TargetChoice`, §5.2 ; perception : voir [comportement](behavior.md)).
- Capacité : la plus haute utilité parmi celles prêtes et utilisables contre la cible (la première à égalité) ; sinon
  l'utilisable prête la première, sinon la première de l'unité (`AbilityChoice`, §5.3). Hors `ENGAGE`, aucune capacité.
- L'état dit où en est l'action, le [comportement](behavior.md) ce que l'unité veut (`BehaviorKind`, `World`, §5.1).
- Un état ne change que par un déclencheur, légal depuis certains états seulement ; illégal, c'est une erreur, jamais ignorée
  (`UnitTrigger`, `World`, §5.5).
- Phase 3, une transition au plus par unité et par tick : fin de `RECOVER`/`KNOCKED_BACK`/fuite, sinon décision, sinon
  engagement ; l'intent suit toujours l'état final (`DecisionSystem`, §5.4–5.5). La peur baisse avant tout (voir [terror-wave](terror-wave.md)).
- Engagement : en `MOVING` au comportement `ENGAGE`, cible vivante à `edge ≤ range`, dans la portée en hauteur de la capacité (§5.3), unité hors du milieu d'une échelle, capacité utilisable et recharge à 0 ⇒ `WINDUP`, recharge armée, `yaw` vers la
  cible (conservé si les centres sont confondus) (`DecisionSystem`, §5.5).
- Clip : celui de l'état, posé à l'entrée (`World`, §5.6) ; `RECOVER` garde le clip d'attaque, sauf pour une capacité [`charge`](charge.md), lancée ou non ; un comportement adopté en `MOVING` pose aussitôt le sien (`flee` ou `move`) ; au comportement `ENGAGE`, une unité à portée de sa cible qui attend sa
  recharge joue `idle`, hors de portée `move` ; sur une échelle ou dans l'eau, `climb` ou `swim` le remplace ([traversée](traversal.md)) ; seul un changement de clip le redémarre (`DecisionSystem`, §5.4 étape 4).
- Phase 4 : les recharges des unités vivantes baissent d'abord toutes, puis les impacts ont lieu par id, à
  `stateTicks == windupTicks` ; un attaquant mort ne frappe pas mais passe quand même en `RECOVER` ; une charge lancée passe en `CHARGING` (`AbilitySystem`, §5.5, §6).
- Dégâts : `base × (1 − armure) × Π bonus`, tags dans l'ordre de `UnitTag`, puis l'effet des dons dans une [demeure](dwelling.md), de qui frappe et de qui subit (`strikingFactor`, `sufferingFactor`, puis l'éclair, `leapLightning`, §12) ; une cible déjà morte n'en reçoit plus ; le
  coup qui fait passer `hp` à ≤ 0 nomme le tueur (`Damage`, §7).
- Phase 7, un seul passage par id : `hp ≤ 0` ⇒ `DEAD` (pieds au sol, sur le mur ou dans l'eau ; projection, charge et peur annulées) ; `DEAD` depuis `deathTicks`
  ⇒ retirée (`DeathSystem`, §5.5).
- Une définition dont une capacité a un kind inconnu, les paramètres d'un autre kind, ou des dégâts qui ne vont pas avec son kind, est refusée à la création
  (`AbilitiesMatchAKnownKindRule`).

## Contrat observable

- Phase 1, dans un siège : `UnitSpawned` à chaque arrivée.
- Phase 3 : `StateChanged` (`IDLE↔MOVING`, fin de `RECOVER`/`KNOCKED_BACK` ; la fin d'une fuite n'en émet que si l'unité ne peut plus bouger, §5.4), puis à l'engagement
  `StateChanged(→WINDUP)` et `AttackStarted` (`targetId` nul pour un héros). Avec `debug`, une `DecisionTrace` par décision.
- Phase 4 : événements de l'impact (voir les pages des kinds), puis `StateChanged(→RECOVER)` ou `StateChanged(→CHARGING)`.
- Phase 7 : `StateChanged(→DEAD)` puis `Died(unitId, killerId)`, ou bien `Removed`.
- Trace : champs `state`, `hp`, `targetId`, `animation`, `animationStartTick`, `behavior` des tuples `u` de chaque ligne `tick` ; clés YAML `targeting.preferTags`,
  `abilities[].utility`, `cooldownTicks`, `windupTicks`, `recoverTicks`, `deathTicks`, `armor`, `bonus`.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Transitions | `UnitTrigger`, `World` |
| Système (phase 3) | `DecisionSystem` |
| Choix de capacité | `AbilityChoice` |
| Système (phase 4) | `AbilitySystem` |
| Système (phase 7) | `DeathSystem` |
| Dégâts | `Damage` |
| Résolution des kinds | `AbilityKinds` |
| Règle | `AbilitiesMatchAKnownKindRule` |

## Tests de référence

- Unit/Domain : `UnitTriggerTest` (`the legal transitions…`), `DecisionSystemTest` (`a pikeman prefers a large target`, `the current target keeps its HYSTERESIS
  bonus…`, `an approaching unit waiting in range for its cooldown plays idle…`), `AbilityChoiceTest`, `AbilitySystemTest` (`impacts go by id…`), `DamageTest`, `DeathSystemTest`,
  `AbilitiesMatchAKnownKindRuleTest`.
- Unit/Domain, partie entière : `CombatScenarioTest` (`two footmen in reach trade blows…`).

## Décisions

- Une unité en `MOVING` qui attend sa recharge à portée joue `idle`, pas `move` : sinon l'archer marche sur place
  entre deux tirs. Le critère est la portée de la capacité en attente, pas la vitesse réelle : `ARRIVE_ZONE` fait
  approcher `stopDistance` sans jamais l'atteindre, et la séparation pousse les unités, un clip piloté par la vitesse
  clignoterait.
- L'état et le comportement sont séparés : un état par intention ou par effet demanderait des transitions vers tous les
  autres (ADR 0024).
- `AbilitiesMatchAKnownKindRule` est la quatrième règle d'engine.md §4 : un kind inconnu, ou des paramètres d'un autre
  kind, doivent échouer au chargement, jamais au premier impact.
- Les systèmes émettent un déclencheur au lieu de nommer l'état d'arrivée : les transitions légales tiennent en une table, sans
  bibliothèque ([ADR 0024](../../decisions/0024-comportement-des-unites.md)).
