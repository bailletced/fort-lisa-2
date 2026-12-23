# 0017 — Méthode de travail : XP, revue automatique, tests par comportement

**Statut :** Acceptée (2026-12-22).

## Décision
- **Extreme programming :** de petits pas, chacun apporte de la valeur et laisse `./gradlew check` vert. Un bug commence par un test qui le reproduit.
- **Branches :** `j0/foundations`, `j<n>/<lettre>-<slug>` (stream), `feat/…`, `fix/…`, `contract/<slug>` (changement de contrat), `build/<slug>` (fichiers de build partagés).
- **Commits :** Conventional Commits en anglais, `type(scope): summary`, 72 caractères au plus, types `feat`, `fix`, `refactor`, `test`, `docs`, `build`, `ci`, `chore`, `perf` ; un changement de contrat est un commit `refactor(<scope>)` ou `feat(<scope>)` dont la PR est titrée `contract: …`, et un changement de build partagé est un commit `build(build)` dans une PR titrée `build: …` ; scope parmi `battle-domain`, `battle-app`, `infra-content`, `infra-trace`, `cli`, `server`, `visualizer`, `data`, `docs`, `build`, `ci`, `agents`. En session interactive, l'agent propose le message et l'humain commite. En stream délégué, l'agent commite sur sa branche et ouvre une PR, sans jamais fusionner.
- **Revue :** un travail terminé passe par le skill `auto-review` (relecteurs neufs en lecture seule, notés sur 20, jusqu'à 17 sur chaque point, 3 tours au plus).
- **Tests :** [test-strategy.md](../test-strategy.md), soit un comportement testé à un seul niveau, des vérifications d'état, des fakes et pas de mocks.
- **Mutation testing (PIT)** sur `:battle:domain` et `:battle:application`. Seuil bloquant au J1 : **`mutationThreshold = 90`** dans le plugin Gradle `info.solidsoft.pitest` (PIT ≥ 1.15 : mutants tués / mutants générés, mutants non couverts inclus), avec `timestampedReports = false`. Objectif : 100 %. Chaque exclusion est justifiée dans `config/pitest/`.
- **Documentation vivante :** une page par fonctionnalité dans `docs/<contexte>/features/` (skill `feature-doc`), mise à jour dans le même commit que le code, et vérifiée par `docCheck`. Les noms viennent de [ubiquitous-language.md](../ubiquitous-language.md).

## Conséquences
- Chaque stream livre son code, ses tests, sa page de fonctionnalité et une revue notée.
- Le seuil de 90 % tient compte du bruit du bytecode Kotlin. On le relève quand les exclusions sont stabilisées.
