# 0015 — Verdict du spike WSEE : WSEE 13.0.4 derrière `WseeRenderer`

**Statut :** Proposée (2026-12-23, stream G), en attente d'acceptation par l'humain.

## Contexte
L'[ADR 0006](0006-rendu-unitrenderer-wsee.md) met le rendu derrière `UnitRenderer` et demande un spike sur WorldSeedEntityEngine (WSEE) : compatibilité avec la version épinglée (Minestom `2026.12.17a-26.4.1`, Minecraft 26.4.1, [ADR 0014](0014-versions-retenues.md)), coût par tick pour 200 modèles à 8 os, qualité de l'API. Le spike vit dans `apps/server/src/**/render/wsee/**` : `WseeRenderer`, `WseeModelPack`, et un pilote de test (`SpikeRenderDriver`, l'ordre de C4) en attendant le `RenderDriver` du stream F.

**WSEE aujourd'hui :** dépôt `AtlasEngineCa/WorldSeedEntityEngine` (Apache-2.0, ~225 étoiles, dernier commit `3fc0a64` du 2026-08-28, qui est la 13.0.4). Publié **hors de Maven Central**, sur un Reposilite tenu par l'auteur : `https://reposilite.atlasengine.ca/public`, coordonnées `net.worldseed.multipart:WorldSeedEntityEngine`. La 13.0.4 est compilée en Java 25 contre Minestom `2026.07.22-26.2`, déclaré `compileOnly` : c'est notre Minestom qui tourne. Dépendances d'exécution : commons-io, zt-zip, javax.json (glassfish) ; Gson vient de Minestom.

**Fonctionnement :** `PackBuilder.generate` lit les `.bbmodel` d'un dossier (le JSON de Blockbench, format générique accepté, structure `groups` du format 5 comprise) et écrit le pack de ressources (un modèle d'item par os, choisi par `custom_model_data` sur `magma_cream` via un `range_dispatch` dans `assets/minecraft/items/`) et les fichiers `model.geo.json` et `model.animation.json` lus à l'exécution. `ModelEngine.loadMappings` charge ces données. Un modèle est une sous-classe de `GenericModelImpl` : une entité `item_display` par os, passagère d'un armor stand racine. `AnimationHandlerImpl` planifie une tâche par modèle (début de tick) qui interpole les clips et n'envoie que les transformations qui changent. Le `yaw` ne passe pas par la racine, qui reste à 0 : chaque os est tourné (`setView`, deux paquets de rotation par os).

### Mesures
`WseeRendererPerfTest` (`:apps:server:integrationTest`, `net.minestom:testing`). **Charge synthétique**, pas `stress-100v100` : le `RenderDriver` et la session du serveur (streams D et F) ne sont pas fusionnés, et la charge doit rester reproductible sans moteur. Elle est choisie plus dure qu'une vraie bataille :
- 200 modèles de 8 os (`spike_soldier.bbmodel`, ressource de test), vus par un joueur de test ;
- ids 1 à 150 : cycle de 40 ticks décalé par id, 15 ticks de `slash` sur place (8 en WINDUP, 7 en RECOVER), puis 25 ticks de `walk` à 0,2 bloc par tick, en aller-retour sur 8 blocs ; leur `yaw` change à **chaque** tick ;
- ids 151 à 200 : sur place, un `slash` tous les 20 ticks (8 en WINDUP, 12 en RECOVER), `yaw` fixe ;
- un `Damaged` (clip `hit`) sur une unité sur dix par tick, infligé par sa voisine.

Un tick mesuré = les appels C4 + `env.tick()` (tâches d'animation de WSEE, tick des entités, remise des paquets à la connexion). 200 ticks de chauffe, puis 5 séries de 1 000 ticks ; on garde la médiane des 5 séries, comme l'[ADR 0013](0013-cible-100v100.md). Percentiles au rang le plus proche. Conteneur `dev` (8 cœurs, JDK 25, tas de test de 512 Mo par défaut), machine partagée avec les builds d'autres streams.

| Mesure (trois exécutions, médiane de 5 séries chacune) | Valeur |
|---|---|
| Durée du tick, moyenne / médiane | 2,2 à 3,2 ms / 1,8 à 2,6 ms |
| p95 / p99 / max | 4,5 à 6,6 ms / 8,2 à 11,4 ms / 19 à 32 ms |
| dont appels du renderer (moyenne) | 0,43 à 0,55 ms |
| Pauses GC sur 1 000 ticks (collecteurs stop-the-world seulement) | 64 à 85 ms |
| Entités | 1 801 : 200 × (8 os + 1 racine), plus le joueur |
| Paquets par tick et par joueur | 3 517 : 1 200 `EntityRotation` et 1 200 `EntityHeadLook` (le `yaw` des 150 marcheurs), 1 022 métadonnées de transformation, 93 positions |
| Octets par tick et par joueur, non compressés | ~57 Ko, soit ~1,1 Mo/s |
| Encodage de ces paquets, mesuré à part, encodeur chaud | ~1,2 à 4,2 ms par tick |

Le tick complet reste donc sous **3 + 4 ≈ 7 ms** en moyenne pour un joueur, encodage compris. Minestom encode un paquet de spectateurs une seule fois (`CachedPacket`) puis le copie à chaque connexion : l'encodage ne croît pas avec le nombre de joueurs, les octets et leur copie si. Le budget de l'ADR 0013 (p99 < 50 ms) garde une large marge. Sous forte charge de la machine (d'autres builds à 100–300 % CPU), une mesure a donné une moyenne de 7,0 ms et un p99 de 32 ms : c'est la contention, à laquelle `ServerPerfTest` (stream F) sera aussi sensible. Le test ne bloque donc que sur le travail fait (1 801 entités, au moins 200 métadonnées par tick) et sur une moyenne < 10 ms.

Limites : `TestConnection` garde les paquets en objets (encodage mesuré à part, pas de réseau) ; un seul joueur ; le joueur de test ne répond pas aux keep-alive, et Minestom tente de l'expulser à chaque tick après ~15 s (un `DisconnectPacket` par tick, négligeable) ; aucun client réel n'a affiché le pack. **À refaire** quand F aura fusionné : la même mesure avec son `RenderDriver` sur `stress-100v100`, puis basculer ces tests sur `RenderDriver` et supprimer `SpikeRenderDriver`.

### Compatibilité avec la version épinglée
- **Une rupture à l'exécution, contournée localement.** Depuis Minestom 2026.12, `EquipmentHandler.getEquipmentsPacket()` renvoie `null` pour une entité sans équipement ; `BoneEntity.updateNewViewer` (WSEE) l'envoie sans test au nouveau spectateur, et la connexion lève une `NullPointerException` : aucun modèle ne peut être montré à un joueur. `BlockbenchModel.generateRoot()` fournit une racine (`EmptyEquipmentRootBone`) qui renvoie un emplacement vide, ce que Minestom `2026.07.22-26.2` envoyait. Test dédié : `the root reaches a viewer with one empty equipment slot, not a null packet (EmptyEquipmentRootBone)`. À signaler en amont.
- **Sources de WSEE recompilées contre Minestom 26.4.1** : seule `EmotePlayer` (paquet `gestures`) ne compile plus (`swingMainHand(boolean)` a disparu, 4 erreurs) : `NoSuchMethodError` si on l'appelle ; nous ne l'utilisons pas. `Pos.fromPoint`, utilisé par les os `hitbox` et `vfx`, est marqué pour suppression. Pour reproduire, dans le conteneur `dev` : `git clone https://github.com/AtlasEngineCa/WorldSeedEntityEngine wsee && git -C wsee checkout 3fc0a64 && javac -proc:none -d /tmp/wsee-out -cp "$CP" $(find wsee/src/main/java -name '*.java')`, où `$CP` liste les jars de `net.minestom:minestom:2026.12.17a-26.4.1` et de ses dépendances, de commons-io, zt-zip et javax.json, pris dans le cache Gradle.
- Les 14 tests de comportement de `WseeRendererTest` exercent le chemin que nous utilisons : chargement du pack, `init`, position et `yaw`, clips en boucle et uniques (redémarrage, `hit` pendant une attaque, fin de `death`), spectateurs ajoutés et retirés, `destroy` et `clear`. Ils ne couvrent ni le contenu du pack de ressources ni son affichage.
- L'option JVM `--add-opens java.base/java.lang=ALL-UNNAMED` du README n'est plus nécessaire (aucune réflexion dans la 13.0.4 ; le README a aussi une version de retard).

### Qualité de l'API
- **Bien :** charge le `.bbmodel` tel quel (pas d'export Bedrock) ; `playRepeat` et `playOnce` avec fondu, `AnimationCompleteEvent` ; n'envoie que les os qui bougent ; Apache-2.0 ; code lisible et testé.
- **Moins bien :**
  - état statique global : `ModelEngine.loadMappings` garde un seul pack par JVM, et ajoute ses écouteurs au gestionnaire global à chaque appel ;
  - une tâche planifiée par modèle, cadencée par le scheduler de Minestom et non par nos `TickOutput` ; **pas de positionnement dans un clip** : WSEE joue un clip depuis son début au moment de l'appel et ne sait pas sauter à `tick − animationStartTick`. Une unité apparue en retard, ou un spectateur arrivé en cours de clip, est déphasée jusqu'au clip suivant ;
  - un seul canal pour les clips uniques : `hit` interrompt `slash` (pas de calque). À la fin d'un clip unique, WSEE reprend la boucle : `WseeRenderer` met donc `idle` en boucle au début d'une attaque (une unité ne marche pas en WINDUP ni en RECOVER), et arrête la boucle à `death` ;
  - à la fin de `death`, plus rien n'est envoyé : le client garde la dernière image dessinée, celle du tick précédant la fin, au lieu de revenir à la pose de repos (test `once death completes the unit keeps its last pose, without walking again`) ;
  - le `yaw` coûte deux paquets par os (16 par modèle) à chaque changement ;
  - les spectateurs se gèrent à la main (`addViewer`) ; pas de `pack.mcmeta` généré ; dépôt Maven auto-hébergé (disponibilité, une seule organisation) ;
  - noms d'os réservés, reconnus à leur nom :

| Nom d'os | Ce que WSEE en fait |
|---|---|
| contient `hitbox` | entités d'interaction invisibles, taillées sur les cubes : pas d'affichage |
| contient `vfx` | simple point de repère (particules, projectiles) : pas d'affichage |
| contient `seat` | point de montée d'une entité : pas d'affichage |
| `nametag` ou `tag_name` | ancre d'une étiquette de texte : pas d'affichage |
| `head` | affiché comme un os normal, plus un `yaw` de tête propre que seul `setHeadRotation` modifie |

  Le modèle du spike et les 4 modèles du stream H ont un os `head` : c'est sans effet, car `WseeRenderer` n'appelle jamais `setHeadRotation` (rotation de tête nulle) ; l'os s'affiche comme les autres (le test `a spawned unit shows one entity per bone of its model, plus the root` le compte).

## Décision
**Verdict positif, sous conditions :** `WseeRenderer` s'appuie sur WSEE 13.0.4.
- Version figée (`apps/server/wsee.gradle.kts`), dépôt limité au groupe `net.worldseed.multipart` (`settings.gradle.kts`, `exclusiveContent`), somme de contrôle dans `gradle/verification-metadata.xml`.
- Le serveur n'utilise de WSEE que `PackBuilder`, `ModelEngine.loadMappings`, `GenericModelImpl` (via `BlockbenchModel`) et `AnimationHandlerImpl`, confinés à `render/wsee/**` : une règle Konsist (`only the WSEE renderer package imports WSEE`) l'impose. Jamais `EmotePlayer` ni les os `hitbox` ou `vfx`.
- Toute montée de Minestom relance `:apps:server:integrationTest` ; le contournement `EmptyEquipmentRootBone` disparaît quand WSEE teste ce `null`.
- `PlaceholderRenderer` reste le renderer de référence pour la parité et `ServerPerfTest` (ADR 0013).

## Conséquences
- Stream H : les modèles `.bbmodel` passent par `WseeModelPack` sans conversion ; éviter les noms d'os réservés ci-dessus (`head` excepté).
- Stream F :
  - le serveur appelle `WseeModelPack.load` une fois au démarrage ;
  - `WseeRenderer` n'est pas thread-safe : tous ses appels, `addViewer` et `removeViewer` compris, viennent de la tâche `MatchRunner`. Les événements Minestom d'arrivée et de départ d'un joueur ne font que déposer une demande dans sa file ;
  - un joueur qui se déconnecte doit passer par `removeViewer` ;
  - la source `integrationTest` du spike s'efface devant la sienne (voir `wsee.gradle.kts`), qui doit garder la propriété `minestom.inside-test` ;
  - refaire la mesure ci-dessus avec `RenderDriver` sur `stress-100v100`, puis remplacer `SpikeRenderDriver` par `RenderDriver` dans les tests de `render/wsee`.
- J2 (pack de ressources) : servir le pack, écrire `pack.mcmeta` pour 26.4.1, vérifier l'affichage et l'orientation (`mcYaw`) en client réel ; mesurer le débit réel avec compression (~1,1 Mo/s par joueur non compressé dans la charge ci-dessus) ; envisager de n'envoyer un `yaw` que s'il change d'au moins un degré.
- Si WSEE ne suit plus Minestom, le **plan B** reste celui de l'ADR 0006, chiffré par ce spike : (1) convertir le `.bbmodel` (os, cubes, UV, textures) en un modèle d'item par os et un `range_dispatch` ; (2) une entité `item_display` par os, passagère d'une racine ; (3) échantillonner les clips (keyframes linéaires et Catmull-Rom) et n'envoyer que les transformations qui changent, avec l'interpolation du client (2 ticks) ; (4) clips pilotés par `animation` et `animationStartTick` de `UnitView`, donc positionnables, avec un calque pour `hit`. Environ 1 500 lignes, l'essentiel dans la conversion du pack.

## Alternatives écartées
- **Renderer maison tout de suite :** WSEE fonctionne et tient le budget ; le plan B reste prêt.
- **bbstom (EmortalMC), hephaestus-engine :** non évalués : l'ADR 0006 ne demande que WSEE, avec un renderer maison pour plan B.
- **WSEE par JitPack ou en sources copiées dans le dépôt :** JitPack construit depuis Git sans garantie de reproductibilité ; copier les sources ferait de nous les mainteneurs.
