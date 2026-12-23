# 0010 — Scénarios avant placement en jeu

**Statut :** Acceptée (2026-12-22)

## Décision
Au jalon 1, les batailles sont composées par des **fichiers de scénario**, joués en headless ou chargés en jeu (`/scenario load`). Le mode placement (hotbar, silhouette fantôme, budget) arrive au jalon 2.

## Conséquences
- Le moteur se stabilise sans que l'UX s'en mêle. Les scénarios servent aussi de fixtures de test et de goldens.
- Les placements du jalon 2 seront des `Command` déjà prévues dans le format de replay.
