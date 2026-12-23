# 0018 — Tout s'exécute dans Docker

**Statut :** Acceptée (2026-12-23).

## Contexte
Le projet est développé par un humain et par des agents en parallèle (worktrees), puis vérifié en CI. Les goldens et le hash d'état doivent être identiques partout. Minestom impose le JDK 25 (ADR 0014), et le visualiseur demande Node 22. Installer et garder alignés ces outils sur chaque machine est une source de divergences.

## Décision
- **Une image `dev`** (`docker/dev/Dockerfile`) contient tout l'outillage : JDK 25 (Temurin), Node 22, et les linters non Gradle (shellcheck, hadolint, actionlint, gitleaks). Les images de base sont épinglées par digest. Elle pose `FORTLISA_CONTAINER=1`.
- **Gradle et npm ne tournent que dans un conteneur.** `settings.gradle.kts` refuse de s'exécuter si `FORTLISA_CONTAINER` vaut autre chose que `1`, sauf pendant la synchronisation de l'IDE (`idea.sync.active`), qui peut garder un JDK local pour l'autocomplétion.
- **Depuis l'hôte, une seule porte :** `scripts/dc <commande>` exécute la commande dans le service `dev` de `compose.yaml`, démarré à la demande et gardé allumé (le daemon Gradle reste chaud), dans le dossier correspondant au dossier courant. Le `Makefile` donne les raccourcis humains (`make check`, `make qa`, `make server`, `make viz`, `make shell`).
- **Caches :** chaque projet compose (donc chaque worktree) a son propre volume de cache Gradle. Les verrous de Gradle entre processus passent par le réseau local, que deux conteneurs ne partagent pas : un cache commun à plusieurs conteneurs se bloque. Le cache npm, lui, est partagé ; `visualizer/node_modules` est un volume propre au projet compose, pour ne jamais mélanger des binaires natifs macOS et Linux.
- **Ports :** `dev` n'en publie aucun ; les services `server` (25565) et `viz` (5173) les publient et ne démarrent qu'à la demande. Deux worktrees peuvent ainsi tourner côte à côte.
- **CI :** les jobs tournent dans la même image, construite une fois et publiée sur GHCR sous une étiquette dérivée du contenu de `docker/dev/`.

## Conséquences
- Les commandes des docs (`./gradlew check`, `npm test`) s'entendent « dans le conteneur » : depuis l'hôte, on les préfixe par `scripts/dc`.
- Le premier lancement télécharge l'image et les dépendances ; ensuite, le coût est celui d'un `docker compose exec`.
- Changer l'outillage de l'image est un changement de build partagé (PR `build: …`).

## Alternatives écartées
- **Outils installés sur l'hôte** (sdkman, nvm) : divergence entre machines et avec la CI.
- **Dev Container (VS Code) seul** : lié à un éditeur ; `compose.yaml` reste réutilisable par un `devcontainer.json` plus tard.
- **`docker compose run --rm` à chaque commande** : relance le daemon Gradle à froid à chaque fois.
