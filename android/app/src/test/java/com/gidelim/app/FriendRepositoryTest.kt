package com.gidelim.app

import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.FriendStatus
import com.gidelim.app.data.GroupRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Arkadaşlık istekleri ve davet bağlantısı. Her test farklı kişiyle çalışır, birbirini etkilemez.
class FriendRepositoryTest {

    @Test
    fun arama_kullaniciAdiVeAdla() {
        assertEquals(listOf(8), FriendRepository.search("@ece").map { it.id })
        assertEquals(listOf(9), FriendRepository.search("ALİ").map { it.id }) // Türkçe büyük İ
        assertTrue(FriendRepository.search("   ").isEmpty())
    }

    @Test
    fun istekGonder_veIptal() {
        assertEquals(FriendStatus.NONE, FriendRepository.status(9))
        FriendRepository.sendRequest(9)
        assertEquals(FriendStatus.REQUEST_SENT, FriendRepository.status(9))
        FriendRepository.sendRequest(9) // iki kez gönderilmez
        assertEquals(1, FriendRepository.outgoingRequests().count { it.id == 9 })
        FriendRepository.cancelRequest(9)
        assertEquals(FriendStatus.NONE, FriendRepository.status(9))
    }

    @Test
    fun gelenIstek_kabulEdilinceArkadasVeGrubaEklenebilir() {
        // Deniz A. (7) örnek veride istek göndermiş
        if (FriendRepository.status(7) == FriendStatus.REQUEST_RECEIVED) {
            FriendRepository.accept(7)
        }
        assertEquals(FriendStatus.FRIEND, FriendRepository.status(7))
        assertTrue(GroupRepository.friends.any { it.id == 7 })
        assertFalse(FriendRepository.incomingRequests().any { it.id == 7 })
    }

    @Test
    fun arkadasliktanCikar_grupAdayiOlmaz_amaAdiGorunur() {
        FriendRepository.acceptInvite("nil.b") // 10 arkadaş olsun
        FriendRepository.removeFriend(10)
        assertEquals(FriendStatus.NONE, FriendRepository.status(10))
        assertFalse(GroupRepository.friends.any { it.id == 10 })
        assertEquals("Nil B.", GroupRepository.nameOf(10))
    }

    @Test
    fun davetBaglantisi() {
        assertEquals("gidelim://davet/kubra", FriendRepository.inviteLink("kubra"))
        assertEquals("kubra", FriendRepository.parseInvite("gidelim://davet/kubra"))
        assertEquals("kubra", FriendRepository.parseInvite("gidelim://davet/kubra/"))
        assertNull(FriendRepository.parseInvite("https://baska.site/davet/kubra"))
        assertNull(FriendRepository.parseInvite("gidelim://davet/Kötü Ad"))
    }

    @Test
    fun davetKabul_dogrudanArkadas() {
        val f = FriendRepository.acceptInvite("ece.s")
        assertEquals(8, f?.id)
        assertEquals(FriendStatus.FRIEND, FriendRepository.status(8))
        assertNull(FriendRepository.acceptInvite("olmayan.kisi"))
    }

    @Test
    fun arama_turkceHarfFarkiOnemsiz() {
        assertEquals(listOf(6), FriendRepository.search("burak o").map { it.id }) // "Burak Ö."
        assertEquals(listOf(9), FriendRepository.search("ali").map { it.id })
    }
}
