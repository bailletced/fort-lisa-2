# Décisions d'architecture (ADR)

Une décision par fichier, numérotée. Une décision acceptée ne se modifie pas : on écrit un nouvel ADR qui la remplace (statut « Remplacée par NNNN »).

Gabarit : **Statut · Contexte · Décision · Conséquences · Alternatives écartées**.

| # | Décision | Statut |
|---|---|---|
| [0001](0001-moteur-souverain.md) | Le moteur est souverain, Minecraft ne fait qu'afficher | Acceptée |
| [0002](0002-minestom.md) | Minestom plutôt que Paper | Acceptée |
| [0003](0003-kotlin-jvm-pur.md) | Moteur en Kotlin/JVM pur (pas Multiplatform) | Acceptée |
| [0004](0004-double-strictmath.md) | `Double` + `StrictMath` via une façade | Acceptée |
| [0005](0005-donnees-yaml.md) | Unités et contenus en YAML validé | Acceptée |
| [0006](0006-rendu-unitrenderer-wsee.md) | Rendu derrière `UnitRenderer`, spike WSEE | Acceptée |
| [0007](0007-tests-minestom-in-process.md) | E2E avec les faux joueurs de Minestom, pas Mineflayer | Acceptée |
| [0008](0008-visualiseur-threejs.md) | Visualiseur 3D Three.js, trace JSONL, primitives | Acceptée |
| [0009](0009-arene-generee-source-unique.md) | Arène générée par code depuis une source unique | Acceptée |
| [0010](0010-scenarios-avant-placement.md) | Scénarios avant placement en jeu | Acceptée |
| [0011](0011-noms-generiques.md) | Noms d'unités génériques, univers plus tard | Acceptée |
| [0012](0012-langues.md) | Docs en français, code en anglais | Acceptée |
| [0013](0013-cible-100v100.md) | Cible de performance du jalon 1 : 100v100 | Acceptée |
| [0014](0014-versions-retenues.md) | Versions retenues (JDK 25, Kotlin 2.4, detekt 2 alpha) | Acceptée |
| [0015](0015-verdict-spike-wsee.md) | Verdict du spike WSEE : WSEE 13.0.4 derrière `WseeRenderer` | Acceptée |
| [0016](0016-clean-architecture-ddd.md) | Clean architecture et DDD, un module par couche | Acceptée |
| [0017](0017-methode-de-travail.md) | Méthode de travail : XP, revue automatique, tests par comportement | Acceptée |
| [0018](0018-docker.md) | Tout s'exécute dans Docker (image `dev`, `scripts/dc`) | Acceptée |
| [0019](0019-analyse-statique.md) | Outillage d'analyse statique, sans baseline | Acceptée |
| [0020](0020-exceptions-analyse-statique.md) | Exceptions aux règles d'analyse statique posées par J0 | Acceptée |
| [0021](0021-rendu-blockbench-devtools.md) | Voir les modèles Blockbench avec `bbview` (DevTools), pas de MCP | Acceptée |
| [0022](0022-injection-de-dependances-koin.md) | Injection de dépendances : Koin, dans les apps seulement | Acceptée |
| [0023](0023-cache-de-build-partage.md) | Cache de build Gradle partagé entre worktrees, deux builds à la fois | Acceptée |
| [0024](0024-comportement-des-unites.md) | Comportement des unités : cycle d'action explicite, liste de priorités en YAML | Acceptée |
| [0025](0025-terrain-et-chemins.md) | Terrain et recherche de chemin : une grille par façon de se déplacer, un nombre par terrain | Acceptée |
| [0026](0026-modeles-de-loin.md) | Une seule entité pour chaque unité éloignée | Acceptée |
| [0028](0028-unites-volantes.md) | Unités volantes : une altitude, et des tours que rien ne survole | Acceptée |
| [0029](0029-hauteur-echelles-et-nage.md) | Hauteur : on monte sur les murs par des échelles, et l'eau est profonde | Acceptée |
| [0030](0030-portee-en-hauteur.md) | Portée en hauteur : jusqu'où une capacité monte et descend | Acceptée |
| [0031](0031-siege-heros-et-ordres.md) | Siège : vagues, héros piloté par un joueur, ordres à l'armée | Proposée |
| [0032](0032-demeure-lumiere-ruines-et-dons.md) | Demeure : une lumière portée, des ruines qu'on relève, des dons | Proposée |
| [0033](0033-rythme-des-verifications.md) | Rythme des vérifications : selon la maturité du travail, tenu par les scripts | Acceptée |
