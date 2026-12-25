# 0030 — Portée en hauteur, et des unités volantes que seuls les tirs atteignent

**Statut :** Proposée (2026-12-25). Complète l'[ADR 0028](0028-unites-volantes.md), dont elle change une conséquence : une épée n'atteint plus une unité volante. Complète l'[ADR 0029](0029-hauteur-echelles-et-nage.md).

## Contexte
La portée d'une capacité se mesure à plat. À bout de bras, il faut en plus être « à la même hauteur », une règle fixe, identique pour toutes les épées. Rien ne permet de dire qu'une harpie frappe le sol sous elle, ni qu'un arc tire moins haut que loin. Et une épée touche une unité qui vole à six blocs.

## Décision
- **Chaque capacité a une portée en hauteur**, `heightRange: { up, down }`, en blocs, des pieds de l'unité à ceux de sa cible. Elle s'ajoute à `range`, toujours mesurée à plat.
- **Sans cette clé, le kind décide :** 1,8 bloc vers le haut et le bas pour `melee_strike`, `cleave_knockback` et `charge` ; aucune limite pour `ranged_shot` et `terror_wave`.
- **Seuls les tirs (`ranged_shot`) atteignent une unité volante**, quelle que soit la portée en hauteur : ni épée, ni charge, ni onde de terreur, même venant d'une autre unité volante.
- **La décision suit la portée :** une unité ne prend pour cible qu'un ennemi que l'une de ses capacités peut atteindre, et sa route la mène à une hauteur d'où elle porte.
- L'altitude entre donc dans cette portée. Elle n'entre toujours pas dans les distances à plat ni dans la perception.

## Conséquences
- Une unité volante au corps à corps a besoin d'un `down` au moins égal à son altitude pour frapper le sol. Sans lui, elle n'attaque que ce qui est assez haut.
- Une armée sans tireur ne peut rien contre des unités volantes. Entre deux armées qui ne s'atteignent plus, la bataille va jusqu'à `maxTicks` : à l'équilibrage des armées d'y veiller.
- Les batailles sans mur ni unité volante ne changent pas, tick par tick.

## Alternatives écartées
- **Distance en trois dimensions :** une épée de 0,6 bloc n'atteindrait plus un ennemi sur une marche, et chaque portée existante serait à régler de nouveau.
- **Une liste de cibles par capacité (`sol`, `air`) :** ne dit rien des murs, qui demandent une hauteur.
- **`up` et `down` seuls, sans règle pour le vol :** une grande portée vers le haut suffirait à une épée pour toucher une harpie.
