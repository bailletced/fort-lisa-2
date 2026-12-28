# Le moteur de simulation (normatif)

Le moteur est le **domaine** du contexte `battle` : module `:battle:domain`, package `fortlisa.battle.domain`. Les types sont dans [contracts.md](contracts.md) et les formats dans [data-formats.md](data-formats.md). Chaque *constante* citée ici a sa valeur dans `fortlisa.battle.domain.tuning.Tuning`. Changer une constante change les goldens.

## 1. Repère

- **Plan :** `x`, `z` en blocs (`Double`). L'arène occupe `[0, sizeX) × [0, sizeZ)` en coordonnées monde.
- **Cases :** la case `(i, j)` couvre `[i, i+1) × [j, j+1)`. Un point appartient à la case `(floor(x), floor(z))`.
- **Hauteur :** le bloc de sol est à `y = floorY`. Les pieds des unités sont à `floorY + 1.0`, plus la hauteur de ce qui les porte, l'altitude d'une unité qui vole et le décalage de projection (§8). Toute `y` publiée est celle des pieds.
- **`yaw` :** en radians, dans `(−π, π]`. `yaw = atan2(dz, dx)` : 0 regarde vers +X, π/2 vers +Z.
  - Minecraft : `mcYaw = toDegrees(yaw) − 90`.
  - Three.js : `mesh.rotation.y = −yaw`.
- **Distance bord à bord** : `edge(A, B) = dist(centres) − rA − rB`. C'est l'unité de toutes les portées.
- **Position valide** pour un rayon r : la case du centre est ouverte à cette unité, et la distance du centre au carré de toute case qui ne l'est pas est ≥ r. Une case est ouverte si elle est praticable pour ce type d'unité (§8, « Grille ») et si son appui convient au sien (§8, « Hauteur »).
- **Vivant :** une unité est vivante si `hp > 0` (`UnitState.alive`). Dès que `hp ≤ 0`, elle est morte pour toutes les règles : ciblage, impacts, décisions, collisions, fin de partie, et ce **même avant** que la phase 7 la passe en `DEAD`.

## 2. Temps, tick, commandes

- Tick fixe de 20 Hz (constante `TICKS_PER_SECOND`), l'index de tick est le seul temps. `speed / 20` = blocs par tick.
- Un nouveau `Match` a `tick = −1` et `phase = DEPLOY`, et ses unités existent déjà (§4).
- `submit` place une commande dans une file pour le tick `tick + 1`. `StartBattle` hors `DEPLOY` est ignorée, sans événement ; les commandes de siège aussi, hors d'un siège (§11).

Ordre de `step()`, immuable (les classes sont listées dans [contracts.md C1b](contracts.md#c1b--noyau-interne-fortlisabattledomaincore)) :

Les phases 2 à 8 ne s'exécutent que si `phase == BATTLE` **après** la phase 1 : elles tournent donc dès le tick où `StartBattle` est appliquée.

| # | Phase | En DEPLOY |
|---|---|---|
| 0 | `world.events` vidée ; `tick += 1` ; `stateTicks += 1` pour chaque unité | oui |
| 1 | Commandes du tick, dans l'ordre de soumission. `StartBattle` fait passer en `BATTLE`, fixe `battleStartTick = tick` et émet `BattleStarted`. Au tick 0, `UnitSpawned` est émis pour chaque unité, par id, **avant** les commandes. À la fin de la phase, en `BATTLE`, `SiegeSystem` (§11). | oui |
| 2 | `SpatialSystem` : reconstruit `world.spatial` | non |
| 3 | `DecisionSystem` (§5) | non |
| 4 | `AbilitySystem` : recharges `−1` (minimum 0) pour chaque unité vivante, par id, puis impacts et charges en cours (§6) | non |
| 5 | `ProjectileSystem` (§6.2), puis `BlazeSystem` (§6.6) | non |
| 6 | `MovementSystem` (§8) | non |
| 7 | `DeathSystem` : unités `hp ≤ 0` et non `DEAD` → `DEAD` (par id) ; retraits (§5.5) | non |
| 8 | `EndSystem` (§9) | non |
| 9 | Hash (§3.4), puis `TickOutput` | oui |

- **Ordre des événements :** par phase ; dans une phase, selon l'ordre de traitement : l'unité qui agit par id croissant (en phase 5, le projectile par id). Pour une même unité : `StateChanged(→WINDUP)` puis `AttackStarted` ; à l'impact, les événements de l'impact (dans l'ordre des cibles, §6.3) puis `StateChanged(→RECOVER)`, ou `StateChanged(→CHARGING)` si une charge part ; à la fin d'une charge, ses derniers coups puis `StateChanged(→RECOVER)`. Phase 7 : un seul passage par id ; une unité émet `StateChanged(→DEAD)` puis `Died`, ou bien `Removed`.
- **Replays :** une commande enregistrée `{tick: t}` est soumise juste avant le `step()` qui produit le tick t.

## 3. Déterminisme

### 3.1 Règle
Mêmes entrées (graine effective, arène, contenu, scénario, commandes, version) ⇒ même hash à chaque tick, sur toute JVM.

### 3.2 API interdites dans `:battle:domain` (liste canonique)

| Interdit | Remplacer par |
|---|---|
| `kotlin.math.*`, `java.lang.Math.*`, `java.lang.StrictMath.*` (en dehors d'`EngineMath`) | `EngineMath` |
| `kotlin.random.*`, `java.util.Random`, `ThreadLocalRandom`, `Math.random` | `world.rng` |
| `java.time.*`, `System.currentTimeMillis`, `System.nanoTime` | l'index de tick |
| `java.io.*`, `java.nio.*`, `kotlin.io.*` (y compris `println`) | — |
| `java.lang.Thread`, `java.util.concurrent.*`, `kotlinx.coroutines.*` | — (tout parallélisme futur fera l'objet d'un ADR) |
| `java.util.HashMap`, `java.util.HashSet`, `hashMapOf`, `hashSetOf` | `mutableMapOf`/`mutableSetOf` (ordre d'insertion), ou des listes triées |
| `net.minestom.*`, `kotlinx.serialization.*`, et tout `fortlisa.*` hors `fortlisa.battle.domain` | — |

**Mise en œuvre** (J0) :
- `detektMain`, avec résolution de types, branché sur `check` :
  - `ForbiddenImport` sur les packages du tableau ;
  - `ForbiddenMethodCall` sur `kotlin.io.println`, `kotlin.io.print`, `java.lang.Math.*`, `java.lang.StrictMath.*` (exclu de `EngineMath.kt`), `java.lang.System.*`, `java.lang.Thread.*`, `java.util.HashMap.<init>`, `java.util.HashSet.<init>`, `kotlin.collections.hashMapOf`, `kotlin.collections.hashSetOf` ;
- un test Konsist textuel qui interdit l'expression régulière `\b(Math|StrictMath|System|Thread)\.|\bprint(ln)?\(|\b(HashMap|HashSet)(<[^>]*>)?\(` dans les sources du domaine, sauf dans `EngineMath.kt`. Le `\b` évite de signaler `EngineMath.` ;
- `ForbiddenApiMetaTest` vérifie trois cas : `import kotlin.math.sqrt`, `Math.sqrt(2.0)` sans import, et `HashMap<Int, Int>()`.

### 3.3 `EngineMath` et `Rng`
- `fortlisa.battle.domain.math.EngineMath` : `PI`, `sqrt`, `sin`, `cos`, `atan2`, `hypot`, `abs`, `min`, `max`, `floor`, `ceil`, `clamp(v, lo, hi)`, `toDegrees`. Tout s'appuie sur `StrictMath`.
- `fortlisa.battle.domain.random.Rng` : xoshiro256**. L'état initial est formé de 4 sorties successives de SplitMix64 sur la graine. Valeurs de contrôle (tests `RngTest`, `HashTest`) : SplitMix64(0) → première sortie `0xe220a8397b1dcdaf` ; FNV-1a 64 d'une entrée vide → `0xcbf29ce484222325`. J0 fige aussi les 3 premiers `nextLong()` de `Rng(0)`, vérifiés contre l'implémentation de référence en C de xoshiro256** (prng.di.unimi.it).
  - `nextDouble() = (nextLong() ushr 11) * 2^-53`.
  - `nextInt(bound) = ((nextLong() ushr 32) * bound ushr 32).toInt()`.
  - Aucun système de J1 n'est obligé de l'utiliser. Son état fait tout de même partie du hash.

### 3.4 Hash d'état
FNV-1a 64 bits (offset `0xcbf29ce484222325`, prime `0x100000001b3`), calculé sur les octets **little-endian** de :

```
tick:Int, phase.ordinal:Int, units.size:Int,
pour chaque unité (par id) :
  id:Int, team.ordinal:Int, x, z, y, yaw, vx, vz, hp : Double(*),
  state.ordinal:Int, stateTicks:Int, targetId:Int(−1), pendingAbility:Int(−1),
  cooldowns[i]:Int (ordre de def.abilities), knockback.elapsed:Int(−1),
  charge.elapsed:Int(−1), fear.ticksRemaining:Int(−1), behavior.ordinal:Int, chosenBehavior.ordinal:Int, attackerId:Int(−1),
  seulement si elle est alertée (§5.2) : 1:Int
projectiles.size:Int,
pour chaque projectile (par id) : id:Int, ownerId:Int, targetId:Int, x, y, z : Double(*), ticksRemaining:Int
rng : 4 × Long
seulement dans un siège (§11) :
  wavesSent:Int, restTicks:Int(−1), order.ordinal:Int(−1), orderPlace.x, orderPlace.z : Double(*) (0 sans ordre), heroes.size:Int,
  pour chaque héros, dans l'ordre d'arrivée : playerId:Int, unitId:Int(−1), respawnTicks:Int, x, z, elevation, yaw : Double(*), strike:Int(−1),
    seulement si une chaîne est en cours : chained:Int, chainTicks:Int
  seulement s'il y a des feux (§6.6) : blazes.size:Int, puis pour chacun, dans l'ordre de lancement : owner.id:Int, ability:Int, x, z, dirX, dirZ, run : Double(*), hitIds.size:Int
seulement dans une demeure (§12) :
  isLightSet:Int(0 ou 1), shards:Int, puis par `hiddenShards` : encore là:Int(0 ou 1),
  pour chaque ruine de la définition : son rang parmi les relevées:Int(−1)
  pour chaque héros : usesHands:Int(0 ou 1), weapon:Int(−1), gifts.size:Int, gifts[i].ordinal:Int, offer.size:Int, offer[i].ordinal:Int
  pour chaque unité (par id) : markedTicks:Int, slowedTicks:Int
```

- (*) Un double est encodé par `toRawBits()`, après normalisation de `−0.0` en `0.0`.
- **Forme texte :** 16 chiffres hexadécimaux en minuscules, valeur non signée, complétée par des zéros à gauche.

La route d'une unité (§8, « Chemin ») n'y est pas : elle découle des états passés. De même, un feu n'y met que le nombre des ennemis déjà touchés, et une projection ne dit pas si elle est un gel.

## 4. Création du match (constructeur de `Match`)

- **Validation** : chaque violation lève `InvalidMatchDefinition(rule, message)`. Une classe de règle = une phrase (`fortlisa.battle.domain.rule`). Les règles sont vérifiées dans cet ordre : `ScenarioUnitsExistRule`, `UnitsDeployInsideTheirZoneRule`, `UnitsStartOnValidPositionsRule`, `AbilitiesMatchAKnownKindRule`, `UnitsAdvanceToOnePlaceRule`, `BehaviorsLeadToAPlaceRule`, `UnitsFlyAboveTheWallsRule`, `LaddersLeanOnAWallRule`, `LaddersLeadToOneHeightRule`, `SiegesDefendOneBannerRule`, `HeroesHaveTwoAbilitiesRule`, `ChainsLeadToAnAbilityOfTheUnitRule`, `OnlyHeroesLaunchBlazesRule`, `DwellingsAreCompleteRule`, `RuinsStayInsideTheBorderRule`, `WeaponsAreAbilitiesOfTheHeroRule`, `RuinsKeepTheWaysOpenRule`. Pour une règle, les unités déployées comprennent les héros, les garnisons et les vagues à venir.
  - `UnitsDeployInsideTheirZoneRule` : chaque position doit être dans `[minX, maxX+1) × [minZ, maxZ+1)` de son équipe, sauf pour les guetteurs d'une demeure (§12) ;
  - `UnitsStartOnValidPositionsRule` : chaque position doit être valide (§1) ;
  - `ScenarioUnitsExistRule` : chaque `unit` doit être dans `unitTypes` ;
  - `AbilitiesMatchAKnownKindRule` : chaque capacité de `unitTypes` a un `kind` connu (§6) et les paramètres de ce kind (`KindParams`), et des dégâts si et seulement si ce kind en inflige ;
  - `UnitsAdvanceToOnePlaceRule` : une unité de `unitTypes` a au plus un `Advance`, un `Lead` ou un `Obey` ;
  - `BehaviorsLeadToAPlaceRule` : le lieu de chaque `Advance` ou `Lead` d'une unité déployée existe dans l'arène (§5.1), et l'unité peut s'y tenir (§1) ;
  - `UnitsFlyAboveTheWallsRule` : une unité déployée qui vole a une `altitude` d'au moins la hauteur du mur le plus haut, bordure comprise ;
  - `LaddersLeanOnAWallRule` : chaque case d'échelle a une case de mur à l'ouest, à l'est, au nord ou au sud ;
  - `LaddersLeadToOneHeightRule` : les murs voisins d'une case d'échelle ont tous la même hauteur ;
  - `SiegesDefendOneBannerRule` : dans un siège, l'armée bleue a exactement une bannière (§11) ;
  - `HeroesHaveTwoAbilitiesRule` : le héros d'un siège a au moins deux capacités, le coup de base puis la compétence (§11) ;
  - `ChainsLeadToAnAbilityOfTheUnitRule` : le `next` d'une capacité est une capacité de la même unité (§11) ;
  - `OnlyHeroesLaunchBlazesRule` : parmi les unités déployées, seul le héros d'un siège a une capacité `blaze` (§6.6) ;
  - `DwellingsAreCompleteRule` : dans une demeure, le foyer et `door` sont des lieux de l'arène, il y a deux autels, et six ruines au plus (§12) ;
  - `RuinsStayInsideTheBorderRule` : les zones des ruines tiennent dans la bordure (§12) ;
  - `WeaponsAreAbilitiesOfTheHeroRule` : chaque arme est une capacité du héros autre que les deux premières (§12) ;
  - `RuinsKeepTheWaysOpenRule` : quelles que soient les ruines relevées, les deux règles des échelles tiennent, et chaque assaillant d'une vague peut toujours aller au foyer (§12).
- **Ids :** à partir de 1 : l'armée rouge, entrée après entrée dans l'ordre du fichier, puis l'armée bleue. Dans une entrée, on suit l'ordre de formation. Les projectiles ont leur propre séquence, qui commence aussi à 1.
- **Formation** d'une entrée (`at = [atX, atZ]`, `n`, `rows = r`, `spacing = s`) :
  - les rangs sont perpendiculaires à la direction de marche ; le rang 0 est le premier rang, face à l'ennemi ;
  - `cols = ceil(n / r)` ; l'unité k (en partant de 0) a `row = k / cols` (division entière) et `col = k % cols` ;
  - `z = atZ + (col − (cols − 1) / 2.0) · s` ;
  - `x = atX + f · ((r − 1) / 2.0 − row) · s`, avec `f = +1` pour le rouge et `−1` pour le bleu.
- **État initial :** `yaw` = 0 (rouge) ou π (bleu) ; `IDLE`, `stateTicks = 0`, `behavior` et `chosenBehavior` à `HOLD`, `hp = def.hp`, recharges à 0, `intent` en `HOLD`, `targetId`, `pendingAbility`, `knockback`, `charge`, `fear`, `attackerId`, `killerId` à `null`, `animation = animations.idle`, `animationStartTick = 0`, `footing`, `elevation` et `y` selon §8, « Hauteur » : sur un mur, `TOP` et la hauteur de ce mur, ailleurs `GROUND` et 0, `vx = vz = 0`.

## 5. IA (stream A : `DecisionSystem`, `DeathSystem`)

### 5.1 Qui décide
L'**état** (`UnitStateKind`) dit où en est l'action ; le **comportement** (`BehaviorKind`) dit ce que l'unité veut ([ADR 0024](decisions/0024-comportement-des-unites.md)). Seule une unité vivante, en `IDLE` ou en `MOVING`, et que la peur ne force pas à fuir (`FLEE`), décide. Elle décide si `(tick + id) % DECISION_PERIOD == 0` (constante, 5), ou plus tôt :

| Comportement en cours | Décide aussi hors cadence |
|---|---|
| `ENGAGE`, `AVOID` | si sa cible est nulle ou morte |
| `HOLD` | au premier tick de la bataille ; et toujours, sans `perception`, sur un sol sans obstacle pour elle et sans unité volante dans la bataille : il n'y a alors plus d'ennemi, ce qui ne dure pas |
| `ADVANCE` | jamais |

**Une décision** parcourt `def.behaviors` dans l'ordre et garde le **premier valide** (`BehaviorChoice`) :

| Entrée | Valide si | Comportement, et cible |
|---|---|---|
| `Engage(condition)` | la condition désigne un ennemi (§5.2) dont un chemin mène à portée (§8, « Chemin ») | `ENGAGE` : attaquer cet ennemi |
| `Avoid(condition)` | la condition désigne un ennemi | `AVOID` : s'éloigner de cet ennemi, sans jamais attaquer |
| `Advance(lieu)` | la distance entre le centre de l'unité et le lieu dépasse `ADVANCE_ARRIVED` (2.0), ou `ADVANCE_AGAIN` (4.0) si `chosenBehavior` ne vaut pas `ADVANCE`, ou l'unité n'est pas sur l'appui du lieu (§8, « Hauteur »), et un chemin y mène | `ADVANCE` : aller à ce lieu, sans cible |
| `Lead(lieu)` | aucun ennemi n'est perçu, un héros vivant est à `LEAD_NEAR` (9.0) au plus ou personne ne joue, le lieu est à plus de `ADVANCE_ARRIVED`, et un chemin y mène | `ADVANCE` : y conduire ceux qui la suivent, sans cible |
| `Obey` | un ordre est donné à l'armée de l'unité (§11), et cet ordre lui donne quelque chose à faire | selon l'ordre : `ADVANCE` ou `ENGAGE` |
| `Hold` | toujours | `HOLD` : rester sur place, sans cible |

Si aucune entrée n'est valide : `HOLD`. Le comportement retenu est écrit dans `chosenBehavior` et `behavior`. Seul `behavior` change quand la peur s'en mêle : il devient `FLEE` si une onde de terreur touche l'unité hors `KNOCKED_BACK` (§6.5), et l'étape 1 du §5.4 le réaligne. Il reste figé en `KNOCKED_BACK` et en `DEAD`, comme `targetId` et `pendingAbility` dès que l'unité ne décide pas.

**Lieux :** `own_base` et `enemy_base` sont les centres des zones de déploiement, vus par l'équipe de l'unité ; les autres sont les `places` de l'arène.

### 5.2 Choix de cible
- **Perception :** une unité remarque un ennemi à `edge ≤ perception.radius` et n'abandonne sa cible qu'à `edge > perception.leash`, si le comportement évalué est déjà `chosenBehavior` : la cible d'un autre comportement doit être à `radius` pour compter. Sans `perception`, ou une fois **alertée**, elle perçoit toute l'arène.
- **Alerte :** quand une unité, sauf un héros, commence une attaque, ou subit des dégâts, elle et ses alliés à `edge ≤ perception.alarm` de la sienne sont alertés, pour de bon. Sans `alarm`, elle n'alerte personne.
- **`ENEMY_PERCEIVED`** désigne, parmi les ennemis vivants perçus, celui que donne la règle ci-dessous. Pour `Engage`, seuls comptent ceux dont un chemin mène à portée.
- **`ATTACKED`** désigne `attackerId`, l'ennemi qui a frappé l'unité (§7). Chaque décision commence par l'oublier (`attackerId = null`) s'il est mort, retiré ou à `edge > perception.leash`.
- **`BANNER`** désigne la bannière ennemie (§11), où qu'elle soit, et rien d'autre.
- **Règle :** le score le plus bas l'emporte ; à égalité, l'id le plus petit.
  ```
  score(e) = edge(self, e) − (e.id == targetId ? HYSTERESIS : 0) − Σ_{tag ∈ e.tags} preferTags[tag]
  ```
  `HYSTERESIS` vaut 2.0.

### 5.3 Choix de capacité (après la cible)
- Une capacité est **utilisable** contre une cible si son kind l'accepte : `charge` exige `edge ≥ minRange` et une ligne droite où l'unité tient (§6.4), les autres kinds rien. Il faut aussi qu'un chemin mène à portée de cette capacité (§8, « Chemin ») : depuis sa rive, une unité n'attend pas avec son épée. Au départ, et à l'impact sauf pour `ranged_shot` (§6.2), la cible est enfin dans la **portée en hauteur** ([ADR 0030](decisions/0030-portee-en-hauteur.md)) : `−heightRange.down ≤ hauteur(cible) − hauteur(unité) ≤ heightRange.up`, où la hauteur vaut élévation + altitude (§8, « Hauteur »). Une unité volante est atteinte comme une autre. Par défaut, `up` et `down` valent `BODY_HEIGHT` pour `melee_strike`, `cleave_knockback` et `charge`, l'infini pour `ranged_shot` et `terror_wave`.
- Pour chaque capacité utilisable dont la recharge est à 0 : `utility = base + perExtraTarget × N`. N est le nombre d'ennemis, autres que la cible, que l'impact toucherait s'il avait lieu maintenant. N vaut 0 pour les kinds sans zone.
- La plus haute utilité l'emporte ; à égalité, la première dans `def.abilities`. S'il n'y en a aucune, on prend, parmi les utilisables, celle dont la recharge restante est la plus courte (à égalité, la première) ; si aucune n'est utilisable, la première de `def.abilities`.
- Pour tout autre comportement que `ENGAGE` : `pendingAbility = null`, et aucune capacité n'est choisie. Pour un kind à zone, N est plafonné à `maxTargets − 1`.
- Si `world.debug` existe, on enregistre une `DecisionTrace`.

### 5.4 Déroulé de la phase 3 pour une unité vivante (par id)
Un héros suit les étapes 0 et 1, puis le §11.

0. **Peur :** si `fear != null`, `fear.ticksRemaining −= 1` ; à 0, `fear = null`.
1. **Transition temporelle :** `RECOVER` avec `stateTicks == recoverTicks`, `KNOCKED_BACK` avec `knockback.elapsed == totalTicks`, ou `MOVING` au comportement `FLEE` avec `fear == null`. Le comportement devient alors `FLEE` si `fear != null`, sinon `chosenBehavior`. Si l'une a lieu, on s'arrête là pour ce tick.
2. **Décision**, si §5.1 l'autorise. Si elle provoque `IDLE↔MOVING`, on s'arrête là.
3. **Engagement :** en `MOVING` au comportement `ENGAGE`, si la cible est vivante, que `edge ≤ range(pendingAbility)`, que cette capacité est utilisable (§5.3) et que sa recharge est à 0, on passe en `WINDUP`.
4. On met à jour l'intent selon l'état final (§5.5) et, en `IDLE` et en `MOVING`, le clip (§5.6). Cette étape s'exécute **toujours**, même après un arrêt anticipé aux étapes 1 ou 2.

**Peut bouger :** `FLEE` et `ADVANCE` toujours ; `ENGAGE` et `AVOID` si la cible est vivante ; `HOLD` jamais.

Il y a donc **au plus une transition par unité et par tick** en phase 3.

### 5.5 Transitions

Un système ne choisit pas l'état d'arrivée : il émet un **déclencheur** (`World.fire`), et `UnitStateKind.on` donne l'état suivant. Un déclencheur absent de cette table pour l'état de l'unité est une erreur.

| De | Déclencheur | Condition | Vers | Effets |
|---|---|---|---|---|
| `IDLE` | `MOVE` | décision autre que `HOLD` | `MOVING` | — |
| `MOVING` | `STAND_DOWN` | décision de `HOLD` | `IDLE` | `targetId = null`, `pendingAbility = null` |
| `MOVING` | `START_ATTACK` | engagement (§5.4 étape 3) | `WINDUP` | `cooldowns[i] = cooldownTicks` ; `yaw` vers la cible ; `AttackStarted` |
| `WINDUP` | `STRIKE`, ou `START_CHARGE` | `stateTicks == windupTicks` (phase 4) | `RECOVER`, ou `CHARGING` si l'impact a lancé une charge (§6.4) | d'abord l'impact (§6), si l'attaquant est vivant ; ensuite le déclencheur, même si l'attaquant est mort |
| `RECOVER` | `MOVE`, sinon `STAND_DOWN` | `stateTicks == recoverTicks` | `MOVING` si l'unité peut bouger (§5.4), sinon `IDLE` | — |
| `CHARGING` | `END_CHARGE` | `charge.elapsed == charge.totalTicks` (phase 4) | `RECOVER` | `charge = null`, après les derniers coups (§6.4) |
| tout état vivant | `KNOCK_BACK` | touché par un knockback (phase 4) | `KNOCKED_BACK` (aussi depuis `KNOCKED_BACK` : il redémarre) | windup ou charge annulés, sans impact ni remboursement de recharge ; `charge = null` |
| `IDLE`, `WINDUP`, `CHARGING`, `RECOVER` | `INTERRUPT` | touché par une onde de terreur (phase 4) | `MOVING` | comportement `FLEE` ; windup ou charge annulés, sans remboursement ; `charge = null` |
| `KNOCKED_BACK` | `MOVE`, sinon `STAND_DOWN` | `elapsed == totalTicks` | `MOVING` si l'unité peut bouger, sinon `IDLE` | `knockback = null` ; comportement `FLEE` si `fear != null`, sinon `chosenBehavior` |
| `MOVING` (`FLEE`) | aucun, ou `STAND_DOWN` | `fear == null` | reste `MOVING` si l'unité peut bouger, sinon `IDLE` | comportement `chosenBehavior` |
| non `DEAD` avec `hp ≤ 0` | `DIE` | phase 7 | `DEAD` | `Died(id, killerId)` ; `knockback`, `charge` et `fear` à `null` ; `y` au sol, sur le mur ou dans l'eau, sous son centre |
| `DEAD` | — | `stateTicks == deathTicks` (phase 7) | retirée de `units` | `Removed` |

**Intent selon l'état :**

| État | Intent |
|---|---|
| `MOVING` (`ENGAGE`) | `APPROACH` vers la position **courante** de la cible, avec `targetRadius = cible.radius` et `stopDistance = preferredRange ?: (range × STOP_FACTOR)` (constante, 0.9) de `pendingAbility` ; `stopDistance = range` si, à portée, la ligne droite ne coûte pas que du sol ; hors de portée, selon la route si elle en suit une (§8, « Chemin ») |
| `IDLE` | `SEPARATE_ONLY` |
| `MOVING` (`FLEE`) | `FLEE` à l'opposé de `fear` : la position courante de la source, ou la dernière connue si elle est morte |
| `MOVING` (`AVOID`) | `FLEE` à l'opposé de la position courante de la cible |
| `MOVING` (`ADVANCE`) | `APPROACH` vers le lieu, avec `targetRadius = 0` et `stopDistance = −radius` : c'est le centre de l'unité qui doit y arriver ; ou selon la route |
| `WINDUP`, `RECOVER`, `KNOCKED_BACK`, `CHARGING`, `DEAD` | `HOLD` |

Au J1, une unité à distance ne recule jamais : pas de *kiting*.

### 5.6 Animations

`World.fire` pose le clip de l'état et son `animationStartTick` ; `World.adopt`, qui change le comportement, pose aussitôt le clip d'une unité déjà en `MOVING`, sauf s'il joue déjà. Pour `ENGAGE` en `MOVING`, l'étape 4 du §5.4 le revoit ensuite à chaque tick : une unité **à portée** de sa cible (`edge ≤ range(pendingAbility)`, la cible dans la portée en hauteur (§5.3), l'unité hors du milieu d'une échelle et, pour une charge, une ligne droite libre) qui n'est pas passée en `WINDUP` attend sa recharge sur place et joue `animations.idle` ; hors de portée, elle joue `animations.move`. Un changement de clip pose `animationStartTick = tick` ; le même clip continue sans redémarrer.

| État | Clip | `animationStartTick` |
|---|---|---|
| `IDLE`, `KNOCKED_BACK` | `animations.idle` | tick de l'entrée |
| `MOVING` (`ENGAGE`) | `animations.idle` à portée de la cible, sinon `animations.move` (revu à l'étape 4 du §5.4) | tick de l'entrée, puis tick de chaque changement de clip |
| `WINDUP` | `abilities[pendingAbility].animation` | tick de l'entrée |
| `CHARGING` | `charge.run` de la capacité, en boucle | tick de l'entrée |
| `MOVING` (`FLEE`, `AVOID`) | `animations.flee`, en boucle | tick où le clip commence |
| `MOVING` (`ADVANCE`) | `animations.move` | tick où le clip commence |
| `RECOVER` | inchangé (le clip d'attaque continue) ; `charge.stop` pour un kind `charge`, même si la course n'a pas eu lieu | inchangé ; tick de l'entrée pour un kind `charge` |
| `DEAD` | `animations.death` | tick de l'entrée |

En `IDLE` et en `MOVING`, `animations.climb` remplace ce clip quand l'unité est entre les deux bouts d'une échelle, et `animations.swim` quand elle est dans l'eau, si l'unité a ce clip. L'étape 4 du §5.4 le revoit à chaque tick, d'après la place prise au tick précédent.

## 6. Kinds de capacité (stream A, `fortlisa.battle.domain.combat.kinds`)

Une classe par kind : `MeleeStrikeKind`, `RangedShotKind`, `CleaveKnockbackKind`, `ChargeKind`, `TerrorWaveKind`, `BlazeKind`. En phase 4, les unités sont traitées par id.

Ces règles valent pour tous les kinds :
- l'impact a lieu en phase 4, quand `stateTicks == windupTicks` ;
- si l'attaquant n'est plus vivant, il n'y a pas d'impact ;
- chaque ennemi touché, et pas seulement la cible, est dans la portée en hauteur (§5.3), sauf pour un tir déjà parti ;
- un projectile déjà lancé continue même si son tireur meurt.

### 6.1 `melee_strike`
Si la cible est vivante et que `edge ≤ range + MELEE_TOLERANCE` (constante, 0.5), on applique les dégâts (§7). Sinon, l'attaque manque, sans événement.

### 6.2 `ranged_shot`
- **À l'impact**, si la cible est vivante : projectile créé en `(x, y + SHOT_HEIGHT, z)` (constante, 1.2), avec `ticksRemaining = max(1, ceil(edge / projectileSpeed × 20))`, et émission de `ProjectileLaunched`.
- **En phase 5**, pour chaque projectile par id :
  - si la cible n'est plus vivante : on le retire et on émet `ProjectileExpired` ;
  - sinon, il avance de la fraction `1 / ticksRemaining` vers `(cible.x, cible.y + HIT_HEIGHT, cible.z)` (constante, 1.0), puis `ticksRemaining −= 1` ;
  - à 0 : on applique les dégâts, avec `sourceId = ownerId`, puis on le retire.

### 6.3 `cleave_knockback`
- **Direction de frappe :** vers la cible principale si elle est vivante, sinon selon le `yaw`. Si la cible principale vivante est sur le centre de l'attaquant, la direction suit aussi le `yaw`.
- **Cibles :** ennemis vivants tels que `edge ≤ range` et dont l'angle avec la direction de frappe est ≤ `arcDegrees / 2`. L'angle vaut `abs(atan2(cross, dot))` entre la direction de frappe et `cible − attaquant` ; si les centres sont confondus, la cible est dans l'arc. On les trie par `edge`, puis par id, et on garde les `maxTargets` premiers. Pas de tir ami.
- **Pour chaque cible, dans cet ordre :**
  - dégâts (§7) ;
  - si elle reste vivante, et que la capacité a un `knockback` : `knockback = KnockbackMotion(dir, perTick = distance / ticks, height, ticks, elapsed = 0)`, avec `dir = normalize(cible − attaquant)`, ou la direction de frappe si les centres sont confondus ; puis `charge = null`, émission de `KnockedBack`, puis `fire(KNOCK_BACK)`. Sinon, rien de plus. Une unité **inébranlable** (`steady`) n'est jamais projetée, et son attaque continue.

### 6.4 `charge`
- **À l'impact**, si la cible est vivante et que les centres sont distincts : `charge = ChargeMotion(dir, perTick = charge.speed / 20, totalTicks = ceil((dist + overrun) / perTick), elapsed = 0)`, avec `dir = normalize(cible − attaquant)`, `yaw` selon `dir`, puis `CHARGING`. Sinon, `RECOVER`. Aucun dégât à ce tick.
- **À chaque phase 4 suivante**, tant que l'unité est vivante, pour chaque ennemi vivant par id : s'il n'a pas encore été touché par cette charge, que `edge ≤ CHARGE_REACH` (constante, 0.3) et qu'il n'est pas derrière (`dot(ennemi − attaquant, dir) ≥ 0`), il subit les dégâts (§7), puis, s'il reste vivant, le knockback du §6.3, `dir` servant de direction de frappe. Ensuite, si `elapsed == totalTicks` : `charge = null` et `RECOVER`.
- La direction ne change pas pendant la course : une cible qui s'écarte évite la charge.

### 6.5 `terror_wave`
- **À l'impact**, pour chaque ennemi vivant, sauf un héros ou une bannière (§11), tel que `edge ≤ range`, par id : `fear = Fear(source, position de la source, ticksRemaining = fearTicks)`, émission de `Frightened`, puis, sauf en `KNOCKED_BACK` (l'unité atterrit d'abord, §5.5), comportement `FLEE` et, si elle n'est pas déjà en `MOVING`, `fire(INTERRUPT)`. Une unité qui fuit déjà voit seulement sa peur renouvelée. Tout autour de l'attaquant, sans arc ni plafond.
- Ce kind n'inflige aucun dégât. Une unité en fuite ne décide ni n'attaque ; ses recharges continuent.

### 6.6 `blaze`
- **À l'impact**, un feu part du centre de l'attaquant, droit devant son regard. Seul un héros en lance.
- **En phase 5**, après les projectiles (`BlazeSystem`), dans l'ordre de lancement : il avance de `blaze.speed / 20`, et s'éteint au bout de `range` ou quand l'unité qui l'a lancé ne pourrait plus aller tout droit sur l'appui d'où il est parti (un mur l'arrête, même mince) ; son dernier pas est raccourci d'autant, par pas de `BLAZE_CONTACT = 0.1`, et frappe encore. Chaque ennemi vivant que son front, large de `blaze.width`, a franchi pendant ce tick subit une seule fois les dégâts (§7) puis, s'il vit, le knockback du §6.3, mais toujours dans la direction du feu. Une unité à `BODY_HEIGHT` ou plus au-dessus ou au-dessous de cet appui n'est pas touchée.
- `SiegeView.blazes` donne le front de chaque feu. Aucun événement : ses effets émettent les leurs.

## 7. Dégâts

- `dmg = base × (1 − (armor[type] ?: 0)) × Π_{tag ∈ cible.tags} (bonus[tag] ?: 1)`. Les tags sont parcourus dans l'ordre de déclaration de `UnitTag`, ici et pour la somme du §5.2. PV en `Double`, sans arrondi.
- On applique `hp −= dmg`, puis on émet `Damaged(sourceId, targetId, dmg, type, hpAfter)`.
- Si `hp` passe de > 0 à ≤ 0 : `killerId = sourceId`.
- Si `attackerId` est `null`, ou désigne une unité morte, retirée ou hors de `perception.leash` : `attackerId = sourceId`. Le premier agresseur est donc gardé tant qu'il reste valable ; autrement, sous plusieurs coups, l'unité changerait sans cesse d'adversaire.
- Une cible déjà morte (`hp ≤ 0`) ne reçoit plus de dégâts.

## 8. Déplacements (stream B : `SpatialSystem`, `MovementSystem`, `fortlisa.battle.domain.nav`)

Convention : `normalize((0, 0)) = (0, 0)`. Constantes : `SEP_MARGIN = 0.3`, `SEP_WEIGHT = 0.5`, `ARRIVE_ZONE = 1.0`, `COLLISION_ITERATIONS = 2`.

Au début de la phase 6, on photographie les positions de toutes les unités. Les étapes 1 à 3 lisent cette photo, et les élévations du début de la phase ; l'étape 4 intègre ensuite les unités l'une après l'autre.

Dans les étapes 1 à 3, `speed` est divisée par le coût du terrain sous le centre de l'unité (« Grille »).

**Pour chaque unité vivante, par id :**
0. **Si `knockback != null`** : on saute les étapes 1 à 4, on pose `vx = vz = 0` sans toucher au `yaw`, et on applique seulement l'étape 5. Sinon, **si `charge != null`** : seulement l'étape 6.
1. **Vitesse désirée :**
   - `HOLD` : 0, sans séparation ;
   - `SEPARATE_ONLY` : 0, plus la séparation ;
   - `FLEE` : `normalize(centre − source) × speed/20`, plus la séparation ;
   - `APPROACH` : `d = dist − r − targetRadius` ; `v = min((speed/20) × clamp((d − stopDistance) / ARRIVE_ZONE, 0, 1), dist)`, pour ne jamais dépasser le centre visé ; vitesse = `normalize(cible − centre) × v`, plus la séparation.
2. **Séparation :** en sommant les alliés par id croissant, pour chaque allié vivant qui la pousse (« Hauteur ») tel que `dist < r + rA + SEP_MARGIN`, on ajoute `normalize(p − pA) × (1 − dist / (r + rA + SEP_MARGIN))`. Si les centres sont confondus : `(+1, 0)` pour l'id le plus grand, `(−1, 0)` pour l'autre. La somme est multipliée par `SEP_WEIGHT × speed/20`. Une bannière (§11) n'en reçoit aucune.
3. **Plafond :** `|vel| ≤ speed/20`. On stocke `vx`, `vz`. Le `yaw` : une unité d'intent `APPROACH` **à portée** de sa cible (§5.6) regarde cette cible, où que la séparation la pousse (centres confondus : `yaw` inchangé) ; un héros regarde où regarde son joueur ; pour les autres, si `|vel| > YAW_EPSILON` (constante, 1e-6) : `yaw = atan2(vz, vx)`. Si `world.debug` existe, on enregistre une `SteeringTrace` (`desired` = vitesse de l'étape 1 avant séparation et plafond ; `separation` = somme pondérée de l'étape 2).
4. **Intégration :** on tente `p + vel`. Si la position n'est pas valide, on essaie `(x + vx, z)`, puis `(x, z + vz)`, puis on reste sur place.
5. **Knockback actif :** on tente `p + dir × perTick` (même repli), puis `elapsed += 1`, et `y` gagne `4·height·t·(1 − t)`, avec `t = elapsed / totalTicks` (« Hauteur »).
6. **Charge active :** `vx, vz = dir × perTick`, sans séparation ni plafond, `yaw` inchangé. Si `p + vel` est valide, on y va et `elapsed += 1` ; sinon la charge s'arrête là : `elapsed = totalTicks`.

**Collisions,** `COLLISION_ITERATIONS` fois :
- on photographie les positions ;
- sur cette photo, on trouve les paires (i < j, par id) d'unités vivantes qui se poussent (« Hauteur ») et se chevauchent (`dist < ri + rj`) ;
- pour chaque paire, dans l'ordre lexicographique (i, j), avec `o = ri + rj − dist`, `mi = ri²`, `mj = rj²`, on accumule `−o·mj/(mi+mj)` pour i et `+o·mi/(mi+mj)` pour j, le long de l'axe i→j. Si les centres sont confondus, l'axe est +X ; face à une bannière (§11), l'autre unité fait tout le chemin ;
- on applique ensuite la somme accumulée de chaque unité, par id, avec le repli de l'étape 4.
- Le résultat doit être identique, bit pour bit (`toRawBits`), à un parcours exhaustif des paires dans cet ordre. B peut construire son propre index en phase 6, tant que l'ordre d'accumulation est respecté.

**Grille** (`NavGrid`, une par `UnitDef.crossings`, fournie par `Navigation`) : sont non praticables la couronne `i ∈ {0, sizeX−1}` ou `j ∈ {0, sizeZ−1}`, les tours, et les terrains absents de `UnitDef.crossings` : c'est `traversal` pour une unité au sol. Un mur est praticable, au coût du sol, si `traversal` contient `ladder`. Le terrain d'une case est celui de la dernière zone d'`ArenaDef.terrain` qui la contient, sinon `GROUND`. `NavCell(walkable, floorY: Double, cost: Int, footing: Footing, isDeep: Boolean)` : `cost` vaut 10 au sol, sinon dix fois la valeur de `crossings`, arrondie.

**Vol** ([ADR 0028](decisions/0028-unites-volantes.md)) : une unité d'`altitude > 0` vole. Sa grille ouvre les murs, l'eau et les échelles au coût du sol ; seules les tours et la couronne l'arrêtent, et elle cherche son chemin comme les autres. Une tour dépasse le mur le plus haut de `TOWER_RISE = 8` blocs, qui est aussi l'altitude maximale. Une unité volante n'est à la même hauteur que d'une autre : la séparation, les collisions et la priorité ne jouent pas entre elle et une unité au sol. La portée en hauteur dit qui l'atteint (§5.3).

**Hauteur** ([ADR 0029](decisions/0029-hauteur-echelles-et-nage.md)). Constantes : `BODY_HEIGHT = 1.8`, `SWIM_DEPTH = 1.2`.
- **Appui** (`Footing`) d'une case : `GROUND`, `TOP` (le dessus d'un mur, pour qui grimpe) ou `LADDER`. `TOP` et `LADDER` portent la hauteur de leur mur : `TerrainZone.height`, sinon `borderHeight`. Celui d'une unité est le même que sa case ; sur une échelle, c'est `GROUND` au pied, `TOP` en haut, `LADDER` entre les deux. Une unité déployée sur une échelle est à son pied. Une case convient à une unité si elle a le même appui, à la même hauteur, ou si c'est une échelle vers cette hauteur ; au sol, toutes les échelles conviennent. Pour une unité volante, tout est `GROUND`.
- **Élévation** d'une unité : 0 au pied, la hauteur du mur en haut. Une unité qui suit une route dont la prochaine case est une échelle va vers l'appui de la case suivante : dès qu'elle est dans cette case, et sa position valide pour l'appui `LADDER`, l'élévation change à chaque tick d'au plus `speed / 20 / coût de l'échelle`. En phase 6, une fois les étapes 1 à 6 faites pour toutes les unités, avant les collisions. Une unité entre les deux qui ne suit plus de route redescend ; elle n'attaque pas.
- **`y`**, après les collisions : `floorY` de la case + 1 + altitude + élévation si la case est une échelle + projection (étape 5). `floorY` de la case vaut celui de l'arène, plus la hauteur du mur pour `TOP`, moins `SWIM_DEPTH` dans l'eau, sauf en vol.
- **À la même hauteur :** deux unités au sol dont les élévations diffèrent de moins de `BODY_HEIGHT`, ou deux unités volantes.
- **Orientation :** entre les deux bouts de son échelle, une unité qui grimpe ou descend regarde le premier mur voisin, dans l'ordre −X, +X, −Z, +Z.
- **Se poussent** (séparation, collisions) : deux unités à la même hauteur, sauf deux alliés dont l'un est sur la case d'une échelle (la case prise à la fin du tick précédent) et l'un est en route (`MOVING`, sauf s'il attend à portée de sa cible), ou dont l'un est un héros, ou dont l'un cède à l'autre le passage (« Priorité ») vers une échelle, à `LADDER_MOUTH` (1.5) au plus de sa prochaine case : ils se laissent passer, sinon celui qui attend dans l'embouchure de l'échelle bloquerait celui qui a la priorité.
- Perception et distances restent mesurées à plat.
- `footing` et `elevation` ne sont pas dans le hash : `y`, qui y est, en découle.

**Chemin** (`UnitPaths`, [ADR 0025](decisions/0025-terrain-et-chemins.md)). Constantes : `LINE_STEP = 0.25`, `CELL_REACHED = 0.3`, `ROUTE_DRIFT = 0.125`, `ROUTE_DRIFT_MIN = 1.5`.
- **Graphe :** les cases dont le centre est une position valide, avec 0,01 bloc de marge. On passe d'une case à ses 8 voisines, pour un coût de `longueur × (coût a + coût b) / 2`. Un pas en diagonale exige que les deux cases qu'il frôle soient dans le graphe, voisines des deux autres, et ne coûtent pas plus que cette moyenne ; entre deux échelles, ce doit être des échelles. Une case d'appui `GROUND` et une d'appui `TOP` ne sont jamais voisines, ni deux cases `TOP` ou `LADDER` de hauteurs différentes. Passer d'une échelle à un `TOP`, ou l'inverse, coûte en plus `hauteur du mur × coût de l'échelle`. Les cases reliées forment une **région**.
- **Case de départ :** celle de l'unité ; si elle n'est pas dans le graphe, la plus proche de ses 8 voisines. S'il n'y en a pas, aucun chemin.
- **But :** être à la **distance d'arrivée** de (x, z), entre centres, à une hauteur voulue (`GROUND` ou `TOP`, jamais au milieu d'une échelle) : celle du lieu ; pour un ennemi, une hauteur d'où la capacité porte (§5.3). Un ennemi sur une échelle est attendu en haut si on ne l'atteint pas du sol, ou de l'air pour une unité volante, ou si l'unité est elle aussi sur une échelle, pour ne pas se suivre sans fin. Sans limite de hauteur, tout appui convient. La distance d'arrivée est `ADVANCE_ARRIVED` pour un lieu ; pour un ennemi, la portée d'une capacité (0 pour une charge) plus les deux rayons ; il suffit qu'un chemin existe pour l'une d'elles. La **case but** est celle de (x, z), sinon la plus proche dont le centre est à cette distance, dans la région de la case de départ. Un chemin mène au but si elle existe, ou si l'unité est déjà à la distance d'arrivée. Une fois la capacité choisie, la route vise la portée de `pendingAbility` (0 pour une charge).
- **Calcul**, à chaque décision `ENGAGE` ou `ADVANCE` : si la ligne droite ne coûte que du sol, l'unité va tout droit. Sinon elle garde sa route si la prochaine case est encore en ligne droite et si sa dernière case dépasse la distance d'arrivée (ou celle de la case but, si elle est plus loin) d'au plus `max(ROUTE_DRIFT_MIN, ROUTE_DRIFT × distance restante)`. Sinon, A\* jusqu'à la case but ou, avant elle, la première case à la distance d'arrivée : un archer fait deux pas vers la rive plutôt qu'un détour. La case but termine alors la route si elle est en ligne droite, pour trouver place à côté d'un allié déjà posté ; à coût égal, la case de plus petit index d'abord. On ne garde que la case de départ et celles où la route tourne. Enfin, une case est sautée tant qu'aller droit à la suivante ne coûte pas plus.
- **Ligne droite :** lue tous les `LINE_STEP`. Son coût est celui du terrain le plus cher sous le corps, et pas seulement sous le centre : une route ne frôle pas l'eau qu'elle évite. Elle ne monte ni ne descend. Elle est coupée là où l'unité ne tient pas, et là où elle tient sans avoir de case de départ : elle y resterait.
- **Suivi**, à chaque tick, sauf pour une unité à portée de sa cible (§5.6) : `APPROACH` vers le centre de la prochaine case, sans ralentir. Une case est passée à `max(CELL_REACHED, speed/20)` de son centre, si la suivante est en ligne droite : tourner plus tôt plaquerait l'unité contre l'angle du mur.
- **Priorité :** si un allié à la même hauteur, à `SEP_MARGIN` au plus, bord à bord, qui suit sa route (`MOVING`, hors `FLEE`, hors de portée de sa cible), est plus près de la même case (à égalité, d'id plus petit), l'unité attend en `SEPARATE_ONLY`, sauf si elle est déjà sur l'échelle ou si c'est un héros. Sans cela, deux unités se bloquent au pied d'une échelle.
- La route n'est pas dans le hash : elle découle des états passés. Un écart de route ne se voit donc qu'aux positions, parfois plusieurs ticks plus tard.

## 9. Fin de partie (`EndSystem`, phase 8, écrit par J0)

- Dans un siège, sans bannière vivante : `winner` = les rouges, `reason = OBJECTIVE` ; et tant qu'une vague doit venir, les rouges ne sont pas éliminés (§11).
- Sinon, une équipe sans unité vivante : `winner` = l'autre équipe (`null` si les deux sont vides), `reason = ELIMINATION`.
- Sinon, si `tick − battleStartTick == maxTicks − 1` : `winner = null`, `reason = TIMEOUT`. Les ticks passés en DEPLOY ne comptent pas.
- Dans tous les cas : `world.phase = ENDED`, `MatchEnded`, `world.result = MatchResult(winner, tick, reason)`. `Match.result` relaie `world.result`.

## 10. Performance

Les seuils sont fixés dans l'[ADR 0013](decisions/0013-cible-100v100.md).

## 11. Siège

Un scénario qui porte un `siege` ([ADR 0031](decisions/0031-siege-heros-et-ordres.md)) oppose les bleus, qui défendent leur bannière, aux rouges, qui arrivent par vagues. Sans lui, rien de ce paragraphe ne joue et le hash est inchangé. Constantes : `HERO_JUMP = 1.5`, `HERO_NEAR = 2.0`, `HERO_STILL = 0.05`, `HERO_STRIKE_WAIT = 6`, `CHAIN_TICKS = 14`, `ORDER_ARRIVED = 5.0`, `ORDER_AGAIN = 8.0`.

**`SiegeSystem`**, à la fin de la phase 1, dans cet ordre :
1. **Héros**, dans l'ordre d'arrivée des joueurs : celui qui n'a pas d'unité apparaît à `hero.at` ; celui qui vient de tomber attend `respawnTicks`, puis réapparaît. C'est chaque fois une unité neuve, d'id neuf.
2. **Ordre `RALLY`** : son lieu devient le centre du héros qui l'a donné ; il ne bouge plus tant que ce héros est tombé.
3. **Vague suivante**, s'il en reste une et qu'aucun rouge n'est vivant : le repos `restTicks` de cette vague commence, et les héros vivants retrouvent tous leurs points de vie ; à 0, elle se déploie comme une armée (§4). Le premier repos part du début de la bataille, ou de la mort des rouges présents au départ.

Toute unité arrivée ainsi émet `UnitSpawned`. Les ids continuent la séquence du §4 et ne resservent jamais.

**Commandes** (phase 1), ignorées sans événement si elles ne sont pas applicables :

| Commande | Effet |
|---|---|
| `JoinSiege` | le joueur aura un héros ; sans effet s'il en a déjà un, avant la bataille comme pendant |
| `LeaveSiege` | son héros meurt et ne revient pas |
| `MoveHero(x, z, elevation, yaw)` | où il se tient et où il regarde. Le regard est toujours pris. Le lieu ne l'est que dans l'arène et à `HERO_JUMP` au plus au-dessus de l'appui de la case ; sur un mur, à `HERO_JUMP` au plus au-dessous aussi. Un `yaw` hors de [−π, π] ou un nombre non fini annule tout |
| `HeroStrike(ability)` | demande son coup de base (0) ou sa compétence (1), les deux premières capacités de l'unité, si la recharge ne dépasse pas `HERO_STRIKE_WAIT` ; tout autre indice est ignoré. La compétence remplace un coup de base en attente, jamais l'inverse |
| `OrderArmy(order)` | donne un ordre à toute l'armée ; le dernier l'emporte, quel qu'en soit l'auteur |

Les trois dernières exigent un héros vivant.

**Héros :** une unité comme une autre, mais son joueur décide à sa place, à chaque tick, après les étapes 0 et 1 du §5.4.
- **Coup :** en `MOVING` et hors d'une échelle, la capacité demandée part dès qu'elle est prête. `AttackStarted` n'a pas de cible : l'arc s'ouvre devant le regard, qui peut tourner jusqu'à l'impact.
- **Chaîne :** une capacité qui a un `next` fait de celle-ci le prochain coup de base, tant que le joueur le demande dans les `CHAIN_TICKS` qui suivent la fin du coup ; ensuite la chaîne repart du début. Le dernier coup d'une chaîne n'a pas de `next`.
- **Déplacement :** comportement `ADVANCE`, à sa vitesse et sans ralentir à l'arrivée, même en `WINDUP` et en `RECOVER` ; seul un recul l'arrête. Tout droit à moins de `HERO_NEAR` du lieu voulu et sur le même appui, sinon par le chemin que prendrait toute unité (§8). Sur l'échelle de son joueur, il vise le centre de la case, seul endroit où il tient, et monte ou descend selon l'élévation de celui-ci ; il reste en haut si le joueur y est. À moins de `HERO_STILL` du lieu voulu, il joue son clip d'attente.
- Il traverse ses alliés, ne leur cède jamais le passage, et ne connaît pas la peur. Les ennemis l'arrêtent et l'attaquent comme les autres.

**Bannière :** une unité du type `banner`, chez les bleus. Ni la foule, ni un recul, ni la peur ne la déplacent ; seul son propre comportement le peut (`Lead`, §12).

**Ordres :** une unité bleue qui a `obey` dans sa liste (§5.1) le suit, à la priorité que lui donne cette liste.

| Ordre | Lieu | L'unité |
|---|---|---|
| `RALLY` | le héros, où qu'il aille | y va sans combattre en chemin |
| `STAND` | là où était le héros | y va sans combattre en chemin |
| `ASSAULT` | la base ennemie | attaque qui elle perçoit, sinon y va |

Arrivée à `ORDER_ARRIVED` du lieu, l'unité a obéi : la suite de sa liste reprend, et elle ne repart qu'au-delà de `ORDER_AGAIN`. Un lieu où ne mène aucun chemin est ignoré.

## 12. Demeure

Un siège qui porte une `dwelling` ([ADR 0032](decisions/0032-demeure-lumiere-ruines-et-dons.md)) commence par une escorte : la **lumière**, sa bannière (§11), doit atteindre le **foyer** avant le premier assaut. Tout le §11 s'applique, sauf ce qui suit. Constantes : `LEAD_NEAR = 9.0`, `HAND_REACH = 2.5`, `LIGHT_MENDING = 0.25`, `COURAGE_ARMOR = 0.5`, `COURAGE_DAMAGE = 1.5`, `COURAGE_PUSH = 2.0`, `BLAZE_FAN = 0.45`, `MARK_TICKS = 120`, `MARK_DAMAGE = 1.5`, `MARK_PREFERENCE = 8.0`, `LIGHTNING_REACH = 4.0`, `LIGHTNING_DAMAGE = 0.4`, `SLOW_TICKS = 80`, `SLOW_FACTOR = 0.4`, `FREEZE_TICKS = 36`, `PATIENCE_MENDING = 0.5`.

**Lumière.** Personne ne la porte. Elle mène les héros au foyer par son comportement `Lead` (§5.1) : elle attend qui s'éloigne, et s'arrête tant qu'elle perçoit un ennemi. Les ennemis peuvent l'attaquer à tout moment. À `ADVANCE_ARRIVED` du foyer, elle s'y pose, pour de bon : la garnison (`garrison`) arrive, l'équipe reçoit `shards` éclats, deux dons sont offerts, et le premier repos commence.

**Mains.** `Interact` fait faire au héros, à la fin de la phase 1, la première de ces actions qui est à sa portée : à `HAND_REACH` au plus de son centre, et à `HAND_REACH` au plus en élévation. Une action possible émet `Interacted(unitId, action, subject)`.

| Ordre | Action | Quand | Effet |
|---|---|---|---|
| 1 | `CHOOSE_GIFT` | un don lui est offert sur cet autel | il reçoit ce don, l'offre disparaît |
| 2 | `TAKE_SHARD` | un éclat est là | un éclat de plus pour l'équipe |
| 3 | `TAKE_WEAPON` | une arme est là, il ne l'a pas en main | elle remplace son coup de base ; elle reste là pour les autres |
| 4 | `RAISE_RUIN` | une ruine pas encore relevée | coûte un éclat ; voir plus bas |

`HeroView.atHand` donne cette action pour l'état de fin de tick, et `isReady` dit si elle réussirait : seule `RAISE_RUIN` peut échouer, sans éclat, ou si un vivant se tient sur une case qui va se fermer pour lui (une échelle ferme la sienne à qui ne grimpe pas ; qui se tient sur un mur ou une échelle perd son appui ; seule une tour gêne qui vole).

**Ruine relevée** : ses zones de terrain s'ajoutent à la fin de celles de l'arène, la navigation est reconstruite, toutes les unités oublient leur chemin et en cherchent un autre à leur prochaine décision ; puis sa garnison arrive. Le foyer doit rester accessible aux vagues quelles que soient les ruines relevées (`RuinsKeepTheWaysOpenRule`). Les positions d'une garnison ne sont vérifiées que sur l'arène du départ : ne pas les placer là où une ruine construit au sol.

**Assauts** : seuls les rouges arrivés par une vague comptent, pour le repos comme pour la victoire ; ceux du départ (`armies.red`, puis `lurkers`, que rien n'oblige à être dans la zone rouge) sont des guetteurs. Une vague battue qu'une autre suit rend à la lumière `LIGHT_MENDING` de ses points de vie.

**Offre** : quand la lumière se pose, puis après chaque vague battue qu'une autre suit, **deux dons** sont offerts à chaque héros, parmi ceux qu'il n'a pas, tirés de `world.rng`, tant qu'il en reste deux ; le repos n'avance pas tant qu'une offre attend. L'offre `k` est sur l'autel `k`.

**Dons** : un héros a les siens ; chaque soldat a ceux de tous les héros ; la lumière n'en a aucun. Ils valent pour tous les coups de qui les a.

| Don | Qui l'a | Qui il touche | Dernier coup d'une chaîne | Compétence `blaze` |
|---|---|---|---|---|
| `COURAGE` | subit `COURAGE_ARMOR` ×, inflige `COURAGE_DAMAGE` × | recule de `COURAGE_PUSH` × la distance | lance aussi un feu | trois feux, à `BLAZE_FAN` radians l'un de l'autre ; chacun frappe de son côté, donc jusqu'à trois fois qui est tout près |
| `JUSTICE` | — | est marqué `MARK_TICKS` : il subit `MARK_DAMAGE` × tous les dégâts, et ses ennemis le préfèrent de `MARK_PREFERENCE` (§5.2) ; l'éclair saute de lui à chaque ennemi à `LIGHTNING_REACH`, pour `LIGHTNING_DAMAGE` × le coup, `COURAGE_DAMAGE` compris | — | — |
| `PATIENCE` | la lumière posée regagne `PATIENCE_MENDING` point de vie par tick et par héros qui l'a | est ralenti `SLOW_TICKS` : sa vitesse est multipliée par `SLOW_FACTOR` | gèle `FREEZE_TICKS` : le recul dure ce temps, sans hauteur ; une unité inébranlable ne gèle pas ; une unité gelée n'est ni projetée ni gelée plus longtemps avant son dégel | gèle de même |

Une affliction émet `Afflicted(unitId, sourceId, affliction, ticks)` : `MARKED` et `SLOWED` après le `Damaged`, renouvelées par un nouveau coup ; `SHOCKED`, avant les dégâts de l'éclair, sans durée (`ticks` = 0), où `sourceId` est l'ennemi d'où il saute ; `FROZEN` avec le `KnockedBack`. Les compteurs baissent à l'étape 0 du §5.4.

**Ordre en fin de phase 1** : retour des héros, mains des héros dans l'ordre d'arrivée, lumière, ordre `RALLY`, vague.
