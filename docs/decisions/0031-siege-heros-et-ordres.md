# 0031 — Siège : vagues, héros piloté par un joueur, ordres à l'armée

**Statut :** Proposée (2026-12-25). Prototype « Le Dernier Donjon », branche `feat/castle-siege`.

## Contexte
Le prototype doit répondre à deux questions : rejoue-t-on sans y être invité ? Un extrait de 15 s donne-t-il envie ? Il lui faut un joueur qui **combat** et qui **commande**, face à trois vagues de 100 à 300 ennemis. Or le moteur ne connaît qu'une commande, `StartBattle`, et toutes les unités naissent au départ.

## Décision
- **Un siège est une option du scénario** (`ScenarioDef.siege`). Sans elle, rien ne change : ni les règles, ni le hash. Les bleus défendent, les rouges attaquent.
- **Vagues :** la suivante part `restTicks` après la mort du dernier assaillant. Un joueur efficace n'attend pas, un joueur débordé n'est pas submergé par deux vagues à la fois.
- **Défaite :** la bannière, une unité du camp bleu que rien ne déplace, tombe (`EndReason.OBJECTIVE`). La mort du héros coûte du temps, pas la partie.
- **Le héros est une unité du moteur.** Le client envoie une intention (`MoveHero` : où il se tient et où il regarde ; `HeroStrike` : la capacité voulue). Le moteur seul décide où est le héros, s'il frappe, et qui il touche. Le serveur ramène le joueur sur son héros quand ils s'écartent : la règle 1 de `CLAUDE.md` tient.
- **Le héros frappe où il regarde**, sans cible : `AttackStarted.targetId` devient nullable. Aucun kind nouveau : `cleave_knockback` sert au coup de base comme à la compétence.
- **Ordres :** `RALLY` (autour du héros), `STAND` (tenir l'endroit où il se trouve), `ASSAULT` (marcher sur la base ennemie). Une unité obéit si sa liste contient `obey`, à la priorité que lui donne son YAML : une sentinelle reste sur son mur sans une ligne de code.
- **Replay :** une commande enregistrée porte ses arguments. Le format reste en version 1 : les anciens fichiers se lisent sans changement.

## Options écartées
- **Position du joueur recopiée dans le moteur :** le plus simple et le plus fluide, mais Minestom déciderait alors des positions, et un client triché traverserait les murs.
- **Héros guidé au clic, vu de haut :** souverain par nature, mais il perd ce que Minecraft fait bien, le combat à la première personne.
- **Vagues à heure fixe :** elles s'empilent sur un joueur en difficulté et ennuient celui qui domine.
- **Points de vie abstraits du donjon (« fuites ») :** une unité à défendre se voit, se soigne plus tard et n'ajoute aucune règle de dégâts.

## Conséquences
- `MoveHero` arrive jusqu'à 20 fois par seconde et par joueur : un replay de 10 minutes pèse environ 1 Mo par joueur.
- Le héros traverse ses alliés, sinon ses propres troupes le bloqueraient à la porte ; les ennemis, eux, l'arrêtent.
- La peur (`terror_wave`) n'agit pas sur lui : on ne retire pas les commandes au joueur.
- Un assaillant bloqué fige le siège, puisque la vague suivante attend sa mort. La simulation en a trouvé un cas en haut d'une échelle : une unité qui cède le passage laisse désormais passer celle qui a la priorité (engine.md §8). `assault`, `crossings`, `siege` et `stress-highlands` en sont changés, donc leurs goldens aussi.
- Hors du prototype : économie, progression, plusieurs héros au choix.
