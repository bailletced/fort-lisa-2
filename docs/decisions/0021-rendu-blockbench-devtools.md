# 0021 — Voir les modèles Blockbench : `bbview` par DevTools, pas de MCP

**Statut :** Acceptée (2026-12-23).

## Contexte
Les agents écrivent les modèles `.bbmodel` (stream H) et doivent pouvoir les regarder : silhouette, os, poses des clips. Blockbench n'a ni CLI ni rendu headless officiels. Les serveurs MCP qui existent sont communautaires : un plugin chargé dans Blockbench, qui peut y exécuter du code, et un serveur ajouté à la configuration de l'agent.

## Décision
- **`scripts/bbview.mjs`** pilote l'application Blockbench installée (`brew install --cask blockbench`) par le protocole Chrome DevTools : Blockbench est une application Electron, lancée avec `--remote-debugging-port` sur `127.0.0.1`. Aucun plugin, aucune dépendance (Node 22 fournit `fetch` et `WebSocket`).
- Commandes : `start`, `render <modèle> --out <png> [--angle <preset>] [--anim <clip> --time <s>]`, `frames <modèle> --anim <clip> --out <dossier> [--count n]`, `eval <js>` (l'API JavaScript de Blockbench : `Cube`, `Group`, `Animation`…), `save <modèle>`.
- C'est le seul outil qui tourne **hors de Docker** ([ADR 0018](0018-docker.md)) : il pilote une application de bureau de l'hôte. Il ne sert qu'à voir et à éditer ; les règles sur les modèles restent vérifiées dans le conteneur (`ModelValidator`, `requireModels`).

## Conséquences
- Un agent sur l'hôte voit un modèle en PNG (lu avec son outil de lecture d'images), image par image pour un clip.
- Pendant que Blockbench tourne avec ce port, tout processus local peut y exécuter du code : on ne le lance qu'en session de travail, jamais sur une machine partagée.
- Pas de rendu en CI : la CI n'a pas besoin de voir.

## Alternatives écartées
- **MCP communautaire** (jasonjgardner/blockbench-mcp-plugin, le plus suivi) : un plugin tiers qui exécute du code, un serveur de plus, pour les mêmes appels que `bbview eval`.
- **Rendu maison en Three.js headless** : marcherait en CI, mais réimplémente le rendu de Blockbench (UV, pivots, interpolations) avec le risque de montrer autre chose que ce que Blockbench et WSEE affichent.
