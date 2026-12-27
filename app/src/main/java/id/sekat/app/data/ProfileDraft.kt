package id.sekat.app.data

import id.sekat.app.tr
import id.sekat.app.browser.HOME
import id.sekat.app.browser.origin
import java.util.UUID

const val PROFILE_LIMIT = 50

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

    fun error(rows: List<Profile>, original: Profile?): String? {
        if (original != null && (original !in rows || count != 1)) return tr("Profil sudah berubah. Buka ulang formulir.", "This profile changed. Reopen the form.")
        if (name.isBlank() || names().any { it.length > 40 }) return tr("Nama harus berisi 1–40 karakter, termasuk nomor.", "Use 1–40 characters, including the number.")
        if (names().isEmpty()) return tr("Periksa jumlah dan rentang nomor 1–9999.", "Check the count and number range (1–9999).")
        if (original == null && count + rows.size > PROFILE_LIMIT) return tr("Maksimal 50 profil, termasuk yang menunggu penghapusan.", "Limit of 50 profiles, including those pending deletion.")
        if (group.trim().length > 32) return tr("Nama grup maksimal 32 karakter.", "Use up to 32 characters for the group name.")
        if (home.trim().length > 2048 || origin(home.trim()) == null) return tr("Gunakan alamat HTTPS tanpa informasi login.", "Use an HTTPS address without login details.")
        val conflict = names().firstOrNull { candidate ->
            rows.any { it.id != original?.id && it.groupName.equals(group.trim(), true) && it.name.equals(candidate, true) }
        }
        return conflict?.let { tr("Nama $it sudah dipakai di grup ini.", "The name $it is already taken in this group.") }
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
