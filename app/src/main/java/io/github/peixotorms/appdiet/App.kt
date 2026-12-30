package io.github.peixotorms.appdiet

import android.app.Application
import io.github.peixotorms.appdiet.data.Database
import io.github.peixotorms.appdiet.data.Photos
import io.github.peixotorms.appdiet.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    /** Lives as long as the app, so reading photos goes on when a screen is closed. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val repository by lazy { Repository(Database(this)) }
    val photos by lazy { Photos(this) }
    val analyzer by lazy { FoodAnalyzer(this) }

    override fun onCreate() {
        super.onCreate()
        scope.launch { repository.load() }
    }
}
