# fort-lisa

Auto-battler en équipe, dans l'esprit de *Castle Fight*, joué dans Minecraft.
Les joueurs composent des armées, qui avancent et combattent seules jusqu'au château adverse.

**État actuel :** jalon 1 jouable. Un bac à sable où deux armées s'affrontent, 100 contre 100, dans Minecraft ou dans le visualiseur.

## En une phrase technique

Monolithe modulaire en clean architecture / DDD. Un **moteur de simulation Kotlin pur et déterministe** (le domaine du contexte `battle`) fait autorité sur tout. Un **serveur Minestom** se contente d'afficher ce qu'il calcule, et un **visualiseur 3D web** (Three.js) rejoue les traces de partie pour le débogage.

## Documentation

| Document | Contenu |
|---|---|
| [docs/vision.md](docs/vision.md) | Le jeu, le public, ce qu'on construit et ce qu'on ne construit pas |
| [docs/architecture.md](docs/architecture.md) | Clean architecture et DDD : contextes, couches, briques, garde-fous, serveur Minestom |
| [docs/contracts.md](docs/contracts.md) | Types partagés entre modules (normatif) |
| [docs/tooling.md](docs/tooling.md) | Arborescence, dépendances, CLI, tâches Gradle, CI |
| [docs/engine.md](docs/engine.md) | Le moteur : tick, déterminisme, IA, déplacements, combat |
| [docs/data-formats.md](docs/data-formats.md) | YAML des unités, arène, scénario, replay, trace |
| [docs/test-strategy.md](docs/test-strategy.md) | Stratégie de test : principes, niveaux, doublures, tests nommés, mutation, goldens |
| [docs/visualizer.md](docs/visualizer.md) | Le visualiseur 3D de replay |
| [docs/roadmap.md](docs/roadmap.md) | Jalons et chantiers parallèles |
| [docs/ubiquitous-language.md](docs/ubiquitous-language.md) | Langage du domaine (noms à utiliser dans le code) |
| [docs/battle/features/](docs/battle/features/) | Pages de fonctionnalités du contexte `battle` |
| [docs/decisions/](docs/decisions/) | Décisions d'architecture (ADR) |
| [CLAUDE.md](CLAUDE.md) | Règles pour les agents (en anglais) |
| [.claude/](.claude/) | Skills (`start-dev`, `conventions`, `test-strategy`, `feature-doc`, `auto-review`), relecteur, règles, hook |
