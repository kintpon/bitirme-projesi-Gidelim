package com.gidelim.app

import com.gidelim.app.data.FakeGroupApi
import com.gidelim.app.data.GroupApi
import com.gidelim.app.data.GroupData
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.ME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

// Grup detayı: öneri, oy ve silme sonrası liste hemen güncel olmalı.
// Sorun: ekran açılınca başlayan yükleme yavaş biterse, araya giren öneriden SONRA eski veriyi yazıyordu.
class GroupRefreshTest {

    // Sahte sunucu; "slow" açıkken load() o anki (eski) veriyi okur ama cevabı release() deyince verir.
    private class SlowServer(val inner: FakeGroupApi) : GroupApi by inner {
        var slow = false
        private var pending: Pair<GroupData, Continuation<GroupData>>? = null
        override suspend fun load(): GroupData {
            val snapshot = inner.load()
            if (!slow) return snapshot
            slow = false
            return suspendCoroutine { pending = snapshot to it }
        }
        fun release() { pending?.let { (data, cont) -> pending = null; cont.resume(data) } }
    }

    private lateinit var fake: FakeGroupApi
    private lateinit var server: SlowServer
    private var groupId = 0

    @Before
    fun setUp() {
        fake = FakeGroupApi()
        server = SlowServer(fake)
        GroupRepository.api = server
        GroupRepository.clear()
        runSync { GroupRepository.refresh() }
        groupId = runSync { GroupRepository.createGroup("Kampüs", listOf("u1", "u2")) }
        fake.acceptInviteAs("u1", groupId); fake.acceptInviteAs("u2", groupId)
        runSync { GroupRepository.refresh() }
    }

    // Ekran açılınca başlayan yenileme (bitmeden bekliyor)
    private fun startSlowRefresh() {
        server.slow = true
        val r: suspend () -> Unit = { GroupRepository.refreshQuietly() }
        r.startCoroutine(Continuation(EmptyCoroutineContext) {})
    }

    @Test
    fun oneriEklenince_listeHemenGuncel() {
        runSync { GroupRepository.proposeEvent(groupId, 1) }
        val plan = GroupRepository.plansFor(groupId).single()
        assertEquals(1, plan.eventId)
        assertTrue(ME in plan.going) // öneren otomatik "varım"
    }

    @Test
    fun yavasYenilemeSurerkenOneri_eskiVeriYeniOneriyiSilmez() {
        startSlowRefresh()                                  // açılış yenilemesi: öneriden önceki veriyi okudu
        runSync { GroupRepository.proposeEvent(groupId, 1) } // kullanıcı öneriyi yaptı, liste yenilendi
        server.release()                                    // eski yenileme şimdi bitti
        assertEquals(listOf(1), GroupRepository.plansFor(groupId).map { it.eventId })
    }

    @Test
    fun yavasYenilemeSurerkenOy_eskiVeriOyuGeriAlmaz() {
        runSync { GroupRepository.proposeEvent(groupId, 1) }
        val planId = GroupRepository.plansFor(groupId).single().id
        startSlowRefresh()
        runSync { GroupRepository.setMyVote(planId, going = false) }
        server.release()
        val plan = GroupRepository.plansFor(groupId).single()
        assertTrue(ME in plan.notGoing)
        assertTrue(ME !in plan.going)
    }

    @Test
    fun yavasYenilemeSurerkenSilme_silinenOneriGeriGelmez() {
        runSync { GroupRepository.proposeEvent(groupId, 1) }
        val planId = GroupRepository.plansFor(groupId).single().id
        startSlowRefresh()
        runSync { GroupRepository.deletePlan(planId) }
        server.release()
        assertTrue(GroupRepository.plansFor(groupId).isEmpty())
    }

    @Test
    fun cikistanSonraBitenYenileme_eskiKullanicininGruplariniYazmaz() {
        startSlowRefresh()
        GroupRepository.clear()
        server.release()
        assertTrue(GroupRepository.myGroups().isEmpty())
    }
}
