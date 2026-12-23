# 0014 — Versions retenues

**Statut :** Acceptée (2026-12-23).

## Contexte
J0 fige l'outillage ([tooling.md](../tooling.md)) : chaque bibliothèque sur sa dernière version stable au 2026-12-23. Les versions vivent dans `gradle/libs.versions.toml` et `docker/dev/Dockerfile` ; cet ADR garde les choix qui ne vont pas de soi.

## Décision
| Élément | Version | Remarque |
|---|---|---|
| JDK | 25 (Temurin, image épinglée par digest) | Exigé par Minestom `2026.12.17a-26.4.1` (`org.gradle.jvm.version = 25`) |
| Gradle | 9.9.4 (somme sha256 de la distribution épinglée dans le wrapper) | — |
| Kotlin | 2.4.21 | CodeQL n'analyse pas encore Kotlin 2.5 (versions < 2.4.30). detekt 2.0.0-alpha.8, construit sur 2.5, analyse ce code sans souci. Passer à 2.5 dès que CodeQL le suit |
| Minestom, `net.minestom:testing` | 2026.12.17a-26.4.1 | Minecraft 26.4.1 |
| detekt + wrapper ktlint | 2.0.0-alpha.8 | Seule exception à « stable » : detekt 1.23 n'analyse ni Kotlin 2.5 ni le JDK 25 ([ADR 0019](0019-analyse-statique.md)) |
| Konsist | 0.18.1 | La 1.0 n'existe qu'en bêta |
| JUnit | 6.1.3 (BOM) | Successeur de JUnit 5, même API Jupiter ; remplace « JUnit 5 » dans le tableau des dépendances |
| PIT / plugin Gradle / plugin JUnit | 1.31.1 / 1.19.0 / 1.2.3 | Le plugin 1.15 ne fonctionne pas avec Gradle 9 |
| Kover | 0.9.11 | — |
| dependency-analysis | 3.21.0 | Appliqué depuis `build-logic`, pour partager le chargeur de classes du plugin Kotlin |
| kotlinx-serialization / kaml / clikt | 1.13.0 / 0.104.0 / 5.2.1 | — |
| slf4j / logback | 2.0.20 / 1.6.10 | slf4j 2.1 n'est qu'en alpha |
| json-schema-validator (networknt) | 3.0.9 | API 3.x : `SchemaRegistry`, validation de chaînes sans Jackson côté appelant |
| Node | 22 (image `node:22-bookworm-slim` épinglée) | Copié dans l'image `dev` |
| shellcheck / hadolint / actionlint / gitleaks | 0.12.0 / 2.17.0 / 1.7.12 / 8.30.1 | Binaires vérifiés par sha256 dans l'image |

## Conséquences
- Monter une version passe par une PR `build: …` qui met à jour le catalogue, `verification-metadata.xml` et cet ADR (par un nouvel ADR si le choix change de nature).
- detekt passe en version stable dès sa sortie.

## Alternatives écartées
- **JDK 21** (prévu par la première version des docs) : refusé par Minestom actuel.
- **Kotlin 2.5** : refusé par CodeQL, qui fait partie de l'analyse statique bloquante ([ADR 0019](0019-analyse-statique.md)).
