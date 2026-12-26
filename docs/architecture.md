# Architecture : clean architecture et DDD

fort-lisa est un **monolithe modulaire** organisé en *bounded contexts*, chacun découpé en couches (domaine, application, infrastructure). Les frontières sont imposées par le graphe des modules Gradle et vérifiées par l'analyse statique. Ce document dit ce qu'on applique, ce qu'on laisse de côté, et pourquoi.

## Pourquoi

1. **Rassembler les règles du jeu** dans un domaine qui ne dépend ni de Minecraft, ni du disque, ni du temps réel. Il se teste en millisecondes et se rejoue à l'identique ([ADR 0001](decisions/0001-moteur-souverain.md)).
2. **Tracer des frontières** que plusieurs agents peuvent respecter en parallèle sans se marcher dessus.
3. **Changer d'adaptateur sans toucher au jeu** : un autre renderer, un autre format de contenu, Paper au lieu de Minestom.

## Bounded contexts

| Contexte | Rôle | Depuis |
|---|---|---|
| `battle` | La bataille : unités, IA, déplacements, combat, contenu de jeu, replays et traces | J1 |
| `lobby` | Joueurs, équipes, parties, file d'attente | J5 (à spécifier) |
| `shared` | Noyau partagé, créé seulement quand un second contexte en a besoin | — |

Un contexte n'appelle pas le code d'un autre. Pour réagir à ce qui se passe ailleurs, il écoute un **événement d'intégration** : un message public et stable, fait de valeurs simples, publié par l'autre contexte. Si un appel direct est indispensable, il passe par deux portes : l'**Open Host Service** du contexte appelé, et une **Anti-Corruption Layer** (un port et son adaptateur) du côté de l'appelant. Rien de tout cela n'existe au J1, puisqu'il n'y a qu'un contexte. Les règles sont posées ici pour J5.

## Couches d'un contexte

```
apps (cli, server)  ──►  infra-*  ──►  application  ──►  domain
        │                                  ▲
        └──────────────────────────────────┘
```

Une flèche signifie « a le droit de dépendre de ». Le domaine ne dépend de rien.

| Couche | Module(s) | Contenu | Interdit |
|---|---|---|---|
| **Domain** | `:battle:domain` | Le moteur : agrégat `Match`, état du monde, systèmes de tick, règles, événements de domaine, value classes | Toute I/O, horloge, aléatoire non maîtrisé, bibliothèque ([engine.md §3.2](engine.md#32-api-interdites-dans-battledomain-liste-canonique)) |
| **Application** | `:battle:application` | Cas d'usage (`RunBattle`, `ReplayBattle`, `VerifyReplay`), `MatchSession`, ports (`reader/`, `port/`), modèle de replay | I/O, sérialisation, Minestom |
| **Infra** | `:battle:infra-content`, `:battle:infra-trace` | Adaptateurs des ports : YAML vers définitions, JSONL de trace, fichiers de replay | Logique de jeu |
| **Apps** (adaptateurs d'entrée) | `:apps:cli`, `:apps:server` | Points d'entrée : lignes de commande, serveur Minestom, rendu | Logique de jeu ; importer `Match` ou `fortlisa.battle.domain.core` (on passe par `MatchSession`, qui n'expose que `MatchView`) |

Les signatures de l'application sont dans [contracts.md C5](contracts.md#c5--couche-application-fortlisabattleapplication).

## Les briques, adaptées au moteur

- **Agrégat :** `Match` est la racine. On ne touche jamais l'état du monde de l'extérieur : on soumet une `Command` et on appelle `step()`. Les unités (`UnitState`) sont des entités internes à l'agrégat.
- **Règle :** une classe par invariant, nommée comme une phrase et suffixée `Rule` (`UnitsDeployInsideTheirZoneRule`), dans `fortlisa.battle.domain.rule`. Une règle violée lève `InvalidMatchDefinition`, qui porte le nom de la règle. Les comportements dynamiques (décider, frapper, se déplacer) sont des **systèmes de tick**, pas des règles.
- **Value class :** `@JvmInline value class` pour les concepts qui méritent un type (identifiants, distances). Elle ne coûte aucune allocation, donc elle a sa place même dans la boucle chaude. Les classes de C1/C2 restent des `data class`.
- **Événement de domaine :** `BattleEvent`, un fait passé émis pendant un tick et publié dans `TickOutput`. Les événements d'intégration arriveront à J5, dans un package `integration` séparé.
- **Port :** une interface implémentée en infra, placée dans la couche qui l'appelle. Un port qui ne fait que lire s'appelle `…Reader` ou `…Catalog` et vit dans `reader/`. Un port qui écrit ou envoie vit dans `port/` (`TraceSink`, `ReplayWriter`).
- **Temps :** le domaine n'a pas d'horloge, seulement l'index de tick. L'heure réelle n'existe que dans `apps`, pour l'horodatage des fichiers.
- **Lecture séparée de l'écriture :** la trace JSONL est le modèle de lecture. Le visualiseur et les statistiques la lisent sans jamais toucher au moteur.

## Quand ne pas faire de DDD

- **Dans la boucle de tick**, la performance prime ([ADR 0013](decisions/0013-cible-100v100.md)) : état mutable, listes triées, pas d'allocation par unité et par tick. Les value classes sont les bienvenues ; les objets immuables recréés à chaque tick ne le sont pas.
- **Le visualiseur et le rendu Minestom** n'ont pas de règles : ce sont de simples adaptateurs, sans couche domaine.
- **Le CLI** ne fait que traduire des arguments en appels de cas d'usage.

## Garde-fous

| Outil | Vérifie | Où |
|---|---|---|
| Graphe Gradle | Le sens des dépendances entre couches et contextes (à la compilation) | `settings.gradle.kts`, [tooling.md](tooling.md#dépendances-autorisées) |
| Konsist (`:architecture-tests`) | Packages autorisés par couche ; suffixes (`…Rule` dans `rule/`, `…Reader` et `…Catalog` dans `reader/`, ports dans `port/`) ; aucun suffixe `…Impl`, `…Manager`, `…Helper`, `…Util` ; renderers sans `fortlisa.battle.domain.core` ; aucun fichier de `apps` n'importe `fortlisa.battle.domain.api.Match` ni `fortlisa.battle.domain.core` (seulement `MatchView` via `MatchSession`) ; textes interdits dans le domaine (engine.md §3.2) ; `org.koin` seulement dans `apps/` ([ADR 0022](decisions/0022-injection-de-dependances-koin.md)) | J0, puis chaque stream |
| detekt + règles ktlint | API interdites du domaine, complexité, style | `config/detekt/` |
| dependency-analysis (`buildHealth`) | Qu'aucun module ne déclare une dépendance inutile ni n'utilise une dépendance transitive non déclarée | `build-logic/` |
| PIT (mutation testing) | Que les tests unitaires vérifient vraiment les comportements | [test-strategy.md](test-strategy.md#mutation-testing) |
| `docCheck` | Les pages de fonctionnalités ne citent que des classes qui existent | `scripts/doc-check.sh` |

Le reste de l'analyse statique (compilateur, Qodana, CodeQL, linters infra, visualiseur) est listé dans l'[ADR 0019](decisions/0019-analyse-statique.md). Il n'y a **pas de baseline** : le projet démarre propre. Une violation se corrige à la cause ; une exception demande un ADR.

## Serveur Minestom (`:apps:server`)

Le jeu est une application autonome, pas un plugin ([ADR 0002](decisions/0002-minestom.md)).

- **Arène :** une instance au J1, générée depuis l'`ArenaDef` ([ADR 0009](decisions/0009-arene-generee-source-unique.md)). Le sol est à `floorY` sur `[0, sizeX) × [0, sizeZ)`, et la bordure sur la couronne, de `floorY + 1` à `floorY + borderHeight`. Un mur a sa propre hauteur, sinon celle de la bordure ; une échelle a celle de son mur ; les tours dépassent le mur le plus haut de `TOWER_RISE` blocs (engine.md §8, « Vol »), l'échelle tourne le dos au mur qu'elle touche. L'eau remplace le sol sur deux blocs ; l'arène qui en a repose alors sur un lit, à `floorY − 2`.
- **Boucle :** une tâche planifiée à chaque tick sur l'instance, `MatchRunner`, exécute dans l'ordre :
  1. appliquer l'éventuelle demande de remplacement de session (load, reset ou replay) : `stopTrace()` sur l'ancienne session, puis `RenderDriver.reset()` ;
  2. vider la `ConcurrentLinkedQueue<Command>` dans `session.submit` ;
  3. si `phase == ENDED`, s'arrêter là pour ce tick, après avoir encore affiché le dernier état pendant 3 ticks (`CLIENT_DELAY_TICKS`), le temps que se voient les derniers coups ;
  4. sinon, appeler `session.step()` (qui écrit la trace si elle est active), puis `RenderDriver.apply(output)`.
- **Blessures et points de vie :** `LayeredUnitRenderer` superpose au corps des unités (modèle ou bloc de laine) des éclats rouges à chaque `Damaged` (`WoundRenderer`, plus nombreux pour un gros coup) et une fine jauge à la couleur de l'équipe (`HealthGaugeRenderer`). La jauge a la même taille pour toutes les unités, et seule une unité blessée et vivante en a une : une armée intacte reste nette. Éclats et jauge attendent 3 ticks (`CLIENT_DELAY_TICKS`), le retard avec lequel un client montre les modèles : la blessure apparaît quand la lame ou le cheval touche à l'écran. Le moteur, lui, frappe toujours à `windupTicks`.
- **Threads :** les commandes Minestom ne touchent jamais la session. Elles déposent une `Command`, ou une demande de remplacement, que la tâche lit au tick suivant.
- **Erreurs :** une exception pendant un tick est journalisée, et la boucle continue au tick suivant. Une trace qui ne s'écrit plus est fermée et abandonnée, et le chat le dit, sans que la bataille y perde un tick (`FailSafeTraceSink`) ; une session qui n'a pas pu démarrer n'est pas retentée.
- **Surcharge :** le serveur ne rattrape pas son retard. Le jeu ralentit, mais le résultat reste identique.
- **Joueurs :** `ServerPlayers` lit les arrivées, les départs et les gestes juste avant `MatchRunner`, dans la même tâche. Dans un siège, `SiegeControls` en fait des commandes (un `playerId` par joueur, à partir de 1) et `SiegeStage` montre l'état du héros à son joueur ; ailleurs, un joueur est une caméra libre. Le moteur décide où est le héros, et le joueur est ramené sur lui s'il s'en écarte ([siege.md](battle/features/siege.md)). `DwellingStage` montre une demeure ([dwelling.md](battle/features/dwelling.md)), même rejouée ; les blocs d'une ruine relevée sont à `ArenaStage`, qui rétablit l'arène à la session suivante.
- **Commandes du jalon 1** (`playerId = 0`) :

| Commande | Effet |
|---|---|
| `/scenario load <id>` | Nouvelle `MatchSession` depuis `ContentCatalog.resolve(id)`, avec la graine du scénario |
| `/battle start` | Dépose `StartBattle(0)` dans la file |
| `/battle reset` | Nouvelle session, avec la même définition et la même graine |
| `/replay play <fichier>` | Nouvelle session depuis le replay. Les commandes sont soumises à leur tick, chaque hash attendu est comparé, et `DIVERGED tick=…` s'affiche dans le chat en cas d'écart |
| `/trace record <on\|off>` | `session.startTrace(...)` vers `run/traces/<scenario>-<horodatage>.jsonl.gz`, ou fermeture du fichier |
| `/debug nav` | Particules aux positions et sur les cercles de collision du moteur, et sur les cases non praticables pour une unité qui ne fait que marcher |

Tapée sans les arguments qu'il lui faut (`/battle`, `/scenario`…), une commande répond par sa ligne d'usage (`usage: /battle start|reset`).

- **Renderers :**
  - `PlaceholderRenderer` : un `block_display` par unité, de taille `2r × 2r × 1.8` (`2.5` de haut si `large`), en laine rouge ou bleue. Position et `yaw` convertis selon [engine.md §1](engine.md#1-repère), avec une interpolation de téléportation de 1 tick ;
  - `WseeRenderer` : stream G ([ADR 0006](decisions/0006-rendu-unitrenderer-wsee.md)) ; au-delà de 50 unités, seules les plus proches d'un joueur gardent leur modèle complet ([ADR 0026](decisions/0026-modeles-de-loin.md)) ;
  - projectiles (`ProjectileRenderer`, [contracts.md C4](contracts.md#c4--rendu-fortlisaappsserverrender)) : le modèle `arrow.bbmodel` par WSEE (`WseeRenderer.projectiles`) s'il a été converti, sinon `PlaceholderProjectileRenderer`, un `item_display` de flèche par projectile. Dans les deux cas, le projectile est placé au point publié par le moteur et tourné vers la poitrine de sa cible (`HIT_HEIGHT`, [engine.md §6.2](engine.md#62-ranged_shot)), la direction de son vol.
