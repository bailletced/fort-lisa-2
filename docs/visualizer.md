# Le visualiseur 3D

Stream E, dossier `visualizer/` : Vite, TypeScript en mode strict, Three.js ([ADR 0008](decisions/0008-visualiseur-threejs.md)). Il **lit une trace** ([format](data-formats.md#trace)) et ne contient **aucune logique de jeu**. Il n'interpole rien d'autre que l'affichage entre deux ticks.

## Organisation

```
visualizer/
  src/main.ts, src/traceSession.ts   page, et lecture de la trace ouverte
  src/trace/    parse.ts (JSONL et gzip via DecompressionStream, décodé ligne par ligne), decode.ts (contrôle de chaque ligne), index.ts (accès par tick et par unité), types.ts
  src/model/    ce qui se teste sans WebGL : unités affichées, lecture, événements, géométrie des calques
  src/scene/    arena.ts, units.ts (InstancedMesh), projectiles.ts, layers/*.ts
  src/ui/       timeline.ts, inspector.ts, eventLog.ts
  test/         un fichier par module ou par dossier (validation ajv contre battle/infra-trace/src/main/resources/trace-v1.schema.json)
```

**Fixtures :** les tests lisent `battle/infra-trace/src/test/resources/fixtures/*.jsonl`. La première, `minimal.jsonl`, est écrite par J0 ; D y ajoute ensuite des traces générées par `cli run --debug`. `dread-rider.excerpt.jsonl` contient les ticks 76 à 117 de `dread-rider-vs-army` : une charge, une onde de terreur et une fuite. Aucune tâche Gradle ne la régénère : lancer ce scénario avec `--debug`, puis garder la ligne `header`, son `firstTick` mis à 76, et les lignes de ces ticks. E peut ajouter les siennes dans `visualizer/test/fixtures/` (conformes au schéma). Lors d'une session humaine, une trace s'obtient avec `./gradlew :apps:cli:run --args="run --scenario mixed-20v20 --trace run/traces/mixed.jsonl.gz --debug"`.

## Fonctionnalités du jalon 1 (critères d'acceptation)

| Fonction | Critère |
|---|---|
| Chargement | Glisser-déposer un `.jsonl` ou un `.jsonl.gz`. Une erreur de schéma est affichée avec le numéro de ligne |
| Arène | Sol, bordure et terrains (eau et échelles à plat, murs et tours en relief) reconstruits depuis `header.arena` ; repère selon [engine.md §1](engine.md#1-repère) (`rotation.y = −yaw`) |
| Unités | Une capsule par unité, au gabarit de `PlaceholderRenderer` ([architecture.md](architecture.md#serveur-minestom-appsserver)), rouge ou bleue, avec une flèche d'orientation, une barre de PV et une étiquette d'état (en `moving`, `FLEEING`, `AVOIDING` ou `ADVANCING` selon le comportement). Les unités `DEAD` sont grisées. Rendu en `InstancedMesh` : 200 unités à 60 fps sur la machine de développement |
| Projectiles | Sphères de 0,15 avec une traînée |
| Ligne de temps | Lecture et pause, vitesse ×0,25 à ×8, ±1 tick (flèches du clavier), saut à un tick, marqueurs `Died` sur la barre |
| Caméra | OrbitControls, bouton « vue du dessus », suivi de l'unité sélectionnée |
| Inspecteur | Un clic affiche le tuple complet de l'unité au tick courant et la liste de ses `StateChanged` |
| Calques | Ciblage (pointillés vers la cible que l'unité rejoint, trait plein en `windup`), portée (`range` de chaque capacité), rayons de collision, cases non praticables pour une unité au sol (couronne, murs et tours), steering et scores (si des lignes `debug` existent ; sinon, le calque est grisé) |
| Journal | Événements du tick courant et des précédents, filtrables par unité et par type ; un clic sur un événement saute à son tick |
| Hash | `h` du tick courant affiché en permanence |

## Ce que l'humain cherche

Unité bloquée ou qui oscille ; cible qui change à chaque décision ; attaque hors de portée ; archer au contact ; traversée d'un mur ou d'un allié ; mort qui ne correspond pas aux `Damaged` ; miroir non symétrique. Chaque anomalie devient un test ou un golden ([test-strategy.md](test-strategy.md#goldens)).
