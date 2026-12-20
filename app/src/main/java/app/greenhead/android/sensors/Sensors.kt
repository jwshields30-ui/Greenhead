package app.greenhead.android.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.greenhead.core.Geo
import app.greenhead.core.LatLon

/** Live GPS fix while the composable is on screen. Caller must hold a location permission. */
@SuppressLint("MissingPermission")
@Composable
fun rememberLiveLocation(enabled: Boolean): Location? {
    val context = LocalContext.current
    var fix by remember { mutableStateOf<Location?>(null) }
    DisposableEffect(enabled) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!enabled || !granted) return@DisposableEffect onDispose { }
        val lm = context.getSystemService(LocationManager::class.java)
        val listener = LocationListener { fix = it }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { lm.isProviderEnabled(it) }
        providers.forEach { p ->
            lm.getLastKnownLocation(p)?.let { if (fix == null || it.time > fix!!.time) fix = it }
            lm.requestLocationUpdates(p, 1000L, 0f, listener, Looper.getMainLooper())
        }
        onDispose { lm.removeUpdates(listener) }
    }
    return fix
}

@SuppressLint("MissingPermission")
fun lastKnownLocation(context: Context): LatLon? {
    val lm = context.getSystemService(LocationManager::class.java)
    return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
        ?.let { LatLon(it.latitude, it.longitude) }
}

/** Device heading in degrees from true north (when a location is known), smoothed. */
@Composable
fun rememberHeading(location: Location?): Float? {
    val context = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    val declination = location?.let {
        GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis()).declination
    } ?: 0f
    DisposableEffect(declination) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val rot = FloatArray(9)
        val remapped = FloatArray(9)
        val orient = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                // Phone held upright, pointing the back camera at the target.
                SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                SensorManager.getOrientation(remapped, orient)
                val raw = Geo.normalize(Math.toDegrees(orient[0].toDouble()) + declination).toFloat()
                val prev = heading
                heading = if (prev == null) raw else Geo.normalize(prev + Geo.signedDelta(prev.toDouble(), raw.toDouble()) * 0.2).toFloat()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    return heading
}
