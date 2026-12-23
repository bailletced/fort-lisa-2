# Outillage (normatif)

## Arborescence

```
fort-lisa/
  settings.gradle.kts  build.gradle.kts  gradle.properties  gradle/libs.versions.toml
  build-logic/                      conventions Gradle (plugins kotlin, detekt, kover, pitest)
  config/detekt/{detekt.yml,domain.yml}  config/pitest/
  battle/
    domain/          :battle:domain          fortlisa.battle.domain.{api,def,core,rule,math,random,hash,tuning,combat,movement,spatial,nav}
    application/     :battle:application     fortlisa.battle.application.{reader,port,replay,session,usecase}
    infra-content/   :battle:infra-content   fortlisa.battle.infra.content
    infra-trace/     :battle:infra-trace     fortlisa.battle.infra.trace
  apps/
    cli/             :apps:cli               fortlisa.apps.cli
    server/          :apps:server            fortlisa.apps.server, .render, .render.wsee
  architecture-tests/ :architecture-tests    fortlisa.architecture
  visualizer/        app Vite (hors Gradle)
  scripts/           doc-check.sh, check-env.sh
  data/  assets/  docs/  .claude/  .github/workflows/
```

- **Groupe** `dev.fortlisa`. La version est dans `gradle.properties` (`version=0.1.0`), qui contient aussi `requireModels=false`.
- **Versions :** J0 déclare dans `gradle/libs.versions.toml` **toutes** les bibliothèques du tableau ci-dessous, chacune sur sa dernière version stable, et consigne ces choix dans l'ADR 0014. Le JDK est celui qu'exige Minestom (la machine de développement a le JDK 21 : vérifier).
- `battle/domain` publie des **testFixtures** (plugin `java-test-fixtures`) : `fortlisa.battle.domain.fixtures.TestDefinitions` (`duel()`, `mixed()`), écrits par J0.
- `battle/application` publie des **testFixtures** : les fakes des ports (`InMemoryContentCatalog`, `RecordingTraceSink`, `InMemoryReplayStore`), écrits par D.

## Dépendances autorisées

Toute dépendance hors de cette liste demande un ADR. Le graphe Gradle **est** la première frontière d'architecture : un module ne peut compiler qu'avec ce qui est listé ici.

| Module | Principal | Tests |
|---|---|---|
| `:battle:domain` | stdlib Kotlin | JUnit 5, kotlin-test |
| `:battle:application` | `:battle:domain` | JUnit 5, kotlin-test, testFixtures du domaine |
| `:battle:infra-content` | `:battle:application`, `:battle:domain`, kotlinx-serialization-core et json, kaml | JUnit 5, kotlin-test, testFixtures de `:battle:domain` |
| `:battle:infra-trace` | `:battle:application`, `:battle:domain`, kotlinx-serialization-json | JUnit 5, kotlin-test, json-schema-validator (networknt), testFixtures de `:battle:domain` |
| `:apps:cli` | les quatre modules `battle`, clikt | JUnit 5, kotlin-test, testFixtures de `:battle:application` |
| `:apps:server` | les quatre modules `battle`, Minestom, slf4j + logback ; WSEE via `apps/server/wsee.gradle.kts` (stream G) | JUnit 5, kotlin-test, `net.minestom:testing`, testFixtures de `:battle:application` |
| `:architecture-tests` | — | Konsist, JUnit 5, `gradleTestKit()` |
| outillage (`build-logic`) | detekt + detekt-formatting, Kover, `info.solidsoft.pitest` | — |
| `visualizer/` | three, Vite, TypeScript strict | Vitest, ajv |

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

## Tâches Gradle

| Tâche | Contenu | Dans `check` |
|---|---|---|
| `test` | tests de chaque module | oui |
| `detektMain` (avec résolution de types) | règles générales et formatage ; `domain.yml` en plus sur `:battle:domain` | oui |
| `:architecture-tests:test` | Konsist et `ForbiddenApiMetaTest` | oui |
| `docCheck` | `scripts/doc-check.sh` : chaque page `docs/*/features/*.md` a une section « Points d'entrée », et chaque identifiant entre backticks commençant par une majuscule dans cette section (nom de classe seul, sans membre) existe dans les sources | oui |
| `:apps:cli:verifyGoldens` | `verify data/goldens/*.replay.json` (réussit s'il n'y en a aucun) | oui |
| `:apps:cli:regenerateGoldens` | `golden` pour chaque scénario | non |
| `:apps:cli:benchCheck` | `bench --scenario stress-100v100`, seuil selon l'[ADR 0013](decisions/0013-cible-100v100.md) (seuil CI si la variable `CI=true`) | non |
| `:apps:server:integrationTest` | tests d'intégration et de performance du serveur | non |
| `pitest` (`:battle:domain`, `:battle:application`) | mutation testing des tests unitaires ([test-strategy.md](test-strategy.md#mutation-testing)) | non |
| `koverXmlReport` | couverture | non |
| `qa` | `detektMain`, `:architecture-tests:test`, `docCheck` (l'analyse statique seule, rapide) | — |
| `:apps:server:run` | serveur local hors ligne, port 25565 | — |

## CI (GitHub Actions, `ubuntu-latest`, `CI=true`)

J0 crée ces trois workflows. Une étape dont la tâche n'existe pas encore est sautée (`if: hashFiles(...)`).

| Workflow | Déclencheur | Jobs (en parallèle) |
|---|---|---|
| `ci.yml` | push, PR | `qa` (`./gradlew qa`) · `test` (`./gradlew test :apps:cli:verifyGoldens koverXmlReport`, rapport de couverture en artefact) · `dependency-review` (`actions/dependency-review-action`, sur les PR ; sauté si le dépôt est privé sans GitHub Advanced Security) |
| `integration.yml` | PR | `server` (`:apps:server:integrationTest`) · `bench` (`:apps:cli:benchCheck`) · `mutation` (`pitest`, bloquant au seuil de l'[ADR 0017](decisions/0017-methode-de-travail.md)) ; les rapports sont publiés en artefacts |
| `visualizer.yml` | PR qui touche `visualizer/**` ou `battle/infra-trace/src/**` | `npm ci && npm run build && npm test` |

Sur `main`, un job `metrics` de `ci.yml` lance `pitest` et `:apps:cli:benchCheck`, puis publie un artefact `qa-metrics.json` (couverture, score de mutation, temps du bench).
