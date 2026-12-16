package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.FakeAuthApi
import com.gidelim.app.data.FakeNotificationApi
import com.gidelim.app.data.NotificationRepository
import com.gidelim.app.data.NotificationTarget
import com.gidelim.app.ui.screens.relativeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

// Bildirimler sekmesi: liste, okunmamış sayısı, okundu işaretleme, türüne göre açılacak ekran,
// push token'ının girişte kaydedilip çıkışta silinmesi.
class NotificationTest {

    private lateinit var server: FakeNotificationApi

    @Before
    fun setUp() {
        server = FakeNotificationApi()
        NotificationRepository.api = server
        NotificationRepository.clear()
    }

    @Test
    fun turuneGore_dogruEkranSecilir() {
        val r = NotificationRepository
        assertEquals(NotificationTarget.Event(7), r.targetOf("ATTENDANCE_CHECK", mapOf("event_id" to "7")))
        assertEquals(NotificationTarget.FriendRequests, r.targetOf("FRIEND_REQUEST", mapOf("request_id" to "3", "user_id" to "u1")))
        assertEquals(NotificationTarget.Friends, r.targetOf("FRIEND_ACCEPTED", mapOf("user_id" to "u1")))
        assertEquals(NotificationTarget.Group(4), r.targetOf("GROUP_SUGGESTION", mapOf("group_id" to "4", "event_id" to "9")))
        assertEquals(NotificationTarget.GroupInvite(12, 4), r.targetOf("GROUP_INVITE", mapOf("group_id" to "4", "invite_id" to "12")))
        // Eksik id ya da bilinmeyen tür: hiçbir şey açılmaz
        assertNull(r.targetOf("ATTENDANCE_CHECK", emptyMap()))
        assertNull(r.targetOf("GROUP_INVITE", mapOf("group_id" to "4")))
        assertNull(r.targetOf("BILINMEYEN", emptyMap()))
    }

    @Test
    fun liste_enYeniUstte_okunmamisSayisi() {
        val now = Instant.now()
        server.add("FRIEND_REQUEST", createdAt = now.minusSeconds(3600))
        server.add("FRIEND_ACCEPTED", createdAt = now)
        server.add("GROUP_SUGGESTION", mapOf("group_id" to "1"), createdAt = now.minusSeconds(60))
        runSync { NotificationRepository.refresh() }
        assertEquals(listOf("FRIEND_ACCEPTED", "GROUP_SUGGESTION", "FRIEND_REQUEST"), NotificationRepository.items().map { it.type })
        assertEquals(3, NotificationRepository.unreadCount)
    }

    @Test
    fun gorunenler_okunduIsaretlenir_tumuOkundu() {
        val a = server.add("FRIEND_REQUEST")
        server.add("FRIEND_ACCEPTED")
        server.add("FRIEND_ACCEPTED")
        runSync { NotificationRepository.refresh() }
        runSync { NotificationRepository.markRead(listOf(a)) }
        assertEquals(2, NotificationRepository.unreadCount)
        assertTrue(NotificationRepository.items().first { it.id == a }.read)
        runSync { NotificationRepository.markRead(null) }
        assertEquals(0, NotificationRepository.unreadCount)
        assertTrue(NotificationRepository.items().all { it.read })
    }

    @Test
    fun pushGelince_rozetArtar() {
        server.add("FRIEND_REQUEST")
        runSync { NotificationRepository.refresh() }
        val before = NotificationRepository.pushCount
        NotificationRepository.onPushReceived()
        assertEquals(2, NotificationRepository.unreadCount)
        assertEquals(before + 1, NotificationRepository.pushCount) // açık sekme bunu görünce listeyi yeniler
    }

    @Test
    fun pushaDokununca_hedefAyarlanir_bildirimOkunduOlur() {
        val id = server.add("ATTENDANCE_CHECK", mapOf("event_id" to "5"))
        runSync { NotificationRepository.openFromPush("ATTENDANCE_CHECK", mapOf("event_id" to "5", "notification_id" to id.toString())) }
        assertEquals(NotificationTarget.Event(5), NotificationRepository.pendingTarget)
        assertTrue(server.items.single().read)
        assertEquals(0, NotificationRepository.unreadCount)
    }

    @Test
    fun token_giristeKaydedilir_cikistaSilinir() {
        AuthRepository.api = FakeAuthApi()
        runSync { AuthRepository.logout() }
        runSync { NotificationRepository.onToken("tok-1") }   // giriş yokken: kaydedilmez
        assertTrue(server.tokens.isEmpty())
        assertTrue(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, java.time.LocalDate.of(2000, 1, 1)) } == null)
        runSync { NotificationRepository.registerDevice() }  // girişten sonra (MainActivity yapar)
        assertEquals(setOf("tok-1"), server.tokens)
        runSync { NotificationRepository.onToken("tok-2") }   // token yenilendi: yenisi de kaydedilir
        assertTrue("tok-2" in server.tokens)
        runSync { AuthRepository.logout() }                    // çıkışta bu telefonun token'ı silinir
        assertFalse("tok-2" in server.tokens)
        assertEquals(0, NotificationRepository.unreadCount)
    }

    @Test
    fun goreliZaman() {
        val now = Instant.parse("2026-12-16T12:00:00Z")
        val tr = setOf("Az önce", "Just now")
        assertTrue(relativeTime(now.minusSeconds(20), now) in tr)
        assertTrue(relativeTime(now.minusSeconds(5 * 60), now).startsWith("5 "))
        assertTrue(relativeTime(now.minusSeconds(2 * 3600), now).startsWith("2 "))
        assertTrue(relativeTime(now.minusSeconds(3 * 86400), now).startsWith("3 "))
        assertFalse(relativeTime(now.minusSeconds(10 * 86400), now).contains("önce"))
    }
}
