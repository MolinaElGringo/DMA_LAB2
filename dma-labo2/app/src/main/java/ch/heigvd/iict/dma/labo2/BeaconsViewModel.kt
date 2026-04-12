// Autheurs: Diaz Sebastian, Vuilleumier Thomas, Richard Aurélien

package ch.heigvd.iict.dma.labo2

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.map
import ch.heigvd.iict.dma.labo2.models.PersistentBeacon


class BeaconsViewModel : ViewModel() {

    private val _nearbyBeacons = MutableLiveData(mutableListOf<PersistentBeacon>())

    private val beaconLocations = mapOf(
        39 to "Chambre",
        70 to "Toilette",
        96 to "Salon"
    )

    /*
     *  Remarque
     *  Il est important que le contenu de la LiveData nearbyBeacons, écoutée par l'interface
     *  graphique, soit immutable. Si on réalise "juste" un cast de la MutableLiveData vers la
     *  LiveData, par ex:
     *  val nearbyBeacons : LiveData<MutableList<PersistentBeacon>> = _nearbyBeacons
     *  L'interface graphique disposera d'une référence vers la même instance de liste encapsulée
     *  dans la MutableLiveData et la LiveData, contenant les références vers les mêmes
     *  instances de PersistentBeacon.
     *
     *  Ce qui implique que lorsque nous mettrons à jour les données de _nearbyBeacons après une
     *  annonce de la librairie, la liste référencée dans l'adapteur de la RecyclerView (qui est
     *  la même) sera également modifiée, créant ainsi une désynchronisation entre les données
     *  affichées à l'écran et les données présentent dans l'adapteur. Les deux listes étant
     *  strictement les mêmes, DiffUtil ne détectera aucun changement et l'interface graphique ne
     *  sera pas mise à jour.
     *  La solution présentée ici est de réaliser une projection d'une MutableList vers une List et
     *  une copie profonde de toutes les instances de PersistentBeacon qu'elle contient.
     */
    val nearbyBeacons: LiveData<List<PersistentBeacon>> = _nearbyBeacons.map { l ->
        l.map { it.deepCopy() }
    }

    private val _closestBeacon = MutableLiveData<PersistentBeacon?>(null)
    val closestBeacon: LiveData<PersistentBeacon?> get() = _closestBeacon

    val currentLocation: LiveData<String?> = _closestBeacon.map { beacon ->
        beacon?.let { beaconLocations[it.minor] }
    }

    companion object {
        private const val BEACON_TIMEOUT_MS = 5000L
        private const val HISTORY_SIZE = 5
    }

    fun updateBeacons(beacons: List<PersistentBeacon>) {
        val now = System.currentTimeMillis()
        val currentList = _nearbyBeacons.value ?: mutableListOf()

        val filteredBeacons = beacons.filter { it.minor in beaconLocations.keys }

        for (beacon in filteredBeacons) {
            val existing = currentList.find {
                it.major == beacon.major && it.minor == beacon.minor
            }
            if (existing != null) {
                existing.distanceHistory.addLast(beacon.distance)
                if (existing.distanceHistory.size > HISTORY_SIZE) {
                    existing.distanceHistory.removeFirst()
                }
                existing.distance = beacon.distance
                existing.rssi = beacon.rssi
                existing.lastSeen = now
            } else {
                beacon.lastSeen = now
                currentList.add(beacon)
            }
        }

        // Supprime les balises non détectées depuis BEACON_TIMEOUT_MS
        currentList.removeAll { now - it.lastSeen > BEACON_TIMEOUT_MS }

        _nearbyBeacons.postValue(currentList)
        _closestBeacon.postValue(currentList.minByOrNull { it.smoothedDistance() })
    }

}
