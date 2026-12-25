# Onde de terreur (`terror_wave`)

> Contexte : battle · Statut : implémentée · Jalon : J1

## But

Le cavalier de l'effroi pousse un cri : les ennemis à portée lâchent le combat et s'enfuient, les bras sur la
tête, en regardant derrière eux. Elle le dégage quand il est encerclé ; sans l'animation, la fuite passerait pour un bug.

## Règles

- Effraie tous les ennemis vivants à `edge ≤ range`, tout autour, en vol aussi, sauf ceux qui sont hors de sa portée en hauteur (sans limite par défaut, §5.3), sans dégâts (`TerrorWaveKind`, engine.md §6.5). Un héros et la bannière d'un [siège](siege.md) l'ignorent.
- Une unité effrayée prend le comportement `FLEE`, en `MOVING` : windup ou charge annulés sans remboursement (`TerrorWaveKind`, §6.5). Ni
  décision ni attaque ; elle court à l'opposé de la source, ou de l'endroit où celle-ci est morte (`DecisionSystem`,
  §5.4 et §5.5).
- Une unité en l'air atterrit d'abord, puis fuit s'il lui reste de la peur (`DecisionSystem`, §5.5). Une nouvelle onde
  renouvelle la durée (`TerrorWaveKind`, §6.5).
- Utilité : N = autres ennemis à portée ; avec un `utility.perExtraTarget` positif, l'onde devient le meilleur choix
  quand l'unité est entourée (`TerrorWaveKind`, `AbilityChoice`, §5.3).
- Contre un mur, une unité en fuite glisse le long ; de face, elle s'y plaque : elle ne contourne rien, car la fuite va droit devant ([traversée](traversal.md))
  (`MovementSystem`, §8).

## Contrat observable

- Phase 4, par ennemi : `Frightened(unitId, sourceId, ticks)`, puis `StateChanged(→MOVING)` si l'état change. Une unité déjà en
  `MOVING` n'en émet pas : dans la trace, une unité fuit quand `state` vaut `moving` et `behavior` vaut `flee`. Ce champ
  reste figé en `KNOCKED_BACK` et en `DEAD`.
- `animations.flee`, requis pour chaque unité, joué en boucle ; le renderer joue d'abord `hit`, un sursaut.
- Clés YAML : `kind: terror_wave`, `range` (le rayon), `heightRange`, `fearTicks`, `utility.perExtraTarget` ; `damage` et `bonus` interdits.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Kind | `TerrorWaveKind` |
| Peur | `Fear` |
| Fin de la peur | `DecisionSystem` |
| Fuite | `MovementSystem` |

## Tests de référence

- Unit/Domain : `TerrorWaveKindTest` (`a fear of 60 ticks ends 60 ticks later, and the unit fights again`).
- Integration/Server : `WseeRendererTest` (`fright cuts an attack short and starts the flee loop`).
- Acceptance : golden `dread-rider-vs-army`.

## Décisions

- La peur est portée par l'unité et non par son état : elle survit à une projection.
- Tous les ennemis sont effrayés au même tick ; l'anneau du modèle les rejoint un instant après. Un front calculé par le
  moteur coûterait un état de plus pour un écart d'une demi-seconde.
