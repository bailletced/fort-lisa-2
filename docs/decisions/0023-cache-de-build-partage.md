# 0023 — Cache de build Gradle partagé entre worktrees, deux builds à la fois

**Statut :** Proposée (2026-12-24).

## Contexte
Le jalon J1 a fait tourner jusqu'à quatre agents en parallèle, chacun dans son worktree et son conteneur `dev` (ADR 0018). Chaque worktree recompilait tout depuis zéro, et trois ou quatre builds simultanés affamaient la VM Docker : daemons tués, puis limites de mémoire passées à la main (`-Xmx1g`, `--max-workers=1`) qui ralentissaient tout. La VM a maintenant 12 Go et 8 CPU ; un `check` complet culmine vers 5,6 Go dans son conteneur.

## Décision
- **Cache de build local partagé.** `org.gradle.caching=true` ; le conteneur `dev` pose `FORTLISA_BUILD_CACHE=/cache/build-cache`, un volume nommé commun à tous les projets compose (`fortlisa-gradle-build-cache`), que `settings.gradle.kts` désigne comme répertoire du cache local. Le dépôt est monté au même chemin (`/workspace`) dans chaque conteneur : une tâche construite dans un worktree sort `FROM-CACHE` dans les autres. Hors du conteneur `dev` (CI, synchronisation de l'IDE), le cache reste dans le Gradle home.
- **Le Gradle home reste propre à chaque worktree** (ADR 0018) : ses verrous sont tenus longtemps et se négocient par le réseau local, que les conteneurs ne partagent pas. Le cache de build, lui, se verrouille à la demande, le temps d'une lecture ou d'une écriture : un conteneur qui le trouve pris réessaie.
- **Deux builds à la fois sur la machine.** `scripts/dc` prend l'un de deux jetons (`FORTLISA_GRADLE_SLOTS`) avant tout `./gradlew` ; un troisième build attend. `gradle.properties` dimensionne un build pour que deux tiennent dans la VM.

## Conséquences
- Un nouveau worktree ne recompile que ce qui a changé par rapport à un autre ; un build plus lent qu'attendu se diagnostique avec `--scan` ou `-Dorg.gradle.caching.debug=true`.
- Une tâche non reproductible (sortie qui dépend de l'heure, d'un chemin absolu de l'hôte) empoisonnerait le cache : une telle tâche se déclare non cacheable, avec sa raison.
- `make down-idle` arrête les conteneurs inactifs, dont les daemons gardent leur mémoire.

## Alternatives écartées
- **Cache dans le volume Gradle de chaque worktree** : aucun gain d'un worktree à l'autre, c'est là que se perdait le temps.
- **Gradle home partagé** : se bloque entre conteneurs (ADR 0018).
- **Cache de build distant** (serveur HTTP) : un service de plus à faire tourner pour un seul poste.
