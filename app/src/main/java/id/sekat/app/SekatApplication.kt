package id.sekat.app

import android.app.Application
import androidx.room.Room
import id.sekat.app.data.MONITOR_MIGRATION
import id.sekat.app.data.PROFILE_MIGRATION
import id.sekat.app.data.ProfileDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The store lives as long as the process. No Activity, WebView or unlocked state is retained. */
class SekatApplication : Application() {
    internal val database by lazy {
        Room.databaseBuilder(this, ProfileDatabase::class.java, DATABASE)
            .addMigrations(PROFILE_MIGRATION, MONITOR_MIGRATION).build()
    }

    override fun onCreate() {
        super.onCreate()
        if (getProcessName() != packageName) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Warm only the shared stores. The ViewModel still checks current lock and deletion state.
        // A receiver-only process must not seed profiles, navigate, or create a new database.
        scope.launch {
            runCatching { preferences.data.first() }
        }
        scope.launch {
            runCatching {
                if (getDatabasePath(DATABASE).exists()) database.profiles().initialized()
            }
        }
    }

    private companion object {
        const val DATABASE = "webview-profiles.db"
    }
}
