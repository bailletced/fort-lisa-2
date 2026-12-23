# 0019 — Outillage d'analyse statique

**Statut :** Acceptée (2026-12-23).

## Contexte
Les agents écrivent l'essentiel du code. Les frontières (DDD, couches, déterminisme) et la qualité doivent donc être vérifiées par des outils, sans baseline (règle 10 de CLAUDE.md), et le projet part de zéro : c'est le moment de tout brancher en bloquant.

## Décision
| Domaine | Outil | Bloquant |
|---|---|---|
| Compilateur Kotlin | `allWarningsAsErrors`, `-progressive` | oui, dans `test` et `qa` |
| Kotlin | detekt 2 avec résolution de types, règles ktlint (wrapper) ; `domain.yml` en plus sur `:battle:domain` | oui (`qa`) |
| Architecture | graphe Gradle + Konsist (`:architecture-tests`) | oui (`qa`) |
| Dépendances Gradle | dependency-analysis-gradle-plugin (`buildHealth`) : dépendances inutilisées, non déclarées ou mal portées | oui (`qa`) |
| Chaîne d'approvisionnement | Gradle dependency verification (`gradle/verification-metadata.xml`, sha256) | oui, à chaque build |
| Tests | Kover (couverture, informatif), PIT (ADR 0017) | PIT oui (`integration.yml`) |
| Inspections IntelliJ | Qodana JVM Community, sans baseline | oui (PR) |
| Infra | shellcheck (`scripts/`), hadolint (`docker/`), actionlint (workflows), gitleaks (secrets) : tâche `infraLint` | oui (`qa`) |
| Workflows | zizmor (sécurité des GitHub Actions) | oui (CI) |
| Docs | lychee hors ligne (liens et ancres de `docs/`, `README.md`, `CLAUDE.md`), `docCheck` | oui (CI, `qa`) |
| Sécurité | CodeQL (`java-kotlin`, dépôt public), Trivy (dépendances), dependency-review | oui (CI) |
| Visualiseur | `tsc` strict (`noUncheckedIndexedAccess`, `exactOptionalPropertyTypes`), ESLint + typescript-eslint `strictTypeChecked`, Prettier, knip (code et dépendances morts), dependency-cruiser (frontières entre dossiers) | oui (`npm run lint`) |

- detekt 2 n'existe qu'en alpha, mais detekt 1.23 n'analyse pas le Kotlin et le JDK que Minestom impose (ADR 0014) : on accepte l'alpha, épinglée, et on passe à la version stable dès sa sortie.
- Toute suppression (`@Suppress`, `// eslint-disable`, `# shellcheck disable`, exclusion Qodana) demande un ADR.

## Conséquences
- `./gradlew qa` reste la commande rapide d'analyse statique ; la CI ajoute Qodana, CodeQL, zizmor, lychee et Trivy, plus lents ou propres à GitHub.
- Ajouter une dépendance impose de régénérer `verification-metadata.xml` dans la même PR `build: …`.

## Alternatives écartées
- **SonarQube / SonarCloud** : un service externe de plus, redondant avec detekt + Qodana.
- **ArchUnit** : Konsist lit le Kotlin source (noms, imports, suffixes) plus directement.
- **Biome pour le visualiseur** : plus rapide, mais ses règles typées couvrent moins que typescript-eslint `strictTypeChecked`.
- **ktfmt** : redondant avec les règles ktlint de detekt.
