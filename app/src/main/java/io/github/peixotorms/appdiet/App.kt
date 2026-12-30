package io.github.peixotorms.appdiet

import android.app.Application
import android.util.Log
import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraXConfig
import io.github.peixotorms.appdiet.data.Database
import io.github.peixotorms.appdiet.data.Photos
import io.github.peixotorms.appdiet.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application(), CameraXConfig.Provider {
    /** Lives as long as the app, so reading photos goes on when a screen is closed. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val repository by lazy { Repository(Database(this)) }
    val photos by lazy { Photos(this) }
    val analyzer by lazy { FoodAnalyzer(this) }

    /** Food is in front of the back camera. Not looking for others opens it faster. */
    override fun getCameraXConfig(): CameraXConfig = CameraXConfig.Builder.fromConfig(Camera2Config.defaultConfig())
        .setAvailableCamerasLimiter(CameraSelector.DEFAULT_BACK_CAMERA).setMinimumLoggingLevel(Log.WARN).build()

    override fun onCreate() {
        super.onCreate()
        scope.launch { repository.load() }
    }
}
