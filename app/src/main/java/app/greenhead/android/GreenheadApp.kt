package app.greenhead.android

import android.app.Application
import app.greenhead.android.data.GreenheadDatabase
import app.greenhead.android.data.WeatherRepository
import app.greenhead.android.alerts.PushAlerts
import app.greenhead.android.hunt.HuntNotifier
import org.osmdroid.config.Configuration

class GreenheadApp : Application() {
    lateinit var db: GreenheadDatabase
        private set
    lateinit var weather: WeatherRepository
        private set

    override fun onCreate() {
        super.onCreate()
        db = GreenheadDatabase.create(this)
        weather = WeatherRepository(db.weather())
        Configuration.getInstance().apply {
            userAgentValue = "Greenhead-Android"
            osmdroidBasePath = cacheDir.resolve("osmdroid")
            osmdroidTileCache = cacheDir.resolve("osmdroid/tiles")
        }
        HuntNotifier.createChannel(this)
        PushAlerts.createChannel(this)
    }
}
