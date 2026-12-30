package id.sekat.app.data

import id.sekat.app.tr
import id.sekat.app.browser.HOME
import id.sekat.app.browser.origin
import java.util.UUID

const val PROFILE_LIMIT = 50

fun defaultBatchSize(existing: Int) = (PROFILE_LIMIT - existing).coerceIn(0, 5)

data class DraftErrors(
    val name: String? = null,
    val count: String? = null,
    val first: String? = null,
    val group: String? = null,
    val home: String? = null,
    val form: String? = null,
) {
    val message get() = form ?: name ?: count ?: first ?: group ?: home
}

data class ProfileDraft(
    val name: String,
    val avatar: String,
    val group: String = "",
    val home: String = HOME,
    val count: Int = 1,
    val first: Int = 1,
) {
    fun names(): List<String> {
        if (count !in 1..PROFILE_LIMIT || first !in 1..9999 || first + count > 10000) return emptyList()
        return if (count == 1) listOf(name.trim()) else List(count) {
            "${name.trim()} ${(first + it).toString().padStart(2, '0')}"
        }
    }

    fun error(rows: List<Profile>, original: Profile?) = errors(rows, original).message

    fun errors(rows: List<Profile>, original: Profile?): DraftErrors {
        if (original != null && (original !in rows || count != 1)) return DraftErrors(
            form = tr("Profil sudah berubah. Buka ulang formulir.", "This profile changed. Reopen the form."))
        val labels = names()
        val conflict = labels.firstOrNull { candidate ->
            rows.any { it.id != original?.id && it.groupName.equals(group.trim(), true) && it.name.equals(candidate, true) }
        }
        return DraftErrors(
            name = when {
                name.isBlank() || name.trim().length > 40 || labels.any { it.length > 40 } ->
                    tr("Nama harus berisi 1–40 karakter, termasuk nomor.", "Use 1–40 characters, including the number.")
                conflict != null -> tr("Nama $conflict sudah dipakai di grup ini.", "The name $conflict is already taken in this group.")
                else -> null
            },
            count = when {
                count < 1 -> tr("Isi minimal 2 profil atau pilih Satu.", "Enter at least 2 profiles or choose Single.")
                original == null && count > PROFILE_LIMIT - rows.size ->
                    tr("Maksimal 50 profil, termasuk yang menunggu penghapusan.", "Limit of 50 profiles, including those pending deletion.")
                else -> null
            },
            first = if (first !in 1..9999 || (count in 1..PROFILE_LIMIT && first + count > 10000))
                tr("Nomor awal dan akhir harus antara 1 dan 9999.", "Start and end numbers must be between 1 and 9999.") else null,
            group = if (group.trim().length > 32) tr("Nama grup maksimal 32 karakter.", "Use up to 32 characters for the group name.") else null,
            home = if (home.trim().length > 2048 || origin(home.trim()) == null)
                tr("Gunakan alamat HTTPS tanpa informasi login.", "Use an HTTPS address without login details.") else null,
        )
    }

    fun build(rows: List<Profile>, original: Profile?): List<Profile> {
        require(error(rows, original) == null)
        val canonical = rows.firstOrNull { it.groupName.equals(group.trim(), true) }?.groupName ?: group.trim()
        val occupied = rows.mapNotNull { it.slot }.toSet()
        val slots = (0 until PROFILE_LIMIT).filterNot(occupied::contains)
        return names().mapIndexed { index, label ->
            val base = original ?: Profile(UUID.randomUUID().toString(), slots[index], label, avatar)
            base.copy(name = label, avatarKey = avatar, homepage = home.trim(), groupName = canonical)
        }
    }
}

fun Profile.matches(query: String): Boolean {
    val term = query.trim()
    return name.contains(term, true) || groupName.contains(term, true) ||
        origin(homepage)?.removePrefix("https://")?.contains(term, true) == true
}
