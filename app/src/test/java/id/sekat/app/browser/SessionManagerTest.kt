package id.sekat.app.browser

import id.sekat.app.data.Profile
import id.sekat.app.data.Cleanup
import id.sekat.app.data.ProfileDraft
import id.sekat.app.data.defaultBatchSize
import id.sekat.app.data.initialProfile
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class SessionManagerTest {
    private val a = Tab(UUID(0, 1).toString())
    private val b = Tab(UUID(0, 2).toString())
    private var time = 0L
    private val closed = mutableListOf<Tab>()
    private fun owner(capacity: Int = 3) =
        SessionManager<Tab>({ time }, capacity) { closed.add(it) }

    @Test fun resetRetainsProtectionButRotatesIdentity() {
        val old = Profile(a.profileId, 0, "A", "chef", pinned = true, protectedAccess = true, groupName = "Team")
        val next = old.markPending(Cleanup.RESET).replacement()
        assertNotEquals(old.id, next.id)
        assertEquals(old, next.copy(id = old.id))
    }

    @Test fun deletionCannotBeChangedIntoReset() {
        val old = Profile(a.profileId, 0, "A", "chef").markPending(Cleanup.DELETE)
        assertThrows(IllegalStateException::class.java) { old.replacement() }
        assertThrows(IllegalStateException::class.java) { old.markPending(Cleanup.RESET) }
    }

    @Test fun pressureKeepsActivePopupPathAndTrimsUnrelatedTab() {
        val sessions = owner()
        val child = Tab(a.profileId, "child")
        sessions.show(b, true) { b }
        sessions.show(a, true) { a }
        sessions.show(child, true, a) { child }
        sessions.trim(pressure = true)
        assertEquals(listOf(b), closed)
        assertTrue(sessions.hasChildren(a))
        sessions.release(child)
        assertFalse(sessions.hasChildren(a))
        assertSame(a, sessions.show(a, true) { error("unexpected reload") })
    }

    @Test fun pressureReleasesInactivePopupTree() {
        val sessions = owner()
        val child = Tab(a.profileId, "child")
        sessions.show(a, true) { a }
        sessions.show(child, true, a) { child }
        sessions.leave()
        sessions.trim(pressure = true)
        assertTrue(sessions.tabs.isEmpty())
        assertFalse(sessions.hasChildren(a))
        assertEquals(setOf(a, child), closed.toSet())
    }

    @Test fun parallelMonitorFramesRequireTheirOwnActiveTicket() {
        val owner = owner()
        val first = owner.watch(a) { a }!!
        val second = owner.watch(b) { b }!!
        assertTrue(owner.accepts(first) && owner.accepts(second))
        owner.unwatch(a)
        val next = owner.watch(a) { error("must reuse live tab") }!!
        assertFalse(owner.accepts(first))
        assertTrue(owner.accepts(second) && owner.accepts(next))
        assertNull(owner.show(a, true) { a })
        owner.unwatch(a)
        owner.unwatch(b)
        assertEquals(a, owner.show(a, true) { a })
        assertFalse(owner.accepts(next))
    }

    @Test fun monitorNeverOvercommitsOrEvictsPinnedAndVisiblePages() {
        val owner = owner(1)
        val ticket = owner.watch(a) { a }!!
        assertNull(owner.watch(b) { b })
        owner.unwatch(a)
        owner.pin(a, true)
        assertNull(owner.watch(b) { b })
        owner.pin(a, false)
        assertNotNull(owner.watch(b) { b })
        assertFalse(owner.accepts(ticket))
        assertEquals(listOf(a), closed)
    }

    @Test fun lockAndDeletionRejectOutstandingCaptures() {
        val owner = owner()
        val frame = FrameCache.Frame(owner.watch(a) { a }!!, "A", 1, 0, time)
        val cache = FrameCache<String>()
        owner.hide(a.profileId)
        assertFalse(cache.publish(frame, owner))
        val reopened = owner.watch(a) { a }!!
        owner.block(a.profileId)
        assertNull(owner.watch(a) { a })
        assertFalse(cache.publish(frame.copy(ticket = reopened), owner))
    }

    @Test fun pressureDropsLiveMonitorEvenBeforeTimeout() {
        val owner = owner()
        val ticket = owner.watch(a) { a }!!
        time = STANDBY_MS + 1
        owner.trim()
        assertTrue(owner.accepts(ticket))
        owner.trim(pressure = true)
        assertFalse(owner.accepts(ticket))
        assertTrue(owner.tabs.isEmpty())
    }

    @Test fun logoutDetectionOnlyInspectsPathSegments() {
        assertTrue(isLogoutNavigation("https://sekat.test/account/logout/"))
        assertTrue(isLogoutNavigation("https://sekat.test/Sign-Out?return=account"))
        assertFalse(isLogoutNavigation("https://sekat.test/account?q=logout"))
        assertFalse(isLogoutNavigation("https://sekat.test/logout-help"))
    }

    @Test fun batchNamesRespectGroupAndCapacity() {
        val batch = ProfileDraft(" Tim ", "glasses", "Kerja", count = 50)
        val all = batch.build(emptyList(), null)
        assertEquals("Tim 01", all.first().name)
        assertEquals("Tim 50", all.last().name)
        assertEquals(50, all.map { it.id }.distinct().size)
        assertNotNull(batch.copy(count = 1).error(all, null))
        val conflict = batch.copy(name = "tim 01", group = "kerja", count = 1)
        assertNotNull(conflict.error(all.take(1), null))
        assertNull(conflict.copy(group = "lain").error(all.take(1), null))
    }

    @Test fun batchErrorsIdentifyTheField() {
        assertEquals(5, defaultBatchSize(2))
        assertEquals(4, defaultBatchSize(46))
        assertEquals(2, defaultBatchSize(48))
        assertEquals(1, defaultBatchSize(49))
        assertEquals(0, defaultBatchSize(50))
        val draft = ProfileDraft("Tim", "chef", count = 2, first = 9998)
        assertNull(draft.error(emptyList(), null))
        assertNotNull(draft.copy(first = 9999).errors(emptyList(), null).first)
        assertNotNull(draft.copy(count = 0).errors(emptyList(), null).count)
        assertNotNull(draft.copy(count = Int.MAX_VALUE).errors(emptyList(), null).count)
        assertNotNull(draft.copy(name = "T".repeat(36)).errors(emptyList(), null).name)
        assertNull(draft.copy(name = "T".repeat(35)).error(emptyList(), null))
    }

    @Test fun rejectUnsafeHomepageAndInvalidRange() {
        val draft = ProfileDraft("A", "chef")
        for (url in listOf("javascript:alert(1)", "http://sekat.test", "https://user@sekat.test", "file:///")) {
            assertNotNull(draft.copy(home = url).error(emptyList(), null))
        }
        assertNotNull(draft.copy(first = 9999, count = 2).error(emptyList(), null))
        assertNotNull(draft.copy(count = 0).error(emptyList(), null))
    }

    @Test fun groupAvatarAndHomepageEditsKeepIdentity() {
        val old = Profile(a.profileId, 0, "A", "glasses")
        val next = ProfileDraft("B", "chef", "Kerja", "https://sekat.test/").build(listOf(old), old).single()
        assertEquals(old.id, next.id)
        assertEquals(old.slot, next.slot)
        assertEquals("chef", next.avatarKey)
        assertEquals("Kerja", next.groupName)
    }

    @Test fun profileOwnsContextAcrossTabsAndEdits() {
        val profile = Profile(a.profileId, 0, "A", "glasses")
        val edited = profile.copy(name = "B", avatarKey = "astronaut")
        assertEquals(a.contextId, Tab(edited.id, "popup").contextId)
        assertNotEquals(a.contextId, b.contextId)
        assertThrows(IllegalArgumentException::class.java) { Tab("default") }
        assertThrows(IllegalArgumentException::class.java) { Tab("") }
    }

    @Test fun webViewMigrationKeepsActiveIdentitiesAndNeverRevivesPendingOnes() {
        val previous = listOf(
            Profile(a.profileId, 0, "A", "wizard"),
            Profile(b.profileId, 1, "B", "chef", pending = true),
        )
        assertEquals(previous.first(), initialProfile(0, previous))
        val replacement = initialProfile(1, previous)
        assertFalse(replacement.pending)
        assertNotEquals(b.profileId, replacement.id)
        assertNotEquals(a.profileId, replacement.id)
    }

    @Test fun noProfileAccessWhenUnsupportedOrRequestedForChild() {
        val query: (String) -> Boolean = { error("store must not be used") }
        assertFalse(clearWebProfile(a, false, query, query))
        assertFalse(clearWebProfile(Tab(a.profileId, "popup"), true, query, query))
    }

    @Test fun deletionOnlyRemovesTargetAndRetryIsIdempotent() {
        val names = mutableSetOf(a.contextId, b.contextId, "Default")
        assertTrue(clearWebProfile(a, true, names::contains, names::remove))
        assertTrue(clearWebProfile(a, true, names::contains) { error("already deleted") })
        assertEquals(setOf(b.contextId, "Default"), names)
    }

    @Test fun deletionRequiresStoreToDropTheName() {
        assertFalse(clearWebProfile(a, true, { true }, { false }))
        assertFalse(clearWebProfile(a, true, { true }, { true }))
        assertThrows(IllegalStateException::class.java) {
            clearWebProfile(a, true, { true }, { error("live view") })
        }
    }

    @Test fun previewFullscreenAndBackReuseSameSessionButNotTickets() {
        val owner = owner()
        val first = owner.show(a, false) { a }
        val ticket = owner.current!!
        assertSame(first, owner.show(a, true) { error("recreated") })
        assertFalse(owner.accepts(ticket))
        assertSame(first, owner.show(a, false) { error("reloaded") })
        assertTrue(closed.isEmpty())
    }

    @Test fun capacityOneProtectsPinAndAllowsExplicitSwitchAfterUnpin() {
        val owner = owner(1)
        owner.show(a, true) { a }
        owner.pin(a, true)
        assertNull(owner.show(b, true) { error("ignored pin") })
        assertEquals(a, owner.current?.tab)
        owner.pin(a, false)
        assertEquals(b, owner.show(b, true) { b })
        assertEquals(listOf(a), closed)
    }

    @Test fun threeSlotsEvictLeastRecentlyUsedStandbyMain() {
        val owner = owner()
        val c = Tab(UUID(0, 3).toString())
        val d = Tab(UUID(0, 4).toString())
        owner.show(a, true) { a }
        time++
        owner.show(c, true) { c }
        time++
        owner.show(b, true) { b }
        time++
        owner.show(d, true) { d }
        assertEquals(listOf(a), closed)
        assertEquals(listOf(c, b, d), owner.tabs)
    }

    @Test fun popupProtectsOpenerUntilClosedAndNeverDisplacesAnotherTab() {
        val owner = owner()
        val popup = Tab(a.profileId, "popup")
        val nested = Tab(a.profileId, "nested")
        owner.show(b, true) { b }
        owner.show(a, true) { a }
        assertSame(popup, owner.show(popup, true, a) { popup })
        assertNull(owner.show(nested, true, popup) { error("full") })
        time += STANDBY_MS
        owner.trim()
        assertEquals(listOf(b), closed)
        owner.release(popup)
        owner.trim()
        assertSame(a, owner.show(a, true) { error("lost opener") })
    }

    @Test fun popupNeedsAnInteractiveOpenerOfTheSameProfile() {
        val owner = owner()
        val popup = Tab(a.profileId, "popup")
        owner.show(a, false) { a }
        assertNull(owner.show(popup, true, a) { error("preview") })
        owner.show(b, true) { b }
        assertNull(owner.show(popup, true, a) { error("background") })
        assertNull(owner.show(popup, true, b) { error("cross-profile") })
        assertNull(owner.show(popup, true) { error("missing opener") })
        assertEquals(b, owner.current?.tab)
    }

    @Test fun popupAuthorizationIsSingleUseAndBoundToOriginAndDestination() {
        val popup = PopupRequest()
        val source = "https://example.org"
        val target = "https://other.example.org/path"
        assertFalse(popup.allow(source, null, target, true))
        assertFalse(popup.allow(null, null, target, true))
        assertFalse(popup.allow(source, source, target, false))
        assertFalse(popup.allow(source, "$source:8443", target, true))
        assertFalse(popup.allow(source, source, "file:///tmp", true))
        assertTrue(popup.allow(source, "$source/page", target, true))
        assertFalse(popup.consume("$target/other"))
        assertFalse(popup.consume(target))
        assertTrue(popup.allow(source, source, target, true))
        popup.cancel()
        assertFalse(popup.consume(target))
        assertTrue(popup.allow(source, source, target, true))
        assertTrue(popup.consume(target))
        assertFalse(popup.consume(target))
    }

    @Test fun liveLabelExpiresByMonotonicAgeEvenAfterRecomposition() {
        val ticket = Ticket(a, 1)
        val frame = FrameCache.Frame(ticket, "A", 4, 999_999L, 100L)
        assertEquals(LIVE_MS, frame.liveFor(ticket, 100L))
        assertEquals(1L, frame.liveFor(ticket, 99L + LIVE_MS))
        assertEquals(0L, frame.liveFor(ticket, 100L + LIVE_MS))
        assertEquals(0L, frame.liveFor(ticket.copy(generation = 2), 101L))
        assertEquals(0L, frame.liveFor(null, 101L))
    }

    @Test fun timeoutStartsOnLeaveAndMemoryPressureCanDropPins() {
        val owner = owner()
        owner.show(a, true) { a }
        time = 900_000
        owner.trim()
        assertTrue(closed.isEmpty())
        owner.show(b, false) { b }
        time += STANDBY_MS - 1
        owner.trim()
        assertTrue(closed.isEmpty())
        time++
        owner.trim()
        assertEquals(listOf(a), closed)
        owner.pin(b, true)
        owner.leave()
        time += STANDBY_MS
        owner.trim()
        assertEquals(listOf(b), owner.tabs)
        owner.trim(pressure = true)
        assertTrue(owner.tabs.isEmpty())
    }

    @Test fun fiftyProfilesDoNotAllocateRenderersOnStartup() {
        val owner = owner()
        val tabs = (1L..50L).map { Tab(UUID(0, it).toString()) }
        assertTrue(owner.tabs.isEmpty())
        for (tab in tabs) {
            owner.show(tab, true) { tab }
            assertTrue(owner.tabs.size <= 3)
        }
        assertEquals(47, closed.size)
    }

    @Test fun callbackFromFirstVisitCannotPublishAfterABA() {
        val owner = owner()
        val cache = FrameCache<String>()
        owner.show(a, false) { a }
        val late = FrameCache.Frame(owner.current!!, "A", 4, 1, time)
        owner.show(b, false) { b }
        assertFalse(cache.publish(late, owner))
        owner.show(a, false) { a }
        assertFalse(cache.publish(late, owner))
        assertNull(cache[a])
        assertNull(cache[b])
        assertTrue(cache.publish(late.copy(ticket = owner.current!!), owner))
    }

    @Test fun blockDuringCaptureEvictsProfileOnlyAndDeniesReopening() {
        val owner = owner()
        val cache = FrameCache<String>()
        val popup = Tab(a.profileId, "popup")
        owner.show(b, false) { b }
        cache.publish(FrameCache.Frame(owner.current!!, "B", 8, 0, time), owner)
        owner.show(a, true) { a }
        owner.show(popup, true, a) { popup }
        owner.show(a, true) { a }
        val frame = FrameCache.Frame(owner.current!!, "A", 8, 1, time)
        cache.publish(frame, owner)
        owner.block(a.profileId)
        cache.forget(a.profileId)
        assertNull(cache[a])
        assertFalse(cache.publish(frame, owner))
        assertEquals("B", cache[b]?.pixels)
        assertEquals(listOf(b), owner.tabs)
        assertNull(owner.show(a, true) { error("blocked") })
        assertNull(owner.show(popup, false) { error("blocked") })
        assertEquals(setOf(a, popup), closed.toSet())
    }

    @Test fun lockAndReleaseInvalidateTickets() {
        val owner = owner()
        owner.show(a, false) { a }
        val beforeRelease = owner.current!!
        owner.release(a)
        owner.show(a, false) { a }
        assertFalse(owner.accepts(beforeRelease))
        val beforeLock = owner.current!!
        owner.block(a.profileId)
        assertFalse(owner.accepts(beforeLock))
    }

    @Test fun replacementCannotReuseDeletedContext() {
        val profile = Profile(a.profileId, 0, "A", "glasses")
        assertThrows(IllegalStateException::class.java) { profile.replacement() }
        val pending = profile.markPending()
        val fresh = pending.replacement()
        assertTrue(pending.pending)
        assertFalse(fresh.pending)
        assertEquals(profile.name, fresh.name)
        assertNotEquals(a.contextId, Tab(fresh.id).contextId)
        assertThrows(IllegalStateException::class.java) { pending.copy(slot = null).replacement() }
    }

    @Test fun byteLimitCountsReplacementsAndRejectsOversizeFrames() {
        val cache = FrameCache<String>(12)
        val owner = owner()
        owner.show(a, true) { a }
        val frame = FrameCache.Frame(owner.current!!, "A", 5, 0, time)
        assertTrue(cache.publish(frame, owner))
        assertTrue(cache.publish(frame.copy(bytes = 8), owner))
        owner.show(b, true) { b }
        assertFalse(cache.publish(FrameCache.Frame(owner.current!!, "B", 13, 1, time), owner))
        assertNotNull(cache[a])
        assertTrue(cache.publish(FrameCache.Frame(owner.current!!, "B", 5, 2, time), owner))
        assertNull(cache[a])
    }

    @Test fun onlyHttpsOriginsWithNoCredentialsCanBeDisplayed() {
        assertEquals("https://muse.ai", origin("https://Muse.AI:443/path?x=1#hash"))
        assertEquals("https://example.org:8443", origin("https://example.org:8443/"))
        listOf("http://muse.ai", "file:///tmp", "javascript:alert(1)", "intent://example",
            "https://muse.ai@example.org", "https://example.org:99999", "data:,test",
            "https:///example.org", "https://bad host", null).forEach { assertNull(origin(it)) }
    }
}
