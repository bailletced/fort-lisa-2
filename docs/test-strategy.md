# Stratégie de test

La Definition of Done est dans [CLAUDE.md](../CLAUDE.md#definition-of-done), et les commandes dans [tooling.md](tooling.md).

## Principes

- Un test vérifie un **comportement**, pas une structure. Il doit casser si le comportement change, et seulement dans ce cas.
- On vérifie un **état ou un résultat**, jamais des appels. Il n'y a pas de bibliothèque de mocks dans le projet.
- Un comportement est testé **à un seul niveau** : le plus bas qui l'observe entièrement. Les niveaux au-dessus ne vérifient que le câblage.
- Le ratio entre les niveaux n'est pas un objectif : on choisit le niveau d'après le risque couvert.
- **Nom du test** : une phrase qui décrit le comportement, entre backticks Kotlin (`` fun `a pikeman prefers a large target`() ``), pas le nom d'une méthode.
- Un test se lit seul : le scénario est construit dans son corps, et chaque assertion montre la valeur attendue.

## Niveaux

| Niveau | Protège contre | Entrée | Où | Contenu |
|---|---|---|---|---|
| **Unit/Domain** | une règle de jeu fausse (ciblage, FSM, kinds, dégâts, steering, collisions, grille, hash, RNG) | `Match`, ou un système sur un `World` construit en test | `battle/domain/src/test` | toute la combinatoire ; arènes en ASCII ; `TestDefinitions` |
| **Unit/Application** | une orchestration fausse (session, enregistrement des commandes, verdicts de vérification) | cas d'usage, `MatchSession` | `battle/application/src/test` | avec les fakes des ports (testFixtures) |
| **Integration/Infra** | un format mal lu ou mal écrit | adaptateur sur de vrais fichiers (dossier temporaire) | `battle/infra-*/src/test` | YAML strict et ses erreurs, empreintes, trace validée contre le schéma, aller-retour d'un replay |
| **Acceptance** | une rupture du contrat de déterminisme ou d'un équilibre voulu | CLI ou cas d'usage sur `data/` réel (tâche `test` avec `workingDir = rootDir`) | `apps/cli/src/test` | goldens, contres, miroir, reproductibilité |
| **Integration/Server** | un câblage Minestom faux | serveur en mémoire (`net.minestom:testing`) | `apps/server/src/integrationTest` | arène générée, commandes, `RenderDriver`, parité avec le CLI, performance |
| **Ressenti** | un jeu illisible ou pas amusant | client Minecraft et visualiseur | humain | session à chaque jalon |

## Doublures

- On ne double que ce qu'on ne contrôle pas, ou ce qui coûte trop cher. Au J1, il s'agit uniquement des **ports de l'application** dans les tests Unit/Application.
- Les doublures sont des **fakes** en mémoire, dans les testFixtures du module qui définit le port (`InMemoryContentCatalog`, `RecordingTraceSink`). Pas de mockk, de Mockito, ni de `verify`.
- Les fichiers ne sont pas doublés : un test d'infra écrit et relit dans un dossier temporaire (`@TempDir`). Minestom non plus : on utilise son environnement de test réel.

## Tests nommés obligatoires

| Test | Responsable | Assertion |
|---|---|---|
| `battle:domain` · `DeterminismTest` | J0 | `TestDefinitions.mixed()` : 10 ticks en DEPLOY, `StartBattle`, puis 200 ticks ; 2 exécutions donnent des listes de hashs identiques |
| `battle:domain` · `HashTest`, `RngTest` | J0 | Valeurs de contrôle d'[engine.md §3.3](engine.md#33-enginemath-et-rng) (FNV-1a d'une entrée vide, SplitMix64(0), 3 premiers `nextLong()` de `Rng(0)`) ; hash d'un `World` construit à la main = valeur figée |
| `battle:domain` · `EndSystemTest` | J0 | `duel()` avec `maxTicks = 5` : `TIMEOUT` au tick `battleStartTick + 4`, `winner == null` ; une équipe sans unité vivante ⇒ `ELIMINATION` |
| `battle:domain` · `CollisionTest` | B | Positions après collisions = parcours exhaustif des paires, comparées par `toRawBits` (200 unités, 100 ticks) |
| `architecture-tests` · `ForbiddenApiMetaTest` | J0 | TestKit : copie de `battle/domain` avec, tour à tour, `import kotlin.math.sqrt`, `Math.sqrt(2.0)` sans import, et `HashMap<Int, Int>()` ; `detektMain` ou Konsist échoue dans chaque cas |
| `battle:infra-content` · `AllDataLoadsTest` | C | Chaque scénario de `data/` se résout, et sa définition construit un `Match` |
| `battle:infra-content` · `StrictYamlTest` | C | Clé inconnue, tag inconnu, kind inconnu, référence cassée, valeur hors bornes, unité hors zone : chaque cas lève une `ContentException` qui nomme le fichier (et la clé quand il y en a une) |
| `battle:infra-trace` · `TraceSchemaTest` | J0 puis D | Les traces écrites (y compris avec `--debug` et `firstTick > 0`) sont valides selon `trace-v1.schema.json` |
| `apps:cli` · `DeterminismTest` | D | Chaque scénario de `data/`, joué 2 fois, donne la même liste de hashs |
| `apps:cli` · `MirrorTest` | D | Pour `pikemen-vs-troll` et `archers-vs-troll`, en échangeant les équipes et en appliquant `x → sizeX − x`, la même composition gagne, et le nombre de survivants du vainqueur diffère d'au plus `max(1, 10 % des survivants du vainqueur de la partie d'origine)` |
| `apps:cli` · `CounterTest` | D (écrit) / C (équilibre) | `pikemen-vs-troll` : `winner == red` ; `archers-vs-troll` : `winner == blue`, et le troll garde au moins 50 % de ses PV. Si les valeurs de départ ne passent pas : règle des tests dépendants ([roadmap.md §Parallélisme](roadmap.md#j1--bac-à-sable--bataille-100v100)), avec `needs stream C` ; C, dans sa PR `j1/c-balance`, ajuste `data/units/**` et réactive le test |
| `apps:cli` · `CliModuleTest` | [ADR 0022](decisions/0022-injection-de-dependances-koin.md) | `cliModule` résout chaque type racine (`Cli`, chaque commande, les adaptateurs de replay) ; chaque commande lit le contenu de la racine passée par `--data` (un dossier temporaire dont le seul scénario n'existe pas dans `data/`) |
| `apps:server` · `ArenaGenerationTest` | F | Les blocs de l'instance correspondent à l'`ArenaDef` |
| `apps:server` · `ServerHeadlessParityTest` | F | `mixed-20v20` : `StartBattle(0)` est déposée avant le premier tick planifié ; les hashs des lignes `tick`, captés par un `RecordingTraceSink` branché sur la session du `MatchRunner`, sont égaux à ceux d'un `RecordingTraceSink` passé à `RunBattle` |
| `apps:server` · `RenderDriverTest` | F | Avec des renderers espions (des fakes qui enregistrent), l'ordre des appels suit C4, unités puis projectiles, un id n'est despawné qu'une fois, et `reset()` permet de spawner à nouveau |
| `visualizer` · Vitest | E | Parse `minimal.jsonl` et sa version `.gz` (générée par le test) ; une erreur de schéma donne son numéro de ligne ; l'index par tick et par unité restitue les tuples ; sans ligne `debug`, les calques de debug sont désactivés |
| `apps:server` · `ServerPerfTest` | F | `stress-100v100` dans l'`Env` avec `PlaceholderRenderer` ; seuils de l'ADR 0013. Marqué `@Tag("perf")`, comme `WseeRendererPerfTest` : hors de `integrationTest`, il tourne par `:apps:server:perfTest`, en CI sur chaque PR (job `server`) et en local sur demande |
| `apps:server` · `ServerStressTest` | — | Batailles de taille croissante dans l'`Env` : mesure le nombre d'unités tenues ; ou un scénario de `data/`, comme `stress-highlands`. Sans seuil. `@Tag("stress")`, sur demande par `make stress` ([tooling.md](tooling.md#stress-test)) |
| `apps:server` · `ServerModulesTest` | [ADR 0022](decisions/0022-injection-de-dependances-koin.md) | Dans l'`Env`, `serverModule()` et `localServerModule(…)` résolvent `FortLisaServer` et les adaptateurs locaux ; `hasModel` est vrai pour le modèle du troll et pour `arrow`, faux pour un modèle inventé |

## Arènes ASCII (Unit/Domain)

`.` = sol, `#` = mur, `~` = eau, `H` = échelle, `T` = tour ; une ligne = un z (0 en haut), une colonne = un x, séparées par des espaces :

```
. . . . . .
. . # # . .
```

L'utilitaire `asciiArena(text)`, fourni par B dans les testFixtures du domaine, construit une `ArenaDef` et sa navigation à partir de ce texte.

## Mutation testing

PIT mute le code de `:battle:domain` et de `:battle:application`, puis relance leurs **tests unitaires**. Un mutant qui survit est un comportement qu'aucun test ne vérifie.
- On ajoute alors un test de comportement au bon niveau. Si aucun test unitaire ne peut le tuer (mutant équivalent, bruit du bytecode Kotlin), on l'exclut dans `config/pitest/` avec sa raison en commentaire.
- Le seuil bloquant est fixé par l'[ADR 0017](decisions/0017-methode-de-travail.md). Un package qui n'a pas encore de tests (les stubs de C5 avant D, les systèmes stubs avant A et B) est exclu dans `config/pitest/`, avec la mention « until stream X », et l'exclusion est retirée par ce stream.

## Goldens

- Un golden par scénario de `data/scenarios/`, produit par `cli golden`.
- **N'importe quelle PR** peut les régénérer (`:apps:cli:regenerateGoldens`), mais **seulement** si elle change volontairement le comportement ou l'équilibrage. Elle liste alors les goldens touchés, le premier tick qui diverge et la raison.
- On ne régénère jamais pour faire disparaître un échec qu'on ne comprend pas : on s'arrête et on le signale.

## Bugs

Un bug commence par un test qui le reproduit, **au niveau le plus bas possible**, puis on le corrige. Un bug repéré dans le visualiseur ou en jeu devient un test Unit/Domain si c'est possible, sinon un nouveau scénario avec son golden.

## Si la stratégie ne couvre pas le cas

On n'improvise pas de règle : on signale le cas dans la PR et on propose d'enrichir ce document.

Références : Kent Beck, [Test Desiderata](https://testdesiderata.com/) ; Martin Fowler, [Mocks Aren't Stubs](https://martinfowler.com/articles/mocksArentStubs.html) et [Eradicating Non-Determinism in Tests](https://martinfowler.com/articles/nonDeterminism.html).
