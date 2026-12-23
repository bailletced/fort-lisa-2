# 0008 — Visualiseur 3D Three.js, trace JSONL, primitives

**Statut :** Acceptée (2026-12-22)

## Contexte
Il faut voir le comportement de l'IA avec un œil humain : reculer dans le temps, inspecter l'état interne, superposer des calques. Le relief (J3) et les projections appellent une vue 3D. JollyPixel (ECS et renderer voxel sur Three.js) a été envisagé.

## Décision
Une application web `visualizer/` en Vite + TypeScript + **Three.js direct**, qui lit des traces **JSON Lines** (éventuellement gzip). Les unités sont rendues en **primitives** (capsules au rayon de l'unité, en `InstancedMesh`) ; les modèles Blockbench en glTF viendront plus tard, en option.

## Conséquences
- Corpus énorme, donc les agents sont fiables. Contrôle total sur les outils de debug.
- Le jugement esthétique reste dans Minecraft : le visualiseur sert à vérifier la logique.
- JollyPixel reposant sur Three.js, on pourra reprendre son renderer voxel plus tard si le terrain le justifie.

## Alternatives écartées
- **JollyPixel** : API jeune et peu documentée (risque d'hallucination), orientée jeu plutôt qu'outil.
- **Babylon.js** : plus lourd, moins courant pour ce type d'outil.
- **Visualiseur 2D Canvas** : insuffisant pour le relief et les projections.
