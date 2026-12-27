package id.sekat.app.data

import androidx.room.*
import java.util.UUID

@Entity(indices = [Index(value = ["slot"], unique = true)])
data class Profile(
    @PrimaryKey val id: String,
    val slot: Int?,
    val name: String,
    val avatarKey: String,
    val pending: Boolean = false,
) {
    fun markPending() = copy(pending = true)
    fun replacement(): Profile {
        check(pending && slot != null)
        return copy(id = UUID.randomUUID().toString(), pending = false)
    }
}

@Dao
abstract class Profiles {
    @Query("SELECT * FROM Profile ORDER BY slot")
    abstract suspend fun all(): List<Profile>

    @Insert
    protected abstract suspend fun insert(profile: Profile)

    @Update
    abstract suspend fun update(profile: Profile)

    @Transaction
    open suspend fun initialize(previous: List<Profile>): List<Profile> {
        if (all().isEmpty()) {
            for (slot in 0..1) insert(initialProfile(slot, previous))
        }
        return all()
    }

    @Delete
    protected abstract suspend fun remove(profile: Profile)

    @Transaction
    open suspend fun replace(old: Profile) {
        val fresh = old.replacement()
        remove(old)
        insert(fresh)
    }
}

fun initialProfile(slot: Int, previous: List<Profile>): Profile {
    require(slot in 0..1)
    return previous.singleOrNull { it.slot == slot && !it.pending }
        ?: Profile(UUID.randomUUID().toString(), slot,
            if (slot == 0) "Profil A" else "Profil B",
            if (slot == 0) "glasses" else "astronaut")
}

@Database(entities = [Profile::class], version = 1, exportSchema = false)
abstract class ProfileDatabase : RoomDatabase() {
    abstract fun profiles(): Profiles
}
