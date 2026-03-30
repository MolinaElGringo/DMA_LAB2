# LAB 2 DMA
## Auteurs
- Groupe 1

---

Classe : DMA 2025-26

Date : 30.03.2026

---

## Introduction

Ce laboratoire porte sur le positionnement en intérieur à l'aide de balises Bluetooth Low Energy (iBeacons). L'objectif est de développer une application Android capable de détecter les balises à proximité, d'afficher leurs données brutes, et de déterminer la position du smartphone en fonction de la balise la plus proche.

---

## Manip 1 – Lister les balises à portée

Nous avons intégré la librairie `android-beacon-library` (v2.21.2). Les iBeacons utilisant un format propriétaire Apple, il est nécessaire d'ajouter manuellement le parser au `BeaconManager`. Le ranging est démarré uniquement après que les permissions sont accordées, via un observer sur la `LiveData` `permissionsGranted`.

Dans le callback `addRangeNotifier`, chaque `Beacon` reçu est converti en `PersistentBeacon` et passé au `ViewModel` via `updateBeacons()`. Cette méthode fusionne les nouvelles balises avec la liste existante plutôt que de la remplacer : si une balise avec le même `major/minor` existe déjà, ses valeurs sont mises à jour en conservant son `id` original ; sinon elle est ajoutée. Nous filtrons également les balises pour ne conserver que celles de notre groupe (minors 39, 70, 96).

### 1.1.1 – Lissage des annonces

Non, toutes les balises ne sont pas forcément présentes dans chaque annonce — le signal BLE est instable et une balise peut manquer une annonce sans avoir quitté la portée. La fusion décrite ci-dessus permet de lisser ce comportement : une balise reste dans la liste même si elle est momentanément absente d'une annonce.

### 1.1.2 – Monitoring en arrière-plan

Sans service dédié, le monitoring s'arrête dès que l'activité n'est plus active. Pour continuer en arrière-plan, il faudrait utiliser un `ForegroundService` (obligatoire depuis Android 8). La librairie supporte nativement ce mode via un `BeaconService` indépendant du cycle de vie de l'activité. Dans notre implémentation actuelle, le monitoring est démarré à l'obtention des permissions et ne gère pas l'arrière-plan.

### 1.1.3 – Tri par distance et fiabilité

Deux valeurs permettent d'estimer la distance : le **RSSI** (puissance du signal reçu en dBm) et la **distance estimée** calculée par la librairie à partir du RSSI et du `txPower`. Nous utilisons la distance estimée pour déterminer la balise la plus proche. La fiabilité reste cependant faible : le signal fluctue fortement selon l'orientation du téléphone, les obstacles et les interférences — une erreur de plusieurs mètres est courante.

---

## Manip 2 – Déterminer sa position

Une `Map` dans le `ViewModel` associe le minor de chaque balise à un nom de lieu (`39 → "Chambre"`, `70 → "Toilette"`, `96 → "Salon"`). La balise avec la distance minimale dans `_nearbyBeacons` est sélectionnée comme `_closestBeacon`. Une `LiveData<String?>` nommée `currentLocation` en est dérivée et retourne le nom du lieu correspondant, affiché en haut de l'interface.

### 2.1.1 – Détermination de la position

Dans notre implémentation, la position est déterminée uniquement par la balise la plus proche selon la distance estimée. Cette approche est simple mais peut être améliorée. La stabilité du signal sur plusieurs annonces pourrait être prise en compte pour éviter les changements brusques. Une trilatération à partir des distances de trois balises permettrait également une localisation plus précise que la simple proximité.

### 2.1.2 – Cas d'utilisation et limitations

Les iBeacons sont bien adaptés à la navigation en intérieur (musées, aéroports, hôpitaux) et au marketing de proximité (notifications contextuelles en magasin), deux domaines où le GPS est indisponible ou insuffisant.

Leurs principales limitations sont la faible précision de la distance estimée (souvent plusieurs mètres d'erreur), la sensibilité aux obstacles physiques qui absorbent ou réfléchissent le signal, et les interférences avec d'autres appareils sur la bande 2.4 GHz. Ces contraintes rendent les iBeacons peu adaptés à des applications nécessitant une précision inférieure au mètre.