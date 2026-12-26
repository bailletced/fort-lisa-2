# Demeure

> Contexte : battle · Statut : implémentée · Jalon : prototype ([ADR 0032](../../decisions/0032-demeure-lumiere-ruines-et-dons.md))

## But

Une salle d'un château endormi : un joueur, ou plusieurs, y porte une lumière de nuit, la pose dans le foyer, puis tient contre deux assauts. Peu d'ennemis, pour que chaque coup se voie. Deux parties ne se ressemblent pas : trois ruines pour deux éclats, une arme à trouver, deux dons offerts sur trois. C'est un [siège](siege.md) qui commence par une escorte : tout ce que dit sa page vaut ici, sauf ce qui suit.

## Règles

Toutes sont dans engine.md §12.

- La lumière est la bannière. Portée, elle est à l'abri, mais son porteur ne frappe pas, et son onde de choc lui coûte de l'éclat ; au sol, elle peut être mordue, et faiblit dès qu'elle a été prise une fois ; posée, elle ne bouge plus (`keepLight`, `spendLight`).
- La poser fait venir la garnison, donne les éclats et lance le premier repos (`setLight`, `SiegeSystem`) : avant, aucune vague ne vient.
- Seul, un joueur a un compagnon, conduit par le moteur, qui prend la lumière, le suit, attend si on le lui ordonne (« tenez ici »), et la pose ; il part à l'arrivée d'un second joueur (`keepCompanion`, `driveCompanion`).
- Une seule touche pour tout ce qui est à portée de main, dans un ordre fixe (`atHand`, `useHands`).
- Une ruine, relevée pour un éclat et pour de bon, ajoute du terrain (tous cherchent alors un autre chemin, `World.reshape`), des défenseurs, ou les deux. Elle ne se relève pas sur quelqu'un qu'elle enfermerait (`ruinAtHand`) ; aucun choix de ruines ne peut couper la route des vagues (`RuinsKeepTheWaysOpenRule`). Des éclats cachés en permettent plus que ceux que donne la lumière posée.
- Une arme trouvée remplace le coup de base par une autre capacité du héros, et reste là pour les autres joueurs (`weaponAtHand`, `Hero.abilityOf`).
- Les guetteurs, là dès le départ, ne comptent ni pour une vague ni pour la victoire (`hasLivingAttacker`).
- Une vague battue que suit une autre rend de l'éclat à la lumière et offre deux dons à chaque joueur, qui en reçoit un ; la suivante attend que chacun ait choisi (`SiegeSystem`, `offerGifts`).
- Un don change tous les coups du héros, donc aussi ceux de l'arme trouvée : `COURAGE` (souffre moins, projette plus loin), `JUSTICE` (marque : la garnison s'y tourne, chaque coup blesse plus), `PATIENCE` (ralentit, et la lumière posée regagne de l'éclat). Voir `afflict`, `sufferingFactor`, `pushFactor` et `TargetChoice`.
- Une demeure mal formée est refusée au chargement (`DwellingsAreCompleteRule`, `RuinsStayInsideTheBorderRule`, `WeaponsAreAbilitiesOfTheHeroRule`).
- Non traité : les autres salles, le boss, les autres dons. Le visualiseur ne montre pas les ruines relevées. Toute arme trouvée a l'aspect d'une lance.

## Contrat observable

- Événements, aussi dans la trace : `Interacted` quand les mains ont fait quelque chose, `Afflicted` après le `Damaged` d'un ennemi qui survit au coup d'un héros doté de `JUSTICE` ou de `PATIENCE`. Vue : `SiegeView.dwelling`, et `atHand`, `weapon`, `gifts`, `offer` de `HeroView`.
- YAML : `siege.dwelling`, et le lieu `door` d'une arène (data-formats.md §Scénario, §Arène).
- Gestes, en plus ou à la place de ceux du siège :

| Geste | Effet |
|---|---|
| F | `Interact` : ce qu'annonce la ligne au-dessus des objets |
| Clic droit | l'onde de choc, que F ne donne plus |

- À l'écran : ce que F ferait (vert, ou rouge avec la raison du refus), sinon le but du moment, puis les éclats et les dons reçus à la place de l'ordre en cours ; le nom du foyer se lit de loin, à travers les murs, tant que la lumière n'est pas posée ; la lumière portée par un joueur est une lanterne dans sa main ; un ennemi marqué porte de l'or, un ralenti du givre. La nuit règne, sauf autour de la lumière, puis dans toute la salle une fois posée. À la victoire, la porte, dont le nom se lit de loin, s'ouvre sur une petite chambre close.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Déroulement | `SiegeSystem`, `DwellingState` |
| Lumière, mains, ruines, dons, compagnon | `keepLight`, `useHands`, `ruinAtHand`, `offerGifts`, `driveCompanion`, chacune dans son fichier de `combat` |
| Gestes | `SiegeControls` |
| Lecture du YAML | `DwellingYaml` |
| Ce que le joueur voit | `DwellingStage`, `DwellingSights`, `OfferedGifts`, `DwellingLights`, `CarriedLightRenderer`, `Afflictions`, `NextDoor`, `HeroHands` |
| Ce que le joueur lit | `DwellingWords`, `SiegeHud` |
| Blocs d'une ruine | `ArenaStage` |
| Données | scénario et arène `first-dwelling` |

## Tests de référence

- Unit/Domain : `LightTest`, `HandsTest`, `GiftTest`, `MatchDefinitionRulesTest`.
- Integration/Server : `PlayedDwellingTest`, `CarriedLightRendererTest`, `AfflictionsTest`.
- Acceptance : le golden `first-dwelling`, où le compagnon pose la lumière seul et la salle tombe sans héros.

## Décisions

- Le porteur ne frappe pas : porter est un rôle, pas un bonus.
- Les choix se font sur place, en marchant vers une ruine ou un autel : ni menu, ni vue de dessus.
- Rien d'important ne passe par le son seul.
