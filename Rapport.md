# LAB 2 DMA

## Auteurs

- Diaz Sebastian
- Vuilleumier Thomas
- Richard Aurélien

---

Classe : DMA 2025-26

Date : 12.04.2026

---

## Introduction

Ce laboratoire porte sur le positionnement en intérieur à l'aide de balises Bluetooth Low Energy (iBeacons). L'objectif est de développer une application Android capable de détecter les balises à proximité, d'afficher leurs données brutes, et de déterminer la position du smartphone en fonction de la balise la plus proche.

---

## Manip 1 – Lister les balises à portée

Nous avons intégré la librairie `android-beacon-library` (v2.21.2). Les iBeacons utilisant un format propriétaire Apple, il est nécessaire d'ajouter manuellement le parser au `BeaconManager`. Le ranging est démarré uniquement après que les permissions sont accordées, via un observer sur la `LiveData` `permissionsGranted`.

Dans le callback `addRangeNotifier`, chaque `Beacon` reçu est converti en `PersistentBeacon` et passé au `ViewModel` via `updateBeacons()`. Cette méthode fusionne les nouvelles balises avec la liste existante plutôt que de la remplacer : si une balise avec le même `major/minor` existe déjà, ses valeurs sont mises à jour en conservant son `id` original ; sinon elle est ajoutée. Nous filtrons également les balises pour ne conserver que celles de notre groupe (minors 39, 70, 96).

#### Architecture MVVM et copie profonde

La `LiveData` exposée à l'interface (`nearbyBeacons`) retourne une copie profonde de la liste interne via `deepCopy()`. Cela évite que l'adapteur de la `RecyclerView` et le `ViewModel` partagent les mêmes références d'objets, ce qui causerait une désynchronisation avec `DiffUtil` (les deux listes étant identiques en mémoire, aucun changement ne serait détecté).

### 1.1.1 – Lissage des annonces

Non, toutes les balises ne sont pas forcément présentes dans chaque annonce — le signal BLE est instable et une balise peut manquer une annonce sans avoir quitté la portée. Pour pallier ce problème, nous avons mis en place deux mécanismes :

- **Moyenne glissante des distances** : chaque `PersistentBeacon` conserve un historique des 5 dernières distances mesurées dans un `ArrayDeque` (`distanceHistory`). La méthode `smoothedDistance()` retourne la moyenne de cet historique, ce qui atténue les fluctuations ponctuelles du signal.
- **Timeout de disparition** : chaque balise possède un champ `lastSeen` mis à jour à chaque annonce. Lors de `updateBeacons()`, les balises dont le `lastSeen` dépasse 5 secondes sont retirées de la liste. Ainsi, une balise absente d'une ou deux annonces consécutives reste affichée et n'est supprimée que si elle disparaît réellement.

La fusion des balises existantes (mise à jour plutôt que remplacement) complète ce lissage en évitant de recréer les objets à chaque annonce.

### 1.1.2 – Monitoring en arrière-plan

Le monitoring est démarré lorsque les permissions Bluetooth et localisation sont accordées (via l'observer sur `permissionsGranted`). Il est arrêté dans `onDestroy()` de l'activité, où nous appelons `stopRangingBeacons()` et `removeAllRangeNotifiers()` sur le `BeaconManager`.

Cette approche lie le monitoring au cycle de vie de l'activité : il s'arrête dès que celle-ci est détruite. Pour continuer le monitoring en arrière-plan, il faudrait utiliser un `ForegroundService` avec une notification persistante (obligatoire depuis Android 8 pour les services longue durée). La librairie `android-beacon-library` supporte nativement ce mode via un `BeaconService` découplé du cycle de vie de l'activité, ce qui permettrait de continuer la détection même lorsque l'application n'est plus au premier plan. Il faudrait alors communiquer les résultats du service au ViewModel via un mécanisme comme un `BroadcastReceiver` ou un `BoundService`.

### 1.1.3 – Tri par distance et fiabilité

Deux valeurs présentes dans les annonces permettent d'estimer la proximité d'une balise :

- **RSSI** (Received Signal Strength Indicator) : puissance du signal reçu en dBm. Plus la valeur est proche de 0, plus la balise est proche. C'est une mesure brute, directement lue par le récepteur Bluetooth.
- **Distance estimée** : calculée par la librairie à partir du RSSI et du `txPower` (puissance d'émission calibrée à 1 mètre, annoncée par la balise). La formule utilise un modèle de propagation logarithmique du type : `d = A * (RSSI / txPower)^B + C`, où A, B, C sont des constantes de calibration.

Dans notre implémentation, nous trions les balises par `smoothedDistance()` (moyenne glissante des 5 dernières distances estimées) plutôt que par la distance brute ou le RSSI instantané. Ce choix offre un tri plus stable dans le temps.

La fiabilité reste cependant limitée : le signal BLE fluctue fortement selon l'orientation du téléphone, les obstacles physiques (murs, corps humain), les réflexions multipath et les interférences sur la bande 2.4 GHz. Une erreur de plusieurs mètres sur la distance estimée est courante en conditions réelles.

---

## Manip 2 – Déterminer sa position

Une `Map` dans le `ViewModel` associe le minor de chaque balise à un nom de lieu (`39 → "Chambre"`, `70 → "Toilette"`, `96 → "Salon"`). La balise avec la `smoothedDistance()` minimale dans `_nearbyBeacons` est sélectionnée comme `_closestBeacon`. Une `LiveData<String?>` nommée `currentLocation` en est dérivée via `Transformations.map` et retourne le nom du lieu correspondant, affiché en haut de l'interface.

### 2.1.1 – Détermination de la position

Dans notre implémentation, la position est déterminée par la balise la plus proche selon la distance lissée (`smoothedDistance()`). Le lissage temporel via la moyenne glissante réduit les changements brusques de position causés par les fluctuations du signal.

Cette approche basée sur la seule proximité pourrait être améliorée par plusieurs paramètres :

- **Stabilité du RSSI** : une balise avec un signal stable sur plusieurs annonces est probablement plus fiable qu'une balise avec un signal fluctuant. On pourrait pondérer la distance par la variance du RSSI.
- **Trilatération** : avec trois balises ou plus, on pourrait calculer une position spatiale par intersection de cercles plutôt que de simplement choisir la balise la plus proche.
- **Filtrage de Kalman** : un filtre prédictif permettrait de combiner les mesures successives en tenant compte du modèle de déplacement de l'utilisateur, offrant une localisation plus fluide.

### 2.1.2 – Cas d'utilisation et limitations

Les iBeacons sont bien adaptés à :

- **La navigation en intérieur** (musées, aéroports, hôpitaux) : les balises placées dans chaque zone permettent de guider l'utilisateur là où le GPS est indisponible. Le positionnement par zone (proximité) est suffisant pour ce cas d'usage.
- **Le marketing de proximité** : envoi de notifications contextuelles lorsqu'un client passe à proximité d'un rayon ou d'un produit en magasin. Le mode monitoring (entrée/sortie de région) de la librairie est particulièrement adapté à ce scénario.

Leurs principales limitations sont la faible précision de la distance estimée (souvent plusieurs mètres d'erreur), la sensibilité aux obstacles physiques qui absorbent ou réfléchissent le signal, et les interférences avec d'autres appareils sur la bande 2.4 GHz. La nécessité d'entretenir les balises (remplacement des batteries) représente aussi un coût opérationnel non négligeable. Ces contraintes rendent les iBeacons peu adaptés à des applications nécessitant une précision inférieure au mètre, comme le suivi précis de position dans un entrepôt ou la réalité augmentée spatialisée.