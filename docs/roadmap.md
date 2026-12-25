# Roadmap

Chaque stream a une **branche**, un **périmètre d'écriture** (personne d'autre n'y écrit), des **entrées** et des **critères de sortie** vérifiables par machine. Les règles de travail sont dans [CLAUDE.md](../CLAUDE.md#workflow). Abréviation des chemins : `D/` = `battle/domain/src/{main,test,testFixtures}/kotlin/fortlisa/battle/domain/`.

---

## J0 — Fondations (branche `j0/foundations`, un seul agent)

**Prérequis humains, avant de lancer J0 :** la documentation et `.claude/` sont sur `main` du dépôt GitHub ; `gh` est authentifié et Docker (Desktop ou équivalent, 8 Go de mémoire au moins) tourne sur la machine qui lance les agents. Ensuite, J0 part de `main`.

Livrables (les garde-fous du point 6 sont branchés dès que le squelette compile, avant le code du domaine, pour qu'il naisse contraint) :

1. **Docker** ([tooling.md §Docker](tooling.md#docker-adr-0018)) : `docker/dev/Dockerfile`, `compose.yaml` (services `dev`, `server`, `viz`), `scripts/dc`, `Makefile`, `.dockerignore`.
2. **Build :**
   - `settings.gradle.kts` avec les modules de [tooling.md](tooling.md#arborescence) et le garde « conteneur » de l'ADR 0018 ;
   - toolchain JDK 25, `allWarningsAsErrors` et `-progressive` dans `build-logic` ;
   - `gradle/verification-metadata.xml` (sha256) ;
   - `build-logic/` ;
   - `gradle/libs.versions.toml` avec **toutes** les bibliothèques autorisées ;
   - `gradle.properties` ;
   - `workingDir = rootDir` dans `build-logic` pour les tâches `run`, `test` et `integrationTest` ;
   - la ligne `apply(from = "wsee.gradle.kts")` dans `apps/server/build.gradle.kts`, conditionnée à l'existence du fichier ;
   - transmission de `requireModels` en propriété système aux tests et à `:apps:server:run` ;
   - ADR 0014 (versions retenues).
3. **Contrats :** transcription de [contracts.md](contracts.md), qui compile : C1, C1b, C2, C4, et C5 en signatures avec `TODO("stream D")`.
4. **Domaine :**
   - `Match` et la boucle de [engine.md §2](engine.md#2-temps-tick-commandes), avec les systèmes de C1b instanciés dans l'ordre : 6 stubs à corps vide, et `EndSystem` implémenté entièrement (§9) ;
   - `SpatialQuery` en force brute ;
   - `NavGrid` : `of`, `cell`, `isValid` (§1, §8 « Grille ») ;
   - `World.fire` et `UnitTrigger` (§5.5, §5.6) ;
   - création du match et règles de validation (§4) ;
   - `Rng`, `EngineMath`, hash (§3) ;
   - `Tuning`, pré-rempli avec toutes les constantes d'engine.md.
5. **Fixtures et tests :** testFixtures `TestDefinitions` (`duel()` : 1 footman contre 1 footman ; `mixed()` : 10 contre 10 de types mélangés, construits en code avec les valeurs de [data-formats.md §Unité](data-formats.md#unité-dataunitsidyaml)) ; `DeterminismTest`, `HashTest`, `RngTest`, `EndSystemTest` ([test-strategy.md](test-strategy.md#tests-nommés-obligatoires)).
6. **Garde-fous** ([ADR 0019](decisions/0019-analyse-statique.md)) :
   - `config/detekt/{detekt.yml,domain.yml}` (à partir d'[engine.md §3.2](engine.md#32-api-interdites-dans-battledomain-liste-canonique)) ;
   - dependency-analysis (`buildHealth`) et `infraLint` (`scripts/lint-infra.sh`) ;
   - `qodana.yaml` ;
   - `:architecture-tests` avec les règles Konsist d'[architecture.md](architecture.md#garde-fous) et `ForbiddenApiMetaTest` ;
   - brancher `scripts/doc-check.sh` (déjà présent) dans la tâche `docCheck` ;
   - Kover ;
   - PIT configuré sur les deux modules.
7. **Trace :** `trace-v1.schema.json` (à partir de [data-formats.md §Trace](data-formats.md#trace)), `TraceSchemaTest` sur une trace écrite à la main dans `battle/infra-trace/src/test/resources/fixtures/minimal.jsonl`.
8. **CI :**
   - `ci.yml`, `quality.yml`, `integration.yml` et `visualizer.yml` ([tooling.md](tooling.md#ci-github-actions-ubuntu-latest-citrue)), dans l'image `dev`, avec des étapes sautées tant que les tâches correspondantes manquent ;
   - `:apps:cli:verifyGoldens` branchée sur `check`.
9. **Outillage agents :** vérifier que `scripts/check-env.sh` (le hook) passe ; pré-remplir `docs/battle/features/README.md` avec les 5 lignes des pages de J1 (`unit-lifecycle`, `melee-strike`, `ranged-shot`, `cleave-knockback`, `movement`), au statut « à écrire ».

**Critères de sortie :**
- `make check` vert en local et `./gradlew check` vert en CI, ainsi que `quality.yml` ;
- `ForbiddenApiMetaTest` vert ;
- `DeterminismTest`, `HashTest`, `RngTest` et `EndSystemTest` verts ([test-strategy.md](test-strategy.md#tests-nommés-obligatoires)) ;
- `TraceSchemaTest` vert.

---

## J1 — Bac à sable : bataille 100v100

| Stream | Branche | Périmètre d'écriture | Entrées | Livrables |
|---|---|---|---|---|
| **A — Combat** | `j1/a-combat` | `D/combat/**`, `D/rule/**` (nouvelles règles), `docs/battle/features/{unit-lifecycle,melee-strike,ranged-shot,cleave-knockback}.md` | J0 | Corps de `DecisionSystem`, `AbilitySystem`, `ProjectileSystem`, `DeathSystem` : [engine.md §5–7](engine.md#5-ia-stream-a--decisionsystem-deathsystem) ; leurs tests Unit/Domain ; les 4 pages de fonctionnalités |
| **B — Mouvement** | `j1/b-movement` | `D/spatial/**`, `D/movement/**`, `D/nav/**`, `D/fixtures/AsciiArena.kt`, `docs/battle/features/movement.md` | J0 | Corps de `SpatialSystem`, `MovementSystem` ; propriété de `NavGrid` (optimisation de `isValid` par la clearance) : [engine.md §8](engine.md#8-déplacements-stream-b--spatialsystem-movementsystem-fortlisabattledomainnav) ; `asciiArena` ; `CollisionTest` ; page `movement` |
| **C — Contenu** | `j1/c-content` | `battle/infra-content/**`, `data/units/**`, `data/arenas/**`, `data/scenarios/**`, et dans `apps/cli/src/test/**/CounterTest.kt` le seul retrait de `@Disabled` | J0 | Adaptateur `ContentCatalog` (YAML strict), `ModelValidator`, empreintes, 4 unités, `flat-small`, 5 scénarios ; `AllDataLoadsTest`, `StrictYamlTest` |
| **D — Application et headless** | `j1/d-headless` | `battle/application/**` (corps), `battle/infra-trace/**` (hors schéma), `apps/cli/**`, `data/goldens/**` | J0 ; A, B et C pour les goldens et les tests d'acceptation | `MatchSession`, cas d'usage, fakes des ports, `TraceSink`, lecture et écriture des replays, CLI complet, goldens, `DeterminismTest`, `MirrorTest` et `CounterTest` (CLI), `benchCheck`, fixtures générées dans `battle/infra-trace/src/test/resources/fixtures/` |
| **E — Visualiseur** | `j1/e-visualizer` | `visualizer/**` | schéma de trace (J0) | [visualizer.md](visualizer.md) |
| **F — Serveur** | `j1/f-server` | `apps/server/**` sauf `render/wsee/**` et `wsee.gradle.kts` | J0 ; D (session, fakes des ports) pour tout test qui fait tourner une session ; A, B et C pour la parité et la performance | `MatchRunner`, `RenderDriver`, `PlaceholderRenderer`, génération de l'arène, commandes ; tests serveur |
| **G — Spike WSEE** | `j1/g-wsee` | `apps/server/src/**/render/wsee/**`, `apps/server/wsee.gradle.kts` (coordonnées et dépôt Maven de WSEE, déclarés là et pas dans le catalogue), `docs/decisions/0015-*.md` et sa ligne dans `docs/decisions/README.md` | C4 ; F pour `RenderDriver` (d'ici là, un pilote de test dans `render/wsee/**`) | Un modèle animé (marche et attaque) piloté par `RenderDriver`. **ADR 0015**, au statut « Proposée » (l'humain l'accepte) : compatibilité avec la version épinglée, coût par tick pour 200 modèles à 8 os, qualité de l'API ; si le verdict est négatif, le plan d'un renderer maison |
| **H — Modèles** | `j1/h-models` | `assets/**`, la ligne `requireModels` de `gradle.properties` | — | 4 `.bbmodel` de 6 à 10 os. Chacun a les clips `idle`, `walk`, `hit`, `death` et **son** clip d'attaque (`slash` pour footman, `shoot` pour archer, `thrust` pour pikeman, `smash` pour troll), qui dure au moins `windupTicks / 20` s ; puis `requireModels=true` |

**Fichiers partagés :**
- `gradle/libs.versions.toml`, `.github/workflows/**`, `settings.gradle.kts` et `build-logic/` appartiennent à J0. Un stream qui doit les changer le fait dans une PR `build: …` séparée et minimale, fusionnée avant sa PR principale.
- **En ajout seul, par tout stream :** `docs/ubiquitous-language.md` (nouvelles lignes), `docs/battle/features/README.md` (la ligne de sa page, dont il change le statut), `D/tuning/Tuning.kt` (nouvelles constantes), `config/pitest/` (exclusions justifiées, et retrait de ses propres exclusions « until stream X »), `architecture-tests/**` (nouvelles règles, sans affaiblir les existantes). Les conflits se règlent au rebase.
- `data/goldens/**` : tout stream peut les régénérer, mais seulement selon [test-strategy.md §Goldens](test-strategy.md#goldens).

**Parallélisme :**
- A, B, C, E, G et H démarrent dès la fin de J0.
- D et F démarrent aussi : ils s'appuient sur les testFixtures et sur des fakes tant que C n'a pas fusionné.
- A et B ne partagent que `D/core/**`, qui est figé.
- **Test qui dépend d'un stream non fusionné :** on le commite avec `@Disabled("needs stream X: <raison>")`, on le signale dans la PR, et c'est le stream qui fusionne en dernier qui le réactive (en retirant seulement l'annotation, même hors de son périmètre). Les critères de sortie de J1 interdisent tout `@Disabled`.

**Équilibrage :** C livre en deux PR : `j1/c-content` (fusionnée en premier), puis `j1/c-balance` après la fusion de A, B et D. Cette seconde PR ajuste `data/units/**`, régénère les goldens et retire `@Disabled` de `CounterTest`.

**Ordre de fusion conseillé :** C (content) → A et B → D → C (balance) → F → G → H. E fusionne quand il est prêt.

**Critères de sortie de J1 :**
- `./gradlew check` vert ; à partir de la PR de D, `verifyGoldens` échoue si un scénario n'a pas de golden ;
- tous les tests nommés de [test-strategy.md](test-strategy.md#tests-nommés-obligatoires) sont verts, et `grep -rn "@Disabled" --include=*.kt battle apps` ne renvoie rien ;
- `:apps:cli:benchCheck` et `ServerPerfTest` respectent l'[ADR 0013](decisions/0013-cible-100v100.md) avec `PlaceholderRenderer` ;
- le seuil de mutation de l'[ADR 0017](decisions/0017-methode-de-travail.md) est atteint ;
- l'ADR 0015 est écrit (« Proposée ») et accepté par l'humain ;
- les 5 pages de fonctionnalités de J1 existent et passent `docCheck` ([feature-doc](../.claude/skills/feature-doc/SKILL.md)) ;
- session de ressenti : `mixed-20v20` concorde en jeu et dans le visualiseur.

---

## Jalons suivants (à spécifier avant de les commencer)

| Jalon | Contenu |
|---|---|
| **J2 — Placement et « juice »** | `PlaceUnit` et `RemoveUnit`, `MatchDefinition.players` ; hotbar et silhouette fantôme ; budget ; pack de ressources ; reculs, morts, particules, sons ; écran de réglages |
| **J3 — Terrain** | Relief et étages, table des blocs, ligne de vue (murs, eau, échelles, dessus des murs et A* sont faits, [ADR 0025](decisions/0025-terrain-et-chemins.md) et [ADR 0029](decisions/0029-hauteur-echelles-et-nage.md)), test de cohérence entre grille et monde |
| **J4 — Équilibrage** | `cli balance`, graphiques, premier héros à capacités |
| **J5 — Castle Fight** | Contexte `lobby` ; voies et flow fields (le parallélisme fera l'objet d'un ADR) ; château, économie, 2v2 ; une instance par partie ; IA adverse ; événements d'intégration |
| **J6 — Univers** | Factions, noms, direction artistique |

## Questions ouvertes

| Question | À trancher avant |
|---|---|
| Pack de ressources, authentification | J2 |
| Licence ; hébergement ; univers | publication ; J5 ; J6 |
