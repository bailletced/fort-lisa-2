# Outillage (normatif)

## Arborescence

```
fort-lisa/
  settings.gradle.kts  build.gradle.kts  gradle.properties  gradle/{libs.versions.toml,verification-metadata.xml}
  compose.yaml  Makefile  qodana.yaml  .gitleaks.toml  .editorconfig  .dockerignore
  docker/dev/Dockerfile             image de tout l'outillage (ADR 0018)
  build-logic/                      conventions Gradle (plugins kotlin, detekt, kover, pitest, dependency-analysis)
  config/detekt/{detekt.yml,domain.yml}  config/pitest/
  battle/
    domain/          :battle:domain          fortlisa.battle.domain.{api,def,core,rule,math,random,hash,tuning,combat,movement,spatial,nav}
    application/     :battle:application     fortlisa.battle.application.{reader,port,replay,session,usecase}
    infra-content/   :battle:infra-content   fortlisa.battle.infra.content
    infra-trace/     :battle:infra-trace     fortlisa.battle.infra.trace
  apps/
    cli/             :apps:cli               fortlisa.apps.cli
    server/          :apps:server            fortlisa.apps.server, .arena, .chat, .command, .debug, .render, .render.wsee, .runner, .siege, .dwelling
  architecture-tests/ :architecture-tests    fortlisa.architecture
  visualizer/        app Vite (hors Gradle)
  scripts/           dc, ci-run, preflight, qodana, refresh-verification, down-idle, prune-worktrees, bbview.mjs, doc-check.sh, check-env.sh, lint-infra.sh, qa-metrics.sh, lib/, hooks/, tests/
  data/  assets/  docs/  .claude/  .github/workflows/
```

- **Groupe** `dev.fortlisa`. La version est dans `gradle.properties` (`version=0.1.0`), qui contient aussi `requireModels=true` depuis le stream H ; `-PrequireModels=false` le désactive pour une commande (un `.bbmodel` manquant n'est plus alors qu'un avertissement).
- **Versions :** J0 déclare dans `gradle/libs.versions.toml` **toutes** les bibliothèques du tableau ci-dessous, chacune sur sa dernière version stable (exceptions : detekt 2 en alpha, [ADR 0019](decisions/0019-analyse-statique.md), et Kotlin 2.4 tant que CodeQL n'analyse pas 2.5, [ADR 0014](decisions/0014-versions-retenues.md)), et consigne ces choix dans l'ADR 0014. Le JDK est celui qu'exige Minestom : **25** (vérifié le 2026-12-23 sur Minestom `2026.12.17a-26.4.1`), en toolchain Gradle pour tous les modules.
- **Une dépendance n'est déclarée que par le module qui l'utilise** : le tableau est un plafond, `buildHealth` refuse une dépendance déclarée mais inutilisée. Chaque stream ajoute les siennes avec le code qui s'en sert.
- **Vérification :** `gradle/verification-metadata.xml` liste la somme sha256 de chaque artefact. Après un ajout ou une montée de version, une fois l'ensemble des dépendances arrêté : `scripts/refresh-verification` depuis l'hôte ([§Préflight](#préflight)), dans la même PR `build: …`. Les commentaires du fichier sont conservés (une ligne de commentaire reste devant la ligne qui la suivait).
- **Auto-correction du formatage :** `./gradlew detektMain detektTest -PdetektAutoCorrect`.
- `battle/domain` publie des **testFixtures** (plugin `java-test-fixtures`) : `fortlisa.battle.domain.fixtures.TestDefinitions` (`duel()`, `mixed()`), écrits par J0.
- `battle/application` publie des **testFixtures** : les fakes des ports (`InMemoryContentCatalog`, `RecordingTraceSink`, `InMemoryReplayStore`), écrits par D.

## Docker ([ADR 0018](decisions/0018-docker.md))

Toutes les commandes de ce document (`./gradlew …`, `npm …`) s'exécutent **dans le conteneur `dev`**. Depuis l'hôte :

| Commande hôte | Effet |
|---|---|
| `scripts/dc <cmd…>` | exécute `<cmd>` dans le service `dev` (démarré au besoin, gardé allumé), dans le dossier qui correspond au dossier courant ; sans TTY si l'entrée n'est pas un terminal |
| `make check` · `make qa` · `make test` | `scripts/dc ./gradlew check` (resp. `qa`, `test`) |
| `make server` | service `server` : `./gradlew :apps:server:run`, port `${FORTLISA_MC_PORT:-25565}` |
| `make viz` | service `viz` : `npm run dev -- --host 0.0.0.0` dans `visualizer/`, port `${FORTLISA_VIZ_PORT:-5173}` |
| `make shell` · `make down` · `make image` | shell dans `dev` ; arrêt des services ; reconstruction de l'image |
| `make down-idle [MINUTES=30]` | arrête le conteneur `dev` de chaque worktree qu'aucune commande `scripts/dc` n'a utilisé depuis `MINUTES` minutes (jamais pendant une commande en cours : build, `make shell`) ; le prochain `scripts/dc` le redémarre |
| `make prune-worktrees [DRY_RUN=1]` | supprime les conteneurs et les volumes de cache (`gradle-cache`, `server-gradle-cache`, `viz-node-modules`, environ 2 Go par worktree) des worktrees qui n'existent plus, que `git worktree remove` laisse dans Docker ; jamais les caches partagés ni un worktree existant ; `DRY_RUN=1` les liste seulement |
| `make preflight` · `make hooks` | [§Préflight](#préflight) |
| `make stage-pr` · `make stage-prototype` | étape de la branche courante, gardée dans sa configuration git : [§Rythme des vérifications](#rythme-des-vérifications) |
| `make test-scripts` | tests des scripts de l'hôte (`scripts/tests/pace-test.sh`), avec un faux `docker` ; la CI les lance dans le job `qa` |

- `docker/dev/Dockerfile` : base `eclipse-temurin:25-jdk-noble` et Node 22 (copié depuis `node:22-bookworm-slim`), toutes deux épinglées par digest ; shellcheck, hadolint, actionlint, gitleaks en versions épinglées ; `ENV FORTLISA_CONTAINER=1`, `GRADLE_USER_HOME=/cache/gradle`, `npm_config_cache=/cache/npm`. Pas d'utilisateur figé dans l'image : `compose.yaml` lance les services avec l'UID et le GID de l'hôte (`HOST_UID`, `HOST_GID`, posés par `scripts/dc`), pour que les fichiers créés appartiennent à l'utilisateur.
- `compose.yaml` : le dépôt est monté sur `/workspace` ; volumes du cache Gradle (un par projet compose : les verrous de Gradle ne traversent pas les conteneurs), `fortlisa-npm-cache` (partagé), et `node_modules` du visualiseur (propre au projet compose). Le nom du projet compose dérive du dossier : chaque worktree a ses conteneurs.
- `settings.gradle.kts` échoue avec « Run Gradle in the dev container: scripts/dc ./gradlew … (ADR 0018) » si `FORTLISA_CONTAINER` ≠ `1`, sauf si la propriété système `idea.sync.active` vaut `true` (synchronisation de l'IDE).
- **Deux builds à la fois** ([ADR 0023](decisions/0023-cache-de-build-partage.md)) : avant tout `./gradlew`, `scripts/dc` prend l'un des `FORTLISA_GRADLE_SLOTS` (2) jetons de la machine, communs à tous les worktrees (répertoires `gradle-<n>` sous `fortlisa-gradle-locks/` du dossier temporaire de l'utilisateur, ou `FORTLISA_LOCK_DIR`) ; un troisième build attend en affichant qui tient les jetons, et le jeton d'un processus mort est repris. `gradle.properties` dimensionne un build pour que deux tiennent dans la VM Docker (12 Go, 8 CPU) et explique ce calcul : aucune option de mémoire ou de workers ne se passe à la main. Un daemon inactif s'arrête après 20 minutes.
- **Cache de build partagé** ([ADR 0023](decisions/0023-cache-de-build-partage.md)) : `org.gradle.caching=true`, et le conteneur `dev` place le cache local dans le volume `fortlisa-gradle-build-cache`, commun à tous les worktrees (`FORTLISA_BUILD_CACHE`, lu par `settings.gradle.kts`) : une tâche construite dans un worktree sort `FROM-CACHE` dans les autres.

## Rythme des vérifications

`scripts/lib/pace.sh` fait respecter à un agent la section « Verification pace » de `CLAUDE.md`. Il est lu par `scripts/dc`, `scripts/qodana`, `scripts/preflight` et `scripts/refresh-verification`, par où passent toutes les vérifications ([ADR 0033](decisions/0033-rythme-des-verifications.md)), plutôt que par un hook de Claude Code : un hook ne voit que le texte de la commande, il laisserait passer un script et refuserait la simple lecture d'un rapport `pitest`.

| Règle | Pour qui |
|---|---|
| `pitest`, Qodana, `make preflight` et `scripts/refresh-verification` (qui lance toutes les suites) sont refusés tant que la branche n'est pas à l'étape PR (`make stage-pr`) | un agent (`CLAUDECODE=1`) |
| Une suite entière (`check`, `test`, `qa`, `integrationTest`…) déjà verte sur exactement les mêmes fichiers est sautée, avec un message et le code 0 ; `check` couvre `test`, `qa`, `docCheck` et `verifyGoldens`. Une commande avec `--tests`, `-P…` ou une autre tâche, ou lancée depuis un sous-dossier ou par `bash -c`, tourne toujours | un agent |
| Un seul build `scripts/dc` à la fois par worktree : le second attend (Qodana et `refresh-verification` travaillent sur une copie) | tout le monde |

`FORTLISA_PACE=off <commande>` lève les deux premières règles pour une commande. Les suites vertes sont notées dans `fortlisa-green`, dans le dossier git du worktree. La CI n'utilise pas ces scripts : elle passe toujours tout.

## Préflight

`make preflight` (`scripts/preflight`, depuis l'hôte) passe en local, dans Docker, ce que la CI ne refuserait qu'après un push. Ses étapes s'enchaînent l'une après l'autre, jamais en même temps. Les changements se mesurent depuis la base commune avec `origin/main` (`FORTLISA_PREFLIGHT_BASE`), arbre de travail et fichiers nouveaux compris. Il échoue si une étape échoue, et finit par un résumé avec la durée de chaque étape. `./gradlew check` reste à part (Definition of Done).

| Étape | Quand | Contenu |
|---|---|---|
| Qodana | toujours | `scripts/qodana` : l'image `jetbrains/qodana-jvm-community` de `qodana.yaml`, épinglée par digest, sur une copie propre de l'arbre de travail ; aucun problème toléré, comme en CI ; résultats dans `build/qodana/` (`qodana.sarif.json`, `report/`) ; sautée avec un message si Docker ne peut pas la lancer. Son Gradle home reste dans le volume `fortlisa-qodana-gradle-home` (les caches de l'IDE, eux, repartent de zéro comme en CI). Plus lourde qu'un build, elle prend tous les jetons Gradle et tourne donc seule |
| Vérification des dépendances | `gradle/libs.versions.toml`, un `*.gradle.kts` ou `gradle/wrapper/` a changé | `scripts/refresh-verification` ; échoue s'il manquait des entrées (le fichier régénéré est en place, à relire et commiter) |
| Workflows | `.github/workflows/` a changé | `actionlint`, puis `zizmor` (image épinglée, audits hors ligne) |

`scripts/refresh-verification [tâches…]` régénère `gradle/verification-metadata.xml` comme la CI en a besoin : un build local en oublie, car une configuration résolue à la configuration est sautée quand le cache de configuration sert, et une tâche `UP-TO-DATE` ou `FROM-CACHE` ne résout pas les siennes. Il lance donc `--write-verification-metadata sha256` sur une copie propre de l'arbre de travail, sans cache de configuration ni de build, avec un seul worker (sinon la mémoire d'un jeton ne suffit pas), dans un Gradle home à lui (volume `fortlisa-verification-gradle-home`, gardé d'une fois sur l'autre pour ne pas tout retélécharger), avec par défaut les tâches de tous les jobs Gradle de la CI (`check pitest koverXmlReport :apps:server:integrationTest`). Gradle ajoute les entrées manquantes et garde les autres : dans ce Gradle home déjà rempli, il ne relit pas les POM parents et les BOM des modules en cache, et un fichier refait de zéro perdrait des entrées dont la CI a besoin (une entrée devenue inutile ne gêne pas). Les commentaires du fichier sont remis, puis le diff s'affiche ; journal dans `build/refresh-verification/gradle.log`. Si le build échoue, le fichier n'est pas touché : un build interrompu n'a résolu qu'une partie du graphe.

`make hooks` installe, sur demande seulement, `scripts/hooks/pre-push` dans les hooks du dépôt (communs à tous ses worktrees) : chaque `git push` lance alors `make preflight` (`git push --no-verify` pour passer outre une fois).

## Modèles Blockbench ([ADR 0021](decisions/0021-rendu-blockbench-devtools.md))

`node scripts/bbview.mjs render assets/models/footman.bbmodel --anim slash --time 0.4 --out /tmp/f.png` rend un modèle dans le vrai Blockbench (sur l'hôte, hors Docker), à n'importe quel instant d'un clip ; `frames` découpe un clip en images, `eval` donne l'API JavaScript de Blockbench pour construire ou modifier un modèle, `save` l'écrit.

`node assets/models/build-models.mjs light quencher` régénère des modèles d'unité, dans Blockbench ; `node assets/held/build-held.mjs` régénère les armes tenues par les joueurs, sans Blockbench ([data-formats.md §Armes tenues](data-formats.md#armes-tenues-assetsheld)).

## Dépendances autorisées

Toute dépendance hors de cette liste demande un ADR. Le graphe Gradle **est** la première frontière d'architecture : un module ne peut compiler qu'avec ce qui est listé ici.

| Module | Principal | Tests |
|---|---|---|
| `:battle:domain` | stdlib Kotlin | JUnit 6, kotlin-test |
| `:battle:application` | `:battle:domain` | JUnit 6, kotlin-test, testFixtures du domaine |
| `:battle:infra-content` | `:battle:application`, `:battle:domain`, kotlinx-serialization-core et json, kaml | JUnit 6, kotlin-test, testFixtures de `:battle:domain` |
| `:battle:infra-trace` | `:battle:application`, `:battle:domain`, kotlinx-serialization-json, kotlinx-serialization-core | JUnit 6, kotlin-test, json-schema-validator (networknt), testFixtures de `:battle:domain` |
| `:apps:cli` | les quatre modules `battle`, clikt, Koin ([ADR 0022](decisions/0022-injection-de-dependances-koin.md)) | JUnit 6, kotlin-test, Koin (`CliTest`, `CliModuleTest`), testFixtures de `:battle:application` |
| `:apps:server` | les quatre modules `battle`, Minestom et l'API Adventure qu'il apporte (textes, sons, barre de boss), slf4j + logback, Koin ([ADR 0022](decisions/0022-injection-de-dependances-koin.md)), kotlinx-serialization-json ([ADR 0026](decisions/0026-modeles-de-loin.md)) ; WSEE via `apps/server/wsee.gradle.kts` (stream G) | JUnit 6, kotlin-test, `net.minestom:testing`, Koin (`ServerHarness`, `ServerModulesTest`), testFixtures de `:battle:application` |
| `:architecture-tests` | — | Konsist, JUnit 6, `gradleTestKit()` |
| outillage (`build-logic`) | detekt 2 + wrapper ktlint (`detekt-rules-ktlint-wrapper`), Kover, `info.solidsoft.pitest`, `com.autonomousapps.dependency-analysis` | — |
| `visualizer/` | three, Vite, TypeScript strict | Vitest, ajv ; lint : ESLint, typescript-eslint, Prettier, knip, dependency-cruiser |

Node 22 LTS (`visualizer/.nvmrc`). Pas de bibliothèque de mocks (mockk, Mockito) : voir [test-strategy.md](test-strategy.md#doublures).

## CLI (`:apps:cli`)

`./gradlew :apps:cli:run --args="…"`, ou `apps/cli/build/install/cli/bin/cli`. Options communes : `--data <dir>` (défaut `data`). Chaque sortie machine tient sur une ligne qui commence par un mot-clé en majuscules. Pour toutes les commandes, une erreur de contenu ou d'argument donne `ERROR <fichier|argument>: <message>` et le code de retour 2.

| Commande | Effet | Sortie ; code de retour |
|---|---|---|
| `run --scenario <id> [--seed <n>] [--trace <f.jsonl[.gz]>] [--debug] [--replay-out <f>]` | `RunBattle` | `RESULT winner=<red\|blue\|draw> reason=<…> tick=<n> hash=<hex>` ; 0 |
| `replay <f.replay.json> [--trace <f>] [--debug]` | `ReplayBattle` | même ligne ; 0 |
| `verify <f.replay.json>…` | `VerifyReplay` | par fichier : `OK <f>`, `WARN <f> engineVersion=<a>→<b>` (puis le verdict), `DIVERGED <f> tick=<n> expected=<hex> actual=<hex>` ou `FINGERPRINT_MISMATCH <f> <arena\|scenario\|content>` ; 1 si au moins un échec |
| `golden <scenario-id>` | `RunBattle`, puis écrit `data/goldens/<id>.replay.json` | `GOLDEN <f> endTick=<n> hash=<hex>` ; 0 |
| `bench --scenario <id> [--ticks 3600] [--warmup 3] [--runs 5]` | moteur seul, sans trace | `BENCH scenario=<id> ticks=<joués> ms_per_tick_median=<x>` ; 1 si moins de 1 000 ticks ont été joués |

## Serveur (`:apps:server`)

- **Démarrer :** `make server` lance le service `server` de `compose.yaml`, qui publie le port 25565 (`FORTLISA_MC_PORT` pour un autre port de l'hôte) et charge `mixed-20v20`. Des options passent par `ARGS` : `make server ARGS="-Pfortlisa.scenario=stress-100v100 -PrequireModels=false"` (de même `-Pfortlisa.data=<dir>`). `scripts/dc ./gradlew :apps:server:run` tourne dans `dev`, qui ne publie aucun port : on ne peut pas s'y connecter. Le service `server` a son propre Gradle home, distinct de celui de `dev` (partagé, il se bloquerait) ; pour qu'un premier lancement ne retélécharge ni ne recompile tout, il lit les dépendances déjà téléchargées par `dev` comme cache en lecture seule de Gradle (`GRADLE_RO_DEP_CACHE`, volume de `dev` monté en lecture seule) et partage le cache de build ([ADR 0023](decisions/0023-cache-de-build-partage.md)). Après un `make check` du même worktree, un premier `make server` ne télécharge plus que la distribution Gradle.
- **Modèles :** au démarrage, `WseeModelPack` convertit `assets/models/*.bbmodel` vers `run/wsee/`, et `HeldWeaponPack` y ajoute les armes de `assets/held/`. Avec `requireModels=true` (la valeur de `gradle.properties`), chaque unité est un modèle WSEE ; avec `-PrequireModels=false`, une unité sans `.bbmodel` reste un bloc de laine (`FallbackRenderer`, [ADR 0015](decisions/0015-verdict-spike-wsee.md#conséquences)).
- **Se connecter :** client Minecraft 26.4.1, multijoueur, serveur `localhost:${FORTLISA_MC_PORT:-25565}` (hors ligne : aucun compte vérifié). Les commandes sont celles d'[architecture.md §Serveur](architecture.md#serveur-minestom-appsserver) ; `/scenario load <id>` change de scénario en jeu, et `/trace record on` écrit dans `<dépôt>/run/traces/`.
- **Jouer le siège :** `make server ARGS=-Pfortlisa.scenario=last-keep`, puis la cloche (touche 9, clic droit). Les gestes sont dans [siege.md](battle/features/siege.md). De même pour la première demeure, `first-dwelling` ([dwelling.md](battle/features/dwelling.md)).
- **Pack de ressources, étape manuelle jusqu'à J2** ([ADR 0015 §Conséquences](decisions/0015-verdict-spike-wsee.md#conséquences)) : le serveur ne sert pas encore le pack. Copier `<dépôt>/run/wsee/resourcepack/` dans `resourcepacks/fortlisa/` du client, puis activer le pack. `WseeModelPack` y écrit le `pack.mcmeta` (format de pack 104.0, celui de `MinecraftConstants.RESOURCE_PACK_VERSION` dans Minestom 26.4.1 ; WSEE n'en écrit pas). Vérifié avec un client 26.4.1 réel le 2026-12-24 : les modèles s'affichent.

  Sans le pack, chaque os s'affiche avec l'item de base de WSEE (de la crème de magma) et chaque unité éloignée comme un item sans modèle. Recopier le pack chaque fois que les modèles ou leur conversion changent : les pages des modèles de loin en font partie ([ADR 0026](decisions/0026-modeles-de-loin.md)). Le journal du serveur rappelle le chemin au démarrage.

**Sortie du chat** (`ChatLines`, aux formats du CLI quand il en a un) :

| Ligne | Quand |
|---|---|
| `SCENARIO <id> seed=<n> [(replay)]` | une nouvelle session commence (chargement, reset, replay) |
| `RESULT winner=<red\|blue\|draw> reason=<…> tick=<n> hash=<hex>` | fin de la bataille |
| `REPLAY OK tick=<n> hash=<hex>` | fin d'un replay conforme à ses hashs attendus |
| `DIVERGED tick=<n> expected=<hex> actual=<hex>` | premier écart d'un replay (`actual` = 0 si le tick n'est pas atteint) |
| `FINGERPRINT_MISMATCH <arena\|scenario\|content>` | `/replay play` d'un replay enregistré sur un autre contenu : il n'est pas joué |
| `WARN engineVersion=<a>→<b>` | `/replay play` d'un replay d'une autre version du moteur : il est joué quand même |
| `TRACE <fichier>`, `TRACE stopped <fichier>`, `ERROR trace <fichier>: <raison>` (écriture impossible), `no trace active`, `TRACE not recorded: the battle has ended` | `/trace record on\|off` |
| `usage: /<commande> …` | une commande tapée sans les arguments qu'il lui faut (`/battle`, `/scenario`, `/replay`, `/trace`, `/debug`) |
| `ERROR <fichier\|sujet>: <message>` | contenu illisible, bloc d'arène inconnu, ou commande refusée : `/battle start` pendant un replay, `/battle` ou `/trace record on\|off` sans scénario chargé |

## Stress test

`make stress` cherche combien d'unités le serveur tient à 20 ticks par seconde (`ServerStressTest`). Il joue les 700 premiers ticks de batailles de plus en plus grandes, avec les armées de `stress-100v100` agrandies, et écrit une ligne `STRESS` par palier, puis le plus grand palier dans le budget de l'[ADR 0013](decisions/0013-cible-100v100.md) :

```
STRESS units=1600 renderer=wsee viewer=far ticks=700 mean_ms=10.0 p50_ms=9.2 p99_ms=24.1 max_ms=95.8 late_ticks=1 packets=16953 kbytes=567 encode_ms=4.6 budget=held
STRESS renderer=wsee viewer=far max_units_within_budget=1600
```

- `UNITS=200,1000,2000` choisit les paliers (total des deux armées, pair, de 200 à 2 000) ; par défaut `400,600,800,1000,1200`, en 2 minutes environ.
- `SCENARIO=stress-highlands` joue ce scénario de `data/` au lieu des armées de `stress-100v100` : 500 contre 500 sur une arène accidentée, avec tous les comportements : attaquer, avancer, tenir, riposter, fuir. `UNITS` est alors ignoré.
- `RENDERER=placeholder` remplace les modèles animés par des blocs de laine : le coût du moteur, à peu près seul.
- Les chiffres sont ceux de la machine : arrêter les autres charges avant, et ne comparer que des mesures d'une même machine. Le p99 tient à 7 ticks par palier, souvent des pauses du ramasse-miettes : relancer avant de conclure sur un palier limite. Aucun seuil ne fait échouer la commande.
- `VIEWER=melee` place le spectateur au-dessus du point de rencontre des armées. Par défaut (`far`), il est à plus de 32 blocs des unités, que le serveur anime alors un tick sur deux (`ShownUnit`) ; de près, il reçoit presque deux fois plus de paquets.
- `packets`, `kbytes` et `encode_ms` sont ce qu'un spectateur reçoit par tick, en moyenne sur 20 ticks répartis dans la bataille, sans compression. L'encodage n'est **pas** compris dans `mean_ms`, ni dans le verdict : le serveur le fait sur le fil de la connexion.
- Ni le réseau ni la fluidité du client ne sont mesurés, et il n'y a qu'un spectateur.

## Tâches Gradle

| Tâche | Contenu | Dans `check` |
|---|---|---|
| `test` | tests de chaque module | oui |
| `detektMain`, `detektTest` (avec résolution de types) | règles générales et formatage ; `domain.yml` en plus sur le `main` de `:battle:domain` | oui |
| `:architecture-tests:test` | Konsist et `ForbiddenApiMetaTest` | oui |
| `docCheck` | `scripts/doc-check.sh` : chaque page `docs/*/features/*.md` a une section « Points d'entrée », et chaque identifiant entre backticks commençant par une majuscule dans cette section (nom de classe seul, sans membre) existe dans les sources | oui |
| `:apps:cli:verifyGoldens` | `verify data/goldens/*.replay.json` ; échoue si un scénario de `data/scenarios/` n'a pas de golden | oui |
| `:apps:cli:regenerateGoldens` | `golden` pour chaque scénario | non |
| `:apps:cli:benchCheck` | `bench --scenario stress-100v100`, seuil selon l'[ADR 0013](decisions/0013-cible-100v100.md) (seuil CI si la variable `CI=true`) | non |
| `:apps:server:integrationTest` | tests d'intégration du serveur, sans les mesures marquées `@Tag("perf")` ou `@Tag("stress")` | non |
| `:apps:server:perfTest` | les seules mesures `@Tag("perf")` (`ServerPerfTest`, `WseeRendererPerfTest` : deux batailles 100v100 chacune), seuil de l'[ADR 0013](decisions/0013-cible-100v100.md) ; en CI sur chaque PR, en local sur demande | non |
| `:apps:server:stressTest` | `make stress` : combien d'unités le serveur tient ([§Stress test](#stress-test)) ; jamais en CI | non |
| `pitest` (`:battle:domain`, `:battle:application`) | mutation testing des tests unitaires ([test-strategy.md](test-strategy.md#mutation-testing)) | non |
| `koverXmlReport` | couverture | non |
| `buildHealth` | dependency-analysis : échoue sur toute dépendance inutilisée, non déclarée ou dans la mauvaise configuration | oui |
| `infraLint` | `scripts/lint-infra.sh` : shellcheck sur `scripts/**`, hadolint sur `docker/**/Dockerfile`, actionlint sur `.github/workflows/`, gitleaks sur les fichiers du dépôt, sans l'historique (`gitleaks dir`) | oui |
| `qa` | `detektMain`, `detektTest`, `:architecture-tests:test`, `docCheck`, `buildHealth`, `infraLint` (l'analyse statique seule, rapide) | — |
| `:apps:server:run` | serveur local hors ligne, port 25565 | — |

Avec le cache de build, une tâche dont les entrées n'ont pas changé sort `FROM-CACHE`, même dans un autre worktree ; seules les tâches sans sorties (`infraLint`, `docCheck`, `buildHealth`) et `:apps:cli:verifyGoldens` (relancée exprès à chaque fois) tournent toujours.

## CI (GitHub Actions, `ubuntu-latest`, `CI=true`)

J0 crée ces workflows. Une étape dont la tâche n'existe pas encore est sautée (`if: hashFiles(...)`). Les jobs Gradle et npm tournent dans l'image `dev` par `scripts/ci-run` (`docker run` avec l'UID du runner, le dépôt monté et un cache Gradle sur l'hôte). L'image est publiée par le workflow réutilisable `dev-image.yml` sur `ghcr.io/<owner>/<repo>/dev:<16 premiers caractères du hash de docker/dev/>` (construite seulement si l'étiquette n'existe pas), et les jobs la reçoivent épinglée par digest (`DEV_IMAGE`). Seul `codeql` compile sur le runner, avec Temurin 25 : CodeQL doit tracer le compilateur, ce qu'il ne peut pas faire à travers `docker run` ([ADR 0020](decisions/0020-exceptions-analyse-statique.md)). Les actions sont épinglées par SHA de commit, chaque workflow déclare des `permissions` minimales (zizmor le vérifie). Chaque job Gradle restaure et sauvegarde son propre cache (`gradle-<job>-<hash des scripts de build>`, repli sur tout cache `gradle-`), pour garder les dépendances que lui seul résout ; Gradle réessaie un téléchargement refusé (HTTP 429, 5xx) jusqu'à six fois (`gradle.properties`).

| Workflow | Déclencheur | Jobs (en parallèle après `image`) |
|---|---|---|
| `ci.yml` | push, PR | `qa` (`scripts/tests/pace-test.sh`, puis `./gradlew qa`) · `test` (`./gradlew test :apps:cli:verifyGoldens koverXmlReport`, rapport de couverture en artefact) · `dependency-review` (`actions/dependency-review-action`, sur les PR) |
| `quality.yml` | PR, push sur `main` | `qodana` (Qodana JVM Community, `qodana.yaml`, aucun problème toléré) · `codeql` (`java-kotlin`, build manuel `./gradlew assemble testClasses` sur le runner) · `zizmor` (workflows) · `lychee` (hors ligne : liens et ancres des `.md`) · `trivy` (`trivy fs`, vulnérabilités des dépendances, sévérité HIGH et plus) |
| `integration.yml` | PR | `server` (`:apps:server:integrationTest :apps:server:perfTest`) · `bench` (`:apps:cli:benchCheck`) · `mutation` (`pitest`, bloquant au seuil de l'[ADR 0017](decisions/0017-methode-de-travail.md)) ; les rapports sont publiés en artefacts |
| `visualizer.yml` | PR qui touche `visualizer/**` ou `battle/infra-trace/src/**` | `npm ci && npm run lint && npm run build && npm test` |

Sur `main`, un job `metrics` de `ci.yml` lance `pitest` et `:apps:cli:benchCheck`, puis publie un artefact `qa-metrics.json` (couverture, score de mutation, temps du bench).
