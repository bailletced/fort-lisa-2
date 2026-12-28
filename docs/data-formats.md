# Formats de données (normatif)

```
data/
  units/       footman.yaml  archer.yaml  pikeman.yaml  troll.yaml  dread_rider.yaml
               raider.yaml  villager.yaml  hermit.yaml
               scout.yaml  outrider.yaml  fisher.yaml  harpy.yaml  crow.yaml  sentinel.yaml
               banner.yaml  champion.yaml  guard.yaml  warden.yaml  marauder.yaml
  arenas/      flat-small.yaml  flat-large.yaml  village.yaml  crossing.yaml  stronghold.yaml
               castle.yaml  highlands.yaml  last-keep.yaml  first-dwelling.yaml
  scenarios/   mirror-10v10.yaml  pikemen-vs-troll.yaml  archers-vs-troll.yaml
               mixed-20v20.yaml  stress-100v100.yaml  dread-rider-vs-army.yaml
               temperaments.yaml  crossings.yaml  assault.yaml  exodus.yaml
               siege.yaml  stress-highlands.yaml  last-keep.yaml  first-dwelling.yaml
  goldens/     <scenario-id>.replay.json    (un par scénario)
assets/
  models/      <model>.bbmodel
```

## Règles communes

- Le YAML est chargé par `:battle:infra-content` (`fortlisa.battle.infra.content`, kotlinx.serialization + kaml) en **mode strict**. Les cas suivants sont des erreurs de chargement, avec le fichier et la clé en cause :
  - une clé inconnue ;
  - une clé requise absente ;
  - un type incorrect ;
  - une valeur hors bornes ;
  - une référence cassée (unité, arène) ;
  - un tag ou un type de dégâts hors de l'ensemble fermé.
- Les fichiers sont en UTF-8, avec des fins de ligne LF imposées par `.gitattributes`.
- Le nom du fichier doit être égal à `id` + `.yaml`.
- **Racine des données :** l'option `--data <dir>` du CLI, et la propriété `fortlisa.data` du serveur. Par défaut, `data` relatif au répertoire courant. `./gradlew :apps:cli:run`, `:apps:server:run` et la tâche `test` de `:apps:cli` et de `:battle:infra-content` s'exécutent avec `workingDir = rootDir`.
- Une `InvalidMatchDefinition` levée par le constructeur de `Match` est convertie par le chargeur en `ContentException`, avec le fichier du scénario.
- Le texte des énumérations est en minuscules : `red`, `pierce`, `large`… (voir [contracts.md](contracts.md)).

## Unité (`data/units/<id>.yaml`)

| Clé | Type | Unité | Requis / défaut | Bornes |
|---|---|---|---|---|
| `id` | string | — | requis | `[a-z_]+` |
| `model` | string | — | requis | modèle dans `assets/models/` (voir *Validation des modèles*) |
| `tags` | liste de tags | — | `[]` | `infantry`, `ranged`, `large` |
| `cost` | int | points | requis | ≥ 1 |
| `hp` | double | PV | requis | > 0 |
| `radius` | double | blocs | requis | ]0, 3] |
| `speed` | double | blocs/s | requis | ]0, 20] |
| `armor` | map type → double | fraction | chaque type absent vaut 0 | [0, 1[ |
| `preferredRange` | double | blocs, bord à bord | `null` | > 0 et < le plus petit `range` des capacités |
| `targeting.preferTags` | map tag → double | blocs | `{}` | ≥ 0 |
| `deathTicks` | int | ticks | `30` | ≥ 1 |
| `animations.idle` / `.move` / `.death` / `.flee` | string | clip | requis | — |
| `animations.climb` / `.swim` | string | clip | celui du sol | joué entre les deux bouts d'une échelle, ou dans l'eau |
| `abilities` | liste | — | requis, au moins 1 | — |
| `perception.radius`, `.leash` | double | blocs, bord à bord | sans `perception`, toute l'arène est perçue | > 0 ; ≥ `radius` |
| `perception.alarm` | double | blocs, bord à bord | sans elle, l'unité n'alerte personne ([engine.md §5.2](engine.md#52-choix-de-cible)) | ≥ 0 |
| `steady` | booléen | — | `false` | `true` : aucun coup ne la projette ni n'arrête le sien |
| `behaviors` | liste | — | `[{ do: engage, when: enemy_perceived }]` | voir *Comportements* |
| `traversal.water`, `.ladder` | double | fois le temps d'un bloc de sol, au dixième | `{}` : l'unité contourne, ou renonce | 1..20 |
| `altitude` | double | blocs au-dessus du sol | sans elle, l'unité est au sol | ]0, 8], au moins la hauteur des murs de l'arène ; interdit avec `traversal` |

**Capacité** (élément de `abilities`) :

| Clé | Type | Requis / défaut | Kinds concernés |
|---|---|---|---|
| `id` | string | requis, unique dans l'unité | tous |
| `kind` | `melee_strike` \| `ranged_shot` \| `cleave_knockback` \| `charge` \| `terror_wave` \| `blaze` | requis ; `blaze` seulement pour le héros d'un siège | — |
| `range` | double, en blocs bord à bord | requis, > 0 | tous |
| `heightRange.up`, `heightRange.down` | double ≥ 0, en blocs, des pieds de l'unité à ceux de la cible | `1.8` pour `melee_strike`, `cleave_knockback` et `charge` ; sans limite pour les autres | tous ; les deux clés ensemble |
| `windupTicks`, `recoverTicks` | int | requis, ≥ 1 | tous |
| `cooldownTicks` | int | requis, ≥ `windupTicks` | tous |
| `damage.type`, `damage.base` | type, double > 0 | requis, interdit pour `terror_wave` | tous sauf `terror_wave` |
| `bonus` | map tag → double ≥ 0 | `{}` (chaque tag absent vaut ×1), interdit pour `terror_wave` | tous sauf `terror_wave` |
| `animation` | string (clip) | requis | tous |
| `utility.base`, `utility.perExtraTarget` | double, sans borne | `1.0`, `0.0` | tous |
| `projectile.speed` | double, en blocs/s, > 0 | requis pour `ranged_shot`, interdit sinon | `ranged_shot` |
| `arc`, `maxTargets` | double (degrés, ]0, 360]), int ≥ 1 | requis pour `cleave_knockback`, interdit sinon | `cleave_knockback` |
| `knockback.distance`, `.height`, `.ticks` | double > 0, double ≥ 0, int ≥ 1 | requis pour `charge` et `blaze`, facultatif pour `cleave_knockback` (sans lui, le coup ne projette pas), interdit sinon | `cleave_knockback`, `charge`, `blaze` |
| `blaze.speed`, `.width` | double > 0, en blocs/s et en blocs | requis pour `blaze`, interdit sinon | `blaze` |
| `next` | id d'une capacité de l'unité | absent | tous ; le coup qui suit, pour un héros ([engine.md §11](engine.md#11-siège)) |
| `charge.minRange` | double, en blocs bord à bord, [0, `range`[ | requis pour `charge`, interdit sinon | `charge` |
| `charge.speed`, `charge.overrun` | double en blocs/s, ]0, 20] ; double en blocs, ≥ 0 | requis pour `charge`, interdit sinon | `charge` |
| `charge.run`, `charge.stop` | string (clips de la course, en boucle, et de l'arrêt) | requis pour `charge`, interdit sinon | `charge` |
| `fearTicks` | int ≥ 1 | requis pour `terror_wave`, interdit sinon | `terror_wave` |

### Comportements

Une liste **ordonnée** : à chaque décision, le premier comportement valide gagne ([engine.md §5.1](engine.md#51-qui-décide)). Si aucun ne l'est, l'unité reste sur place.

| `do` | Clé requise | Effet |
|---|---|---|
| `engage` | `when` | attaque l'ennemi que désigne la condition |
| `avoid` | `when` | s'éloigne de cet ennemi, sans jamais attaquer |
| `advance` | `to`, `[a-z_]+` | va vers un lieu : `own_base`, `enemy_base` ou un nom des `places` de l'arène ; un seul par unité |
| `lead` | `to` | va à ce lieu en attendant les héros, et s'arrête devant un ennemi : la lumière d'une demeure ([engine.md §12](engine.md#12-demeure)) |
| `obey` | — | suit l'ordre donné à son armée ([engine.md §11](engine.md#11-siège)) ; sans ordre, passe à la suite |
| `hold` | — | reste sur place ; toujours valide, donc en dernier |

| `when` | Ennemi désigné |
|---|---|
| `enemy_perceived` | la meilleure cible parmi les ennemis perçus |
| `attacked` | le premier à avoir frappé l'unité, tant qu'il est vivant et dans `leash` |
| `banner` | la bannière ennemie, où qu'elle soit |

Sont refusés : `flee`, que la peur impose et qui ne se choisit pas ; un second `advance`, `lead` ou `obey` ; ce qui ne serait jamais atteint, soit une entrée après `hold` ou une condition déjà utilisée plus haut.

### Les 4 unités du jalon 1

Ce sont les valeurs équilibrées pour J1 (stream C, `CounterTest` et `stress-100v100`). Seul le stream C modifie `data/units/**`. Un autre stream qui a besoin d'un réglage pour qu'un test de contre passe le demande dans sa PR.

```yaml
# data/units/footman.yaml
id: footman
model: footman
tags: [infantry]
cost: 10
hp: 160
radius: 0.4
speed: 4.0
armor: { hack: 0.2, pierce: 0.2, crush: 0.1 }
animations: { idle: idle, move: walk, death: death, flee: flee }
abilities:
  - { id: sword_slash, kind: melee_strike, range: 0.6, windupTicks: 8, recoverTicks: 6,
      cooldownTicks: 20, damage: { type: hack, base: 16 }, animation: slash }
```

```yaml
# data/units/archer.yaml
id: archer
model: archer
tags: [infantry, ranged]
cost: 12
hp: 70
radius: 0.35
speed: 4.2
armor: { pierce: 0.1 }
preferredRange: 9.0
animations: { idle: idle, move: walk, death: death, flee: flee }
abilities:
  - { id: bow_shot, kind: ranged_shot, range: 10.0, windupTicks: 12, recoverTicks: 8,
      cooldownTicks: 40, damage: { type: pierce, base: 12 }, animation: shoot,
      projectile: { speed: 20.0 } }
```

```yaml
# data/units/pikeman.yaml
id: pikeman
model: pikeman
tags: [infantry]
cost: 12
hp: 130
radius: 0.4
speed: 3.6
armor: { hack: 0.1, pierce: 0.3, crush: 0.1 }
targeting: { preferTags: { large: 4.0 } }
animations: { idle: idle, move: walk, death: death, flee: flee }
abilities:
  - { id: pike_thrust, kind: melee_strike, range: 1.6, windupTicks: 8, recoverTicks: 6,
      cooldownTicks: 24, damage: { type: pierce, base: 14 }, bonus: { large: 5.0 },
      animation: thrust }
```

```yaml
# data/units/troll.yaml
id: troll
model: troll
tags: [large]
cost: 60
hp: 600
radius: 1.2
speed: 2.2
armor: { hack: 0.3, pierce: 0.7, crush: 0.1 }
deathTicks: 40
animations: { idle: idle, move: walk, death: death, flee: flee }
abilities:
  - { id: troll_smash, kind: cleave_knockback, range: 1.5, windupTicks: 14, recoverTicks: 10,
      cooldownTicks: 50, damage: { type: crush, base: 36 }, animation: smash,
      arc: 120, maxTargets: 5, knockback: { distance: 3.0, height: 1.5, ticks: 8 },
      utility: { base: 1.0, perExtraTarget: 0.5 } }
```

### Le cavalier de l'effroi (`dread_rider`)

Unité lourde ajoutée après le J1 : elle charge, sème la terreur et frappe à l'épée. Ses valeurs sont dans `data/units/dread_rider.yaml` ; `dread-rider-vs-army` l'oppose à une armée du même coût (156 points contre 150).

### Les tempéraments (`raider`, `villager`, `hermit`)

Trois unités aux valeurs de `footman`, qui ne diffèrent que par leur perception et leurs comportements. Leurs fichiers font foi ; `temperaments` les réunit. Trois autres s'en déduisent par leur seule `traversal` : `scout`, un `raider` qui grimpe et nage, `outrider`, à qui nager coûte si cher qu'il fait le détour, et `fisher`, un `villager` qui nage. Deux volent : `harpy`, un `raider` dont le coup descend assez bas pour frapper le sol (`heightRange`), et `crow`, un `villager`. Elles ont leur propre modèle. `sentinel` a les valeurs d'`archer`, tient sa place, et peut être postée sur un mur.

| Unité | Tempérament | Comportements |
|---|---|---|
| `raider` | hostile | attaque ce qu'il voit, sinon marche sur la base ennemie |
| `villager` | pacifique | s'éloigne de ce qu'il voit, sinon va au `refuge` ; n'attaque jamais |
| `hermit` | neutre | reste sur place, et n'attaque que celui qui l'a frappé |

### Le siège (`banner`, `champion`, `guard`, `warden`, `marauder`)

Les unités de [last-keep](battle/features/siege.md) ; leurs fichiers font foi. `banner` est ce qu'on défend, `champion` le héros, `guard` l'armée qui obéit, `warden` l'archer qui tient le mur quels que soient les ordres, `marauder` la horde, faible seule. Un modèle ne se teinte pas : `guard` et `warden`, en bleu, et `marauder`, en rouge, sont donc des modèles à part, tirés de `footman`, `archer` et `pikeman` par `assets/models/generator/colours.mjs`.

### La demeure (`light`, `wayfarer`, `hound`, `lurker`, `quencher`, `brute`)

Les unités de [first-dwelling](battle/features/dwelling.md) ; leurs fichiers font foi. `light` est la lumière à escorter, `wayfarer` le héros, dont les capacités après la deuxième sont celles des armes à trouver, `hound` la bête des assauts, qui va au foyer, `lurker` la même bête à l'affût, `quencher` celle qui ne veut que la lumière, reconnaissable à son bandeau de lumière froide et à son voile, `brute` le géant inébranlable.

### Validation des modèles

Elle est faite par `fortlisa.battle.infra.content.ModelValidator`, qui lit le `.bbmodel` comme du JSON (champ `animations[].name` et `length` en secondes).
- Si `assets/models/<model>.bbmodel` est **absent** : le contrôle est ignoré avec un avertissement, sauf si la propriété système `requireModels` vaut `true`. Gradle la transmet aux tests et à `:apps:server:run` depuis `gradle.properties`. Le stream H passe ce drapeau à `true` quand les 4 modèles sont livrés.
- Si le fichier est présent, chaque clip référencé (`animations.*`, `abilities[].animation`, `charge.run`, `charge.stop`, ainsi que `hit`) doit exister. Les clips durent ce que dit le YAML (`length × 20`, au demi-tick près) : `windupTicks + recoverTicks` pour le clip d'une capacité, `deathTicks` pour `animations.death`. Pour une `charge`, `animation` dure `windupTicks` et `charge.stop` dure `recoverTicks`. Un temps changé sans régénérer le modèle est donc refusé : le coup se verrait avant ou après ses dégâts. Un tick déplacé de l'armement à la récupération échappe à ce contrôle.
- `assets/models/<model>_far.bbmodel`, facultatif, est la version de loin du modèle ([ADR 0026](decisions/0026-modeles-de-loin.md)) : mêmes clips aux mêmes durées, moins d'os et de cubes ; `WseeModelPack` en fait un modèle d'item par pose. Une version de loin dont les clips diffèrent est refusée quand la première unité du modèle apparaît, au chargement du scénario ; de même si un de ses cubes s'éloigne de plus de 6 blocs des pieds, car le client n'accepte pas un modèle d'item plus grand. `assets/models/build-models.mjs` la génère avec le modèle ; sans elle, l'unité garde son modèle complet à toute distance.
- Un os dont le nom commence par `glow_` brille de lui-même, même en pleine nuit : `WseeModelPack` donne à ses cubes `light_emission: 15`.

### Armes tenues (`assets/held/`)

L'arme qu'un joueur voit dans sa propre main n'est pas un `.bbmodel` : c'est un item, et le client ne joue aucun clip sur un item. `HeldWeaponPack` en fait, au démarrage, un modèle d'item par tick de chaque clip. Tout ce dossier est écrit par `assets/held/build-held.mjs`, à partir de `assets/models/generator/held.mjs` ; on ne le modifie pas à la main.

| Fichier | Contenu |
|---|---|
| `models/<forme>/<aspect>.json` | modèle d'item de l'arme : cubes, et place dans la barre d'objets |
| `models/<forme>/<aspect>_<sillage>.json` | le même, avec le sillage d'un coup : `sweep` ou, pour la lance, `thrust` |
| `textures/<forme>/<aspect>.png`, `.png.mcmeta` | texture, animée par le client pour `courage` et `justice` |
| `clips.json` | par forme et par clip, une image par tick : `display` (première et troisième personne) et `wake`, le sillage s'il y en a un |

Formes : `sword`, `lance`. Aspects : `bare`, `courage`, `justice`, `patience`. Le nombre d'images de chaque clip est celui de `HeldClip`, sinon le serveur refuse de démarrer.

## Arène (`data/arenas/<id>.yaml`)

```yaml
id: flat-small
size: { x: 64, z: 40 }          # cases ; la bordure est INCLUSE (couronne extérieure)
floorY: 64                      # le bloc de sol est à y=64, les pieds des unités à y=65
floorBlock: grass_block
border: { block: stone_bricks, height: 2 }   # blocs y=65..66 sur la couronne
deployZones:                    # bornes incluses, en cases
  red:  { minX: 2,  maxX: 18, minZ: 2, maxZ: 37 }
  blue: { minX: 45, maxX: 61, minZ: 2, maxZ: 37 }
```

| Clé | Type | Requis / défaut | Bornes |
|---|---|---|---|
| `id` | string | requis | `[a-z0-9-]+` |
| `size.x`, `size.z` | int | requis | 8..512 |
| `floorY` | int | requis | −64..300 |
| `floorBlock`, `border.block` | identifiant de bloc Minecraft sans `minecraft:` | requis | — |
| `border.height` | int | `2` | 1..10 |
| `deployZones.red`, `.blue` | `{minX, maxX, minZ, maxZ}` int | requis | `1 ≤ min ≤ max ≤ size−2`, les deux zones disjointes |
| `places.<nom>` | `[x, z]` double | `{}` | nom `[a-z_]+`, autre que `own_base` et `enemy_base` ; l'unité qui y va doit pouvoir s'y tenir. Une demeure exige `door`, la porte qui s'ouvre à la victoire dans la bordure la plus proche |
| `terrain[]` | `{type, minX, maxX, minZ, maxZ, height?}` | `[]` | `type` : `ground`, `wall`, `water`, `ladder`, `tower` ; bornes incluses, en cases, comme `deployZones` ; la dernière zone qui couvre une case l'emporte ; `height` : int, 1..10, pour `wall` seulement, sinon `border.height` |

```yaml
terrain:                        # un mur de 3 cases d'épaisseur, une échelle posée devant chaque face
  - { type: wall,   minX: 23, maxX: 25, minZ: 1,  maxZ: 32 }
  - { type: ladder, minX: 22, maxX: 22, minZ: 20, maxZ: 20 }
  - { type: ladder, minX: 26, maxX: 26, minZ: 20, maxZ: 20 }
```

Une échelle touche un mur, et mène à son sommet ; si elle en touche plusieurs, ils ont la même hauteur ; une seule face équipée, et l'unité qui monte ne peut redescendre que par là. Zones de déploiement et lieux peuvent être sur un mur, pour des unités qui grimpent. Côté unité, `traversal: { ladder: 2.0, water: 20.0 }` : elle grimpe volontiers et ne nage que pour éviter un long détour. `altitude: 4.0` : elle vole au-dessus de tout, sauf d'une `tower`.

La sémantique (repère, cases, validité) est définie dans [engine.md §1](engine.md#1-repère).

## Scénario (`data/scenarios/<id>.yaml`)

```yaml
id: pikemen-vs-troll
arena: flat-small
seed: 1                          # graine par défaut
maxTicks: 6000                   # défaut 6000 (5 min)
armies:
  red:
    - { unit: pikeman, at: [12.0, 20.0], count: 5, rows: 1, spacing: 1.0 }   # rows défaut 1, spacing défaut 1.0
  blue:
    - { unit: troll, at: [52.0, 20.0] }                                      # count défaut 1
```

| Clé | Type | Requis / défaut | Bornes |
|---|---|---|---|
| `id` | string | requis | `[a-z0-9-]+` |
| `arena` | id d'arène | requis | existe |
| `seed` | long | requis | — |
| `maxTicks` | int | `6000` | 1..72000 |
| `armies.red`, `armies.blue` | liste d'entrées | requis, au moins 1 | — |
| entrée `unit` | id d'unité | requis | existe |
| entrée `at` | `[x, z]` double | requis | — |
| entrée `count` | int | `1` | ≥ 1 |
| entrée `rows` | int | `1` | 1..count |
| entrée `spacing` | double | `1.0` | > 0 |
| `siege` | table | absente | fait de la bataille un siège ([engine.md §11](engine.md#11-siège)) ; `armies.red` peut alors être vide |
| `siege.banner` | id d'unité | requis | existe, et `armies.blue` en a exactement une |
| `siege.hero.unit`, `siege.hero.at` | id d'unité, `[x, z]` | requis | existe, avec au moins deux capacités ; dans la zone bleue. Sa première capacité est le coup de base du joueur, la deuxième sa compétence |
| `siege.hero.respawnTicks` | int | requis | ≥ 0 |
| `siege.waves` | liste de vagues | requis, au moins 1 | — |
| `siege.dwelling` | table | absente | le siège commence par une escorte ([engine.md §12](engine.md#12-demeure)) ; `siege.banner` est alors la lumière |
| `siege.dwelling.hearth` | nom de lieu | requis | un lieu de l'arène, le foyer |
| `siege.dwelling.shards` | int | requis | ≥ 0 ; éclats donnés quand la lumière est posée |
| `siege.dwelling.hiddenShards` | liste de `[x, z]` | `[]` | éclats à trouver |
| `siege.dwelling.garrison`, `siege.dwelling.lurkers` | liste d'armées | `[]` | défenseurs qui arrivent quand la lumière est posée, dans la zone bleue ; assaillants présents dès le départ, n'importe où |
| `siege.dwelling.ruins[]` | `id`, `at`, `terrain`, `garrison` | `[]` | `id` : `[a-z_]+`, unique ; `terrain` comme celui d'une arène, ajouté quand elle est relevée ; `garrison`, facultative, dans la zone bleue |
| `siege.dwelling.weapons[]` | `ability`, `at` | `[]` | une capacité du héros, sauf les deux premières |
| `siege.dwelling.altars` | deux `[x, z]` | requis | où apparaissent les dons offerts |
| vague `restTicks` | int | requis | ≥ 0 |
| vague `army` | liste d'entrées | requis, au moins 1 | comme `armies.red` |

`at` vaut `[x, z]`. Le placement en formation et l'attribution des ids sont définis dans [engine.md §4](engine.md#4-création-du-match-constructeur-de-match).

**Arènes du jalon 1** (stream C) : `flat-small` (ci-dessus), et `flat-large` (`size` 128 × 80, `floorY` 64, zones rouge `{2, 30, 2, 77}` et bleue `{97, 125, 2, 77}`, mêmes blocs). **Ensuite :** `village`, soit `flat-small` avec un lieu `refuge` ; `crossing`, un mur à deux échelles, une par face, puis une rivière, chacun contournable ; `stronghold`, un mur à deux paires d'échelles, une ligne de tours à quatre portes (sol, eau, mur, mur à échelles) et une rivière à gué avec une tour en son milieu ; `castle`, des douves à gué puis un mur à échelles et à porte, dont le sommet est dans la zone bleue, et une terrasse plus basse ; `highlands` (128 × 80), une rivière à deux gués et un pont, et de chaque côté des remparts à échelles, des tours et des étangs.

**Scénarios du jalon 1** (stream C), sur l'arène `flat-small` sauf mention contraire :

| id | Rouge | Bleu | Usage |
|---|---|---|---|
| `mirror-10v10` | 6 footman + 4 archer | identique, en miroir selon x | miroir, golden |
| `pikemen-vs-troll` | 5 pikeman (60 pts) | 1 troll (60 pts) | contre, golden |
| `dread-rider-vs-army` | 6 footman, 4 pikeman, 4 archer (156 pts) | 1 dread_rider (150 pts) | charge, terreur et épée, golden |
| `archers-vs-troll` | 5 archer, `rows: 1, spacing: 0.8` (60 pts) | 1 troll | contre, golden |
| `mixed-20v20` | 10 footman, 5 archer, 5 pikeman | 2 troll, 10 footman, 8 archer | golden |
| `stress-100v100` | 60 footman, 40 archer, centrés en x = 16 | 60 footman, 40 archer, en miroir (x = 112, soit sizeX − 16) ; arène `flat-large`, `maxTicks: 72000` ; la bataille doit durer au moins 1 000 ticks (précondition de `benchCheck`, à la charge de C) | performance, golden |

**Ensuite :** `temperaments`, sur `village`, oppose 6 `raider` à 4 `villager` et 2 `hermit` (`maxTicks: 1200`, car rien n'oblige une bataille avec des pacifiques à finir) : perception, comportements, golden. `crossings`, sur `crossing`, mêle 4 `raider`, 4 `scout`, 2 `outrider`, 3 `villager` et 3 `fisher` : échelle, nage, détours, golden. `assault` et `exodus`, sur `stronghold`, mettent chaque type face à un mur, une ligne de tours à quatre portes et une rivière : 3 `raider`, 3 `scout`, 2 `outrider` et 3 `harpy` marchent sur 6 `hermit` ; 3 `villager`, 3 `fisher` et 3 `crow` courent au refuge. `siege`, sur `castle` : 9 `scout`, 6 `raider` et 2 `harpy` attaquent 6 `sentinel` postées sur le mur, 2 sur une terrasse plus basse et 4 `hermit`. `stress-highlands`, sur `highlands` : 500 unités par camp, de tous les comportements (`raider`, `scout`, `outrider`, `harpy`, `sentinel`, `hermit`, `villager`, `fisher`, `crow`), pour `make stress SCENARIO=stress-highlands`. `last-keep`, sur `last-keep` (96 × 56, un mur à porte et à échelles, une place, un donjon) : un siège de trois vagues, 100, 198 puis 264 assaillants, contre 48 `guard` et 24 `warden`. Le CLI le joue sans héros, et le château tombe à la deuxième vague.

`first-dwelling`, sur `first-dwelling` (64 × 48, un mur à porte et à brèche, le foyer au centre) : une escorte puis trois assauts, 12, 21 puis 28 assaillants, contre 4 `guard`. `quencher` ne veut que la lumière, `brute` est inébranlable. Le CLI le joue sans héros : la lumière va seule au foyer, et la salle tombe.

**Graine effective :** `seed` du scénario, sauf si `--seed` est passé au CLI. C'est la graine effective qui est enregistrée dans le replay et passée à `Match`.

## Empreintes

- **Arène, scénario :** SHA-256 des octets bruts du fichier.
- **Contenu :** SHA-256 de la concaténation, pour chaque fichier de `data/units/*.yaml` trié par chemin, de `chemin + 0x00 + octets + 0x00`. Le chemin est relatif à la racine des données, avec des `/`, en UTF-8 (`units/footman.yaml`).
- **`engineVersion`** : la propriété `version` de `gradle.properties`.

## Replay (`*.replay.json`) : les entrées

```json
{
  "format": 1,
  "engineVersion": "0.1.0",
  "seed": 1,
  "arena":    { "id": "flat-small",       "sha256": "…" },
  "scenario": { "id": "pikemen-vs-troll", "sha256": "…" },
  "content":  { "sha256": "…" },
  "commands": [ { "tick": 0, "playerId": 0, "type": "StartBattle" } ],
  "expected": {
    "endTick": 1834, "winner": "red", "reason": "elimination",
    "finalHash": "00a3f1…",
    "hashes": { "0": "…", "100": "…", "200": "…" }
  }
}
```

- `expected.winner` vaut `null` en cas d'égalité, comme dans toutes les sorties JSON.
- `commands` est triée par `tick`, puis par ordre d'origine. `playerId` vaut 0 hors d'un siège. Après `tick`, `playerId` et `type`, une commande de siège porte ses propres clés ([engine.md §11](engine.md#11-siège)) : `MoveHero` → `x`, `z`, `elevation`, `yaw` ; `HeroStrike` → `ability` ; `OrderArmy` → `order` (`rally`, `stand`, `assault`) ; `JoinSiege` et `LeaveSiege` → aucune.
- `hashes` contient le hash des ticks 0, 100, 200… jusqu'au dernier multiple de 100 inférieur ou égal à `endTick`.
- **Vérification :**
  - une empreinte différente donne `FINGERPRINT_MISMATCH` (échec) ;
  - un `engineVersion` différent donne un simple avertissement ;
  - le premier hash différent donne `DIVERGED tick=<n>` (échec). Voir [tooling.md](tooling.md#cli-appscli).

## Trace

Fichier JSON Lines, `.jsonl` ou `.jsonl.gz`, avec un objet JSON par ligne. Le schéma normatif est `battle/infra-trace/src/main/resources/trace-v1.schema.json`, écrit en J0 à partir de cette section.

**Nombres :** les positions et le `yaw` sont arrondis à 3 décimales, les PV et les montants à 1 décimale, au plus proche avec la moitié vers le haut (`BigDecimal.valueOf(d).setScale(n, RoundingMode.HALF_UP)`). Tous les autres doubles (directions, distances, scores, vecteurs de debug, `damageDealt`) sont arrondis à 3 décimales de la même façon. La trace sert à l'affichage ; seule la valeur `h` fait foi pour le déterminisme. Une ligne `tick` est écrite **à chaque tick**, à partir de `header.firstTick` : 0 pour `cli`, et le tick suivant le démarrage pour `/trace record on` en cours de partie.

**Ordre des lignes :** `header`, puis pour chaque tick une ligne `tick` éventuellement suivie de sa ligne `debug`, puis `end`. La ligne `end` manque si l'enregistrement a été arrêté avant la fin (`stopTrace`), et le schéma l'autorise.

### Ligne `header`
| Champ | Contenu |
|---|---|
| `type` | `"header"` |
| `format` | `1` |
| `engineVersion`, `seed` | voir replay |
| `firstTick` | premier tick écrit |
| `scenario` | `{ "id", "sha256" }` |
| `arena` | l'`ArenaDef` sous la même forme que le YAML, sans `places` (`id`, `size`, `floorY`, `floorBlock`, `border`, `deployZones`, `terrain`) |
| `unitTypes` | `{ "<id>": { "radius", "maxHp", "tags", "preferredRange" \| null, "abilities": [ { "id", "kind", "range" } ] } }` |
| `schema` | Exactement `{"unit":["id","team","type","x","y","z","yaw","state","hp","targetId","animation","animationStartTick","behavior"],"projectile":["id","ownerId","targetId","x","y","z"]}`, en `const` dans le schéma JSON. Un lecteur refuse tout autre contenu. |

### Ligne `tick`
| Champ | Contenu |
|---|---|
| `type`, `t`, `phase`, `h` | `"tick"`, n° de tick, `"deploy"`\|`"battle"`\|`"ended"`, hash (16 caractères hexadécimaux) |
| `u` | tableau de tuples d'unité, par id |
| `p` | tableau de tuples de projectile, par id |
| `e` | tableau de tuples d'événement, dans l'ordre d'émission |

**Tuple d'unité** `u[i]` : `[id, team, type, x, y, z, yaw, state, hp, targetId|null, animation, animationStartTick, behavior]`

**Tuple de projectile** `p[i]` : `[id, ownerId, targetId, x, y, z]`

**Tuples d'événement** `e[i]`, avec le nom en premier élément :

| Événement | Tuple |
|---|---|
| BattleStarted | `["BattleStarted"]` |
| UnitSpawned | `["UnitSpawned", unitId]` |
| StateChanged | `["StateChanged", unitId, from, to]` |
| AttackStarted | `["AttackStarted", unitId, targetId\|null, abilityId]` (`null` : un héros, qui frappe où il regarde) |
| ProjectileLaunched | `["ProjectileLaunched", projectileId, ownerId, targetId]` |
| ProjectileExpired | `["ProjectileExpired", projectileId]` |
| Damaged | `["Damaged", sourceId, targetId, amount, type, hpAfter]` |
| KnockedBack | `["KnockedBack", unitId, sourceId, dirX, dirZ, distance, ticks]` |
| Frightened | `["Frightened", unitId, sourceId, ticks]` |
| Interacted | `["Interacted", unitId, action, subject\|null]` ; `action` : `choose_gift`, `take_shard`, `take_weapon` ou `raise_ruin` |
| Afflicted | `["Afflicted", unitId, sourceId, "marked"\|"shocked"\|"slowed"\|"frozen", ticks]` |
| Died | `["Died", unitId, killerId\|null]` |
| Removed | `["Removed", unitId]` |
| MatchEnded | `["MatchEnded", winner\|null, reason]` |

### Ligne `debug` (avec `--debug` : une ligne à chaque tick, même vide)
```json
{"type":"debug","t":212,
 "decisions":[[unitId, chosenTargetId|null, [[candidateId, score], …3 meilleurs], chosenAbilityId|null, [[abilityId, utility], …]]],
 "steering":[[unitId, desiredX, desiredZ, separationX, separationZ]]}
```
Les décisions ne concernent que les unités qui ont décidé à ce tick. Le steering couvre les unités vivantes qui ne sont ni en knockback ni en charge. Ces données viennent de `TickOutput.debug` ([contracts.md C1](contracts.md#c1--api-publique-du-moteur-fortlisabattledomainapi)), avec des vecteurs en blocs par tick.

### Ligne `end`
`winner` vaut `null` en cas d'égalité.
```json
{"type":"end","t":1834,"winner":"red","reason":"elimination",
 "stats":{"red":{"survivors":3,"damageDealt":2104.5,"kills":1},"blue":{"survivors":0,"damageDealt":388.0,"kills":2}}}
```
