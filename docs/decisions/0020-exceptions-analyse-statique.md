# 0020 — Exceptions aux règles d'analyse statique posées par J0

**Statut :** Acceptée (2026-12-23).

## Contexte
La règle 10 de CLAUDE.md et l'[ADR 0019](0019-analyse-statique.md) interdisent toute suppression sans ADR. J0 en a besoin de quelques-unes, toutes causées par un contrat ou par un stub. Chacune est commentée là où elle vit.

## Décision
| Outil | Exception | Portée | Raison | Fin |
|---|---|---|---|---|
| detekt `LongParameterList` | exclus | `core/World.kt`, `core/Projectile.kt` | Leurs constructeurs sont fixés par [contracts.md C1b](../contracts.md) | changement de contrat |
| detekt `UnusedParameter` | exclus | `battle/application/src/main/**` | Les signatures C5 ont des corps `TODO("stream D")` | stream D la retire |
| detekt `TooManyFunctions` | exclus | `math/EngineMath.kt` | `EngineMath` porte les 12 fonctions d'[engine.md §3.3](../engine.md#33-enginemath-et-rng) | — |
| PIT | `avoidCallsTo kotlin.jvm.internal`, membres générés et accesseurs exclus | tous les modules mutés | Bruit du bytecode Kotlin ([config/pitest/README.md](../../config/pitest/README.md)) | — |
| Garde « conteneur » (ADR 0018) | levé par `FORTLISA_CONTAINER=1` | job `codeql` de `quality.yml` | CodeQL trace le compilateur Kotlin et ne peut pas le faire à travers `docker run` : ce job compile sur le runner avec le même JDK (Temurin 25) | quand CodeQL saura tracer un build conteneurisé |
| zizmor `self-repository` | désactivée | `.github/zizmor.yml` | La syntaxe `$/` qu'elle propose est refusée par actionlint 1.7.12 | quand actionlint accepte `$/` |
| Dependency verification | `trusted-artifacts` : `*-sources.jar`, `*-javadoc.jar`, sources de Gradle (`gradle:gradle`) | `gradle/verification-metadata.xml` | Téléchargés par l'import IDE (Qodana, IntelliJ), jamais exécutés | — |
| Qodana `UnusedSymbol` | exclue | tout le dépôt | L'API publique des contrats (C4, C5) n'est utilisée que par les streams suivants et entre modules ; le code mort est déjà traqué par detekt (privés), dependency-analysis (modules) et knip (visualiseur) | — |
| Qodana `ReplaceManualRangeWithIndicesCalls` | exclue | `battle/domain/src/main` | Son correctif itère par `Iterator` : la boucle chaude itère par index | — |
| Qodana `DestructuringDeclaration` | exclue | tout le dépôt | La déstructuration d'une data class est positionnelle : sur les types larges (traces, replays, décisions) elle cache quel champ est lequel ; un accès nommé reste lisible et résiste à l'ajout d'un champ | — |
| Qodana `FunctionName`, `UnstableApiUsage` | exclues | `apps/server/src/integrationTest` | L'import Gradle de Qodana ne marque pas ce source set comme tests : ses noms de test entre backticks et ses mesures (encodage des paquets, API interne de Minestom) y sont traités comme du code de production | quand l'import reconnaît le source set |
| Qodana `UnstableApiUsage` | exclue | `settings.gradle.kts` des deux builds | La gestion des dépôts dans les scripts de settings est la configuration recommandée par Gradle, encore marquée `@Incubating` | quand Gradle la stabilise |
| Qodana `exclude`, gitleaks `allowlist` | dossiers exclus | `build/`, `.gradle/`, `.kotlin/`, `node_modules/` | Sorties de build et caches, pas des sources | — |
| PIT | `fortlisa.battle.application.*` exclu | `:battle:application` | Rien à muter avant D | stream D la retire |

## Conséquences
Une nouvelle exception demande un nouvel ADR, ou une ligne de plus dans celui-ci par une PR `build: …` qui le remplace.

## Alternatives écartées
- **Relever les seuils globalement** (`LongParameterList`) : affaiblirait la règle partout pour deux classes.
