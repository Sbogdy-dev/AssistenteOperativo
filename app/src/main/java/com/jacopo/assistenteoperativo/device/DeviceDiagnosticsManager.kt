package com.jacopo.assistenteoperativo.device

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.io.File

/**
 * Modello dati che contiene le metriche diagnostiche istantanee del dispositivo.
 */
data class DiagnosticsMetrics(
    val batteryPercentage: Int,
    val availableRamGb: Double,
    val totalRamGb: Double,
    val availableStorageGb: Double,
    val totalStorageGb: Double,
    val isGpsEnabled: Boolean,
    val hasAccelerometer: Boolean,
    val isProximitySensorActive: Boolean
)

/**
 * Gestore dedicato all'interrogazione dell'hardware e del sistema operativo Android.
 */
class DeviceDiagnosticsManager(private val context: Context) {

    /**
     * Recupera tutte le metriche hardware correnti in un unico blocco dati.
     */
    fun getMetrics(): DiagnosticsMetrics {
        return DiagnosticsMetrics(
            batteryPercentage = getBatteryLevel(),
            availableRamGb = getAvailableRam(),
            totalRamGb = getTotalRam(),
            availableStorageGb = getAvailableStorage(),
            totalStorageGb = getTotalStorage(),
            isGpsEnabled = isGpsEnabled(),
            hasAccelerometer = hasAccelerometer(),
            isProximitySensorActive = hasProximitySensor()
        )
    }

    private fun isGpsEnabled(): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
        return locationManager?.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ?: false
    }

    private fun hasAccelerometer(): Boolean {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager
        return sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) != null
    }

    private fun hasProximitySensor(): Boolean {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager
        return sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_PROXIMITY) != null
    }

    /**
     * Legge la percentuale attuale della batteria tramite il BatteryManager.
     */
    private fun getBatteryLevel(): Int {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    /**
     * Calcola la RAM libera nel sistema trasformandola in Gigabyte.
     */
    private fun getAvailableRam(): Double {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.availMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
    }

    /**
     * Calcola la RAM totale del dispositivo trasformandola in Gigabyte.
     */
    private fun getTotalRam(): Double {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
    }

    /**
     * Calcola lo spazio di archiviazione disponibile nella memoria interna.
     */
    private fun getAvailableStorage(): Double {
        val path: File = Environment.getDataDirectory()
        val stat = StatFs(path.path)
        val blockSize = stat.blockSizeLong
        val availableBlocks = stat.availableBlocksLong
        return (availableBlocks * blockSize).toDouble() / (1024.0 * 1024.0 * 1024.0)
    }

    /**
     * Calcola lo spazio di archiviazione totale della memoria interna.
     */
    private fun getTotalStorage(): Double {
        val path: File = Environment.getDataDirectory()
        val stat = StatFs(path.path)
        val blockSize = stat.blockSizeLong
        val totalBlocks = stat.blockCountLong
        return (totalBlocks * blockSize).toDouble() / (1024.0 * 1024.0 * 1024.0)
    }
}