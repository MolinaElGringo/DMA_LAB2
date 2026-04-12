package ch.heigvd.iict.dma.labo2.models

import androidx.recyclerview.widget.DiffUtil
import java.util.*

data class PersistentBeacon(
    var id: Long = nextId++,
    var major: Int,
    var minor: Int,
    var uuid: UUID,
    var rssi: Int,
    var txPower: Int,
    var distance: Double,
    var lastSeen: Long = System.currentTimeMillis(),
    val distanceHistory: ArrayDeque<Double> = ArrayDeque()
) {
    fun smoothedDistance(): Double {
        return if (distanceHistory.isEmpty()) distance
        else distanceHistory.average()
    }

    fun deepCopy(): PersistentBeacon {
        return PersistentBeacon(
            id = id, major = major, minor = minor, uuid = uuid,
            rssi = rssi, txPower = txPower, distance = distance,
            lastSeen = lastSeen,
            distanceHistory = ArrayDeque(distanceHistory)
        )
    }

    companion object {
        private var nextId = 0L
    }
}

class PersistentBeaconDiffCallback(
    private val oldList: List<PersistentBeacon>,
    private val newList: List<PersistentBeacon>
) : DiffUtil.Callback() {

    override fun getOldListSize() = oldList.size
    override fun getNewListSize() = newList.size

    override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int) =
        oldList[oldItemPosition].major == newList[newItemPosition].major &&
                oldList[oldItemPosition].minor == newList[newItemPosition].minor

    override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
        val old = oldList[oldItemPosition]
        val new = newList[newItemPosition]
        return old.rssi == new.rssi &&
                old.distance == new.distance
    }
}