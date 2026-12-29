package id.sekat.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import id.sekat.app.data.MONITOR_MIGRATION
import id.sekat.app.data.CLEANUP_MIGRATION
import id.sekat.app.data.PROFILE_MIGRATION
import id.sekat.app.data.ProfileDatabase
import id.sekat.app.data.Profile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal val Context.preferences by preferencesDataStore("profile_display")

/** The store lives as long as the process. No Activity, WebView or unlocked state is retained. */
class SekatApplication : Application() {
    private var firstRead: Deferred<Pair<List<Profile>, List<String>>?>? = null
    private var firstSettings: Deferred<Preferences>? = null
    internal val database by lazy {
        Room.databaseBuilder(this, ProfileDatabase::class.java, DATABASE)
            .addMigrations(PROFILE_MIGRATION, MONITOR_MIGRATION, CLEANUP_MIGRATION).build()
    }

    override fun onCreate() {
        super.onCreate()
        if (getProcessName() != packageName) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Existing metadata can load before the first Activity. Never seed from a receiver.
        firstRead = scope.async {
            if (getDatabasePath(DATABASE).exists()) existingProfiles() else null
        }
        firstSettings = scope.async { preferences.data.first() }
    }

    // The first model is the only writer. Never reuse this read after a model can change the lock.
    internal suspend fun takeInitialSettings(): Preferences {
        val pending = firstSettings
        firstSettings = null
        return pending?.await() ?: preferences.data.first()
    }

    // Called on main before any model mutation. Consume at most once, including on failure.
    internal suspend fun takeInitialProfiles(): Pair<List<Profile>, List<String>>? {
        val pending = firstRead
        firstRead = null
        return if (pending != null) pending.await() else withContext(Dispatchers.IO) { existingProfiles() }
    }

    private suspend fun existingProfiles(): Pair<List<Profile>, List<String>>? {
        val dao = database.profiles()
        val rows = dao.dashboard()
        if (rows.isEmpty() && !dao.initialized()) return null
        return rows.map { it.profile } to rows.mapNotNull { if (it.monitored) it.profile.id else null }
    }

    private companion object {
        const val DATABASE = "webview-profiles.db"
    }
}
