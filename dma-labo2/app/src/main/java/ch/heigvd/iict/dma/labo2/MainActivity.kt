// Autheurs: Diaz Sebastian, Vuilleumier Thomas, Richard Aurélien

package ch.heigvd.iict.dma.labo2

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.MutableLiveData
import androidx.recyclerview.widget.LinearLayoutManager
import ch.heigvd.iict.dma.labo2.databinding.ActivityMainBinding
import ch.heigvd.iict.dma.labo2.models.PersistentBeacon
import org.altbeacon.beacon.BeaconManager
import org.altbeacon.beacon.BeaconParser
import org.altbeacon.beacon.Region

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var region: Region

    private val beaconsViewModel: BeaconsViewModel by viewModels()
    private val permissionsGranted = MutableLiveData(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Obtention du beacon manager + ajout du parser iBeacon
        val bm = BeaconManager.getInstanceForApplication(this)
        bm.beaconParsers.add(
            BeaconParser().setBeaconLayout("m:2-3=0215,i:4-19,i:20-21,i:22-23,p:24-24")
        )

        // Région pour scanner toutes les balises
        region = Region("all-beacons-region", null, null, null)

        permissionsGranted.observe(this) { granted ->
            if (granted) {
                bm.addRangeNotifier { beacons, _ ->
                    val persistentBeacons = beacons.map { beacon ->
                        PersistentBeacon(
                            major = beacon.id2.toInt(),
                            minor = beacon.id3.toInt(),
                            uuid = beacon.id1.toUuid(),
                            rssi = beacon.rssi,
                            txPower = beacon.txPower,
                            distance = beacon.distance
                        )
                    }
                    beaconsViewModel.updateBeacons(persistentBeacons)
                }
                bm.startRangingBeacons(region)
            }
        }

        // Edge-to-edge padding
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setSupportActionBar(binding.toolbar)

        // Vérification Bluetooth activé
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        try {
            if (!bluetoothManager.adapter.isEnabled) {
                Toast.makeText(this, R.string.ble_unavailable, Toast.LENGTH_SHORT).show()
                finish()
            }
        } catch (_: Exception) { }

        // Demande des permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            requestBeaconsPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            )
        } else {
            requestBeaconsPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        // Init RecyclerView
        val beaconAdapter = BeaconsAdapter()
        binding.beaconsList.adapter = beaconAdapter
        binding.beaconsList.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)

        // Observer la position
        beaconsViewModel.currentLocation.observe(this) { location ->
            val beacon = beaconsViewModel.closestBeacon.value
            if (beacon != null && location != null) {
                binding.location.text =
                    "${beacon.major} - ${beacon.minor} (${String.format("%.2f", beacon.distance)} m.)\n$location"
            } else {
                binding.location.text = getString(R.string.no_beacons)
            }
        }

        // Observer la liste des balises
        beaconsViewModel.nearbyBeacons.observe(this) { nearbyBeacons ->
            if (nearbyBeacons.isNotEmpty()) {
                binding.beaconsList.visibility = View.VISIBLE
                binding.beaconsListEmpty.visibility = View.INVISIBLE
            } else {
                binding.beaconsList.visibility = View.INVISIBLE
                binding.beaconsListEmpty.visibility = View.VISIBLE
            }
            beaconAdapter.items = nearbyBeacons
        }
    }

    // Arrêter le ranging quand l'activité est détruite
    override fun onDestroy() {
        super.onDestroy()
        try {
            val bm = BeaconManager.getInstanceForApplication(this)
            bm.stopRangingBeacons(region)
            bm.removeAllRangeNotifiers()
        } catch (_: Exception) { }
    }

    private val requestBeaconsPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val isBLEScanGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                permissions.getOrDefault(Manifest.permission.BLUETOOTH_SCAN, false)
            else true

            val isFineLocationGranted =
                permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false)
            val isCoarseLocationGranted =
                permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false)

            if (isBLEScanGranted && (isFineLocationGranted || isCoarseLocationGranted)) {
                permissionsGranted.postValue(true)
            } else {
                Toast.makeText(this, R.string.ibeacon_feature_unavailable, Toast.LENGTH_SHORT).show()
                permissionsGranted.postValue(false)
            }
        }
}