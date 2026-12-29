package id.sekat.app.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import id.sekat.app.browser.HOME
import java.util.UUID

// REVIEW preserves the two-step decision for deletions started by older versions.
enum class Cleanup { REVIEW, RESET, DELETE }

@Entity(indices = [Index(value = ["slot"], unique = true)])
data class Profile(
    @PrimaryKey val id: String,
    val slot: Int?,
    val name: String,
    val avatarKey: String,
    val pending: Boolean = false,
    @ColumnInfo(defaultValue = "''") val groupName: String = "",
    @ColumnInfo(defaultValue = "'https://muse.ai/'") val homepage: String = HOME,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val protectedAccess: Boolean = false,
    @ColumnInfo(defaultValue = "'REVIEW'") val cleanup: Cleanup = Cleanup.REVIEW,
) {
    fun markPending(action: Cleanup = Cleanup.REVIEW): Profile {
        check(!pending)
        return copy(pending = true, cleanup = action)
    }
    fun replacement(): Profile {
        check(pending && slot != null && cleanup != Cleanup.DELETE)
        return copy(id = UUID.randomUUID().toString(), pending = false, cleanup = Cleanup.REVIEW)
    }
}

@Entity
data class ProfileGroup(@PrimaryKey val name: String)

val PROFILE_MIGRATION = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Profile ADD COLUMN groupName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Profile ADD COLUMN homepage TEXT NOT NULL DEFAULT 'https://muse.ai/'")
        db.execSQL("ALTER TABLE Profile ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE ProfileGroup (name TEXT NOT NULL PRIMARY KEY)")
        db.execSQL("INSERT INTO ProfileGroup(name) VALUES ('')")
    }
}

@Entity(foreignKeys = [ForeignKey(entity = Profile::class, parentColumns = ["id"],
    childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)])
data class MonitorEntry(@PrimaryKey val profileId: String)

val MONITOR_MIGRATION = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Profile ADD COLUMN protectedAccess INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE MonitorEntry (profileId TEXT NOT NULL PRIMARY KEY, " +
            "FOREIGN KEY(profileId) REFERENCES Profile(id) ON DELETE CASCADE)")
    }
}

val CLEANUP_MIGRATION = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Profile ADD COLUMN cleanup TEXT NOT NULL DEFAULT 'REVIEW'")
    }
}

data class DashboardRow(@Embedded val profile: Profile, val monitored: Boolean)

@Dao
abstract class Profiles {
    // Only called on Dispatchers.IO. Read both tables from the same SQLite snapshot.
    @Query("SELECT p.*, (m.profileId IS NOT NULL) AS monitored FROM Profile p " +
        "LEFT JOIN MonitorEntry m ON m.profileId = p.id ORDER BY p.slot")
    abstract fun dashboard(): List<DashboardRow>

    @Query("SELECT profileId FROM MonitorEntry")
    abstract suspend fun monitored(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun join(entries: List<MonitorEntry>)

    @Query("DELETE FROM MonitorEntry WHERE profileId = :id")
    abstract suspend fun leave(id: String)

    @Transaction
    open suspend fun beginErase(item: Profile) {
        leave(item.id)
        check(item.pending)
        update(item)
    }

    @Query("SELECT * FROM Profile ORDER BY slot")
    abstract suspend fun all(): List<Profile>

    @Insert
    protected abstract suspend fun insert(profile: Profile)

    @Update
    abstract suspend fun update(profile: Profile)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addGroup(group: ProfileGroup)

    @Query("SELECT EXISTS(SELECT 1 FROM ProfileGroup WHERE name = '')")
    abstract suspend fun initialized(): Boolean

    @Query("DELETE FROM ProfileGroup WHERE name != '' AND name NOT IN (SELECT groupName FROM Profile)")
    protected abstract suspend fun pruneGroups()

    @Query("UPDATE Profile SET pinned = :pin WHERE id IN (:ids) AND pending = 0")
    abstract suspend fun pin(ids: List<String>, pin: Boolean)

    @Transaction
    open suspend fun initialize(previous: List<Profile>): List<Profile> {
        if (!initialized()) {
            // The default group survives deletion of the last profile.
            addGroup(ProfileGroup(""))
            if (all().isEmpty()) for (slot in 0..1) insert(initialProfile(slot, previous))
        }
        return all()
    }

    @Delete
    protected abstract suspend fun remove(profile: Profile)

    @Transaction
    open suspend fun save(profiles: List<Profile>, creating: Boolean) {
        addGroup(ProfileGroup(profiles.first().groupName))
        for (item in profiles) {
            when {
                creating -> insert(item)
                item.pending -> {
                    remove(item)
                    insert(item.replacement())
                }
                else -> update(item)
            }
        }
        pruneGroups()
    }

    @Transaction
    open suspend fun discard(item: Profile) {
        require(item.pending)
        remove(item)
        pruneGroups()
    }
}

fun initialProfile(slot: Int, previous: List<Profile>): Profile {
    require(slot in 0..1)
    return previous.singleOrNull { it.slot == slot && !it.pending }
        ?: Profile(UUID.randomUUID().toString(), slot,
            if (slot == 0) "Profil A" else "Profil B",
            if (slot == 0) "glasses" else "astronaut")
}

@Database(entities = [Profile::class, ProfileGroup::class, MonitorEntry::class], version = 4, exportSchema = false)
abstract class ProfileDatabase : RoomDatabase() {
    abstract fun profiles(): Profiles
}
