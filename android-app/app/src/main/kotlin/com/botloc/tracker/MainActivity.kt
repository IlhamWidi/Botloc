package com.botloc.tracker

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.botloc.tracker.databinding.ActivityMainBinding
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var isRegisteringToken = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        continueSetupFlow()
    }

    private val foregroundLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            continueSetupFlow()
        } else {
            Toast.makeText(this, "Izin lokasi diperlukan agar Botloc dapat bekerja.", Toast.LENGTH_LONG).show()
            updateStatusUi()
        }
    }

    private val backgroundLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                this,
                "Pilih 'Allow all the time' agar lokasi tetap bisa diambil saat app tertutup.",
                Toast.LENGTH_LONG
            ).show()
        }
        continueSetupFlow()
    }

    private val batteryOptimizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        continueSetupFlow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnSetup.setOnClickListener {
            continueSetupFlow()
        }

        binding.btnRecheck.setOnClickListener {
            syncFcmTokenIfNeeded()
            updateStatusUi()
        }

        updateStatusUi()
        syncFcmTokenIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        updateStatusUi()
    }

    private fun continueSetupFlow() {
        // Langkah 1: Izin notifikasi (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        // Langkah 2: Izin lokasi foreground ("Allow while using the app")
        if (!hasForegroundLocation()) {
            foregroundLocationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }

        // Langkah 3: Izin lokasi background terpisah ("Allow all the time", Android 10+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBackgroundLocation()) {
            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            return
        }

        // Langkah 4: Whitelist battery optimization (disarankan agar FCM tidak ditunda Doze/OEM)
        if (!isIgnoringBatteryOptimizations()) {
            requestIgnoreBatteryOptimizations()
            return
        }

        // Langkah 5: Pastikan token FCM terdaftar ke backend
        syncFcmTokenIfNeeded()
        updateStatusUi()
    }

    private fun syncFcmTokenIfNeeded() {
        if (isRegisteringToken) return
        isRegisteringToken = true
        lifecycleScope.launch {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                if (!TokenRegistrar.isTokenRegistered(this@MainActivity, token)) {
                    TokenRegistrar.registerToken(this@MainActivity, token)
                }
            } catch (_: Exception) {
                // Akan dicoba ulang saat user tap Cek Ulang Status atau saat onNewToken
            } finally {
                isRegisteringToken = false
                updateStatusUi()
            }
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimizations() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        batteryOptimizationLauncher.launch(intent)
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasForegroundLocation(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun hasBackgroundLocation(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = getSystemService(PowerManager::class.java) ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun updateStatusUi() {
        val notifOk = hasNotificationPermission()
        val fgLocOk = hasForegroundLocation()
        val bgLocOk = hasBackgroundLocation()
        val batteryOk = isIgnoringBatteryOptimizations()

        val statusText = buildString {
            appendLine("1. Izin Notifikasi: ${if (notifOk) "Aktif" else "Belum"}")
            appendLine("2. Lokasi Foreground: ${if (fgLocOk) "Aktif" else "Belum"}")
            appendLine("3. Lokasi Background (All the time): ${if (bgLocOk) "Aktif" else "Belum"}")
            appendLine("4. Bebas Battery Optimization: ${if (batteryOk) "Aktif" else "Belum"}")
            if (notifOk && fgLocOk && bgLocOk && batteryOk) {
                appendLine()
                append(getString(R.string.setup_done))
            }
        }

        binding.tvStatus.text = statusText
        binding.btnSetup.isEnabled = !(notifOk && fgLocOk && bgLocOk && batteryOk)
    }
}
