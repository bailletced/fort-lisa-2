# Demeure

> Contexte : battle · Statut : implémentée · Jalon : prototype ([ADR 0032](../../decisions/0032-demeure-lumiere-ruines-et-dons.md))

## But

Une salle d'un château endormi : un joueur, ou plusieurs, y porte une lumière de nuit, la pose dans le foyer, puis tient contre deux assauts. Peu d'ennemis, pour que chaque coup se voie. Deux parties ne se ressemblent pas : trois ruines pour deux éclats, une arme à trouver, deux dons offerts sur trois. C'est un [siège](siege.md) qui commence par une escorte : tout ce que dit sa page vaut ici, sauf ce qui suit.

## Règles

- La lumière est la bannière. Portée, elle est à l'abri, mais son porteur ne frappe pas, et son onde de choc lui coûte de l'éclat ; au sol, elle faiblit et peut être mordue ; posée, elle ne bouge plus (engine.md §12).
- Seul, un joueur a un compagnon, conduit par le moteur, qui prend la lumière, le suit, attend si on le lui ordonne (« tenez ici »), et la pose ; il part à l'arrivée d'un second joueur.
- Une seule touche pour tout ce qui est à portée de main, dans un ordre fixe (engine.md §12). Une ruine sans éclat, ou sur laquelle quelqu'un se tient, ne se relève pas.
- Une ruine relevée change le terrain pour de bon, et tous cherchent un autre chemin (`World.reshape`) ; aucune ne peut couper la route des assaillants (`RuinsKeepTheWaysOpenRule`).
- Une vague battue offre deux dons à chaque joueur, et la suivante attend qu'ils soient reçus (`SiegeSystem`). Un don change tous les coups du héros, donc aussi ceux de l'arme trouvée.
- Une demeure est complète ou refusée au chargement (`DwellingsAreCompleteRule`).
- Rejouer à la cloche change la graine, donc les dons offerts (`SessionPlan.again`) ; `/battle reset` la garde.
- Non traité : les autres salles, le boss, les autres dons. Le visualiseur ne montre pas les ruines relevées.

## Contrat observable

- Événements : `Interacted`, `Afflicted`. Vue : `SiegeView.dwelling`, et `atHand`, `weapon`, `gifts`, `offer` de `HeroView`.
- YAML : `siege.dwelling` (data-formats.md §Scénario). Un lieu `door` dans l'arène marque la porte qui s'ouvre à la victoire.
- Gestes, en plus ou à la place de ceux du siège :

| Geste | Effet |
|---|---|
| F | `Interact` : ce qu'annonce la ligne au-dessus des objets |
| Clic droit | l'onde de choc, que F ne donne plus |

- À l'écran : ce que F ferait (vert, ou rouge avec la raison du refus), sinon le but du moment ; la lumière portée par un joueur est une lanterne dans sa main ; une onde de choc court en cercle à hauteur des yeux et grise l'arme le temps de la recharge ; un ennemi touché éclate, un marqué porte de l'or, un ralenti du givre. La nuit règne, sauf autour de la lumière, puis dans toute la salle une fois posée.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Déroulement | `SiegeSystem`, `DwellingState` |
| Lumière, mains, ruines, dons, compagnon | fichiers `Light.kt`, `Hands.kt`, `Ruins.kt`, `Gifts.kt`, `Companion.kt` du paquet `combat` |
| Lecture du YAML | `DwellingYaml` |
| Ce que le joueur voit | `DwellingStage`, `DwellingSights`, `OfferedGifts`, `DwellingLights`, `CarriedLightRenderer`, `Afflictions`, `NextDoor`, `HeroHands`, `ShockRing` |
| Ce que le joueur lit | `DwellingWords`, `SiegeHud` |
| Blocs d'une ruine | `ArenaStage` |
| Données | scénario et arène `first-dwelling` |

## Tests de référence

- Unit/Domain : `LightTest`, `HandsTest`, `GiftTest`.
- Integration/Server : `PlayedDwellingTest`.
- Acceptance : le golden `first-dwelling`, où le compagnon pose la lumière seul et la salle tombe sans héros.

## Décisions

- Le porteur ne frappe pas : porter est un rôle, pas un bonus.
- Les choix se font sur place, en marchant vers une ruine ou un autel : ni menu, ni vue de dessus.
- Rien d'important ne passe par le son seul.
