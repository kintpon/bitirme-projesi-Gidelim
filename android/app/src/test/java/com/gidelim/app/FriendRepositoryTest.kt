package com.gidelim.app

import com.gidelim.app.data.FakeFriendApi
import com.gidelim.app.data.FakeUsers
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.FriendStatus
import com.gidelim.app.data.GroupRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Arkadaşlık istekleri ve davet bağlantısı (sahte sunucuyla). Her test boş bir sunucuyla başlar.
class FriendRepositoryTest {

    private lateinit var server: FakeFriendApi

    @Before
    fun setUp() {
        server = FakeFriendApi()
        FriendRepository.api = server
        FriendRepository.clear()
        runSync { FriendRepository.refresh() }
    }

    @Test
    fun yeniKullanici_arkadasiYok() {
        assertTrue(FriendRepository.loaded)
        assertTrue(FriendRepository.friends().isEmpty())
        assertTrue(FriendRepository.incomingRequests().isEmpty())
    }

    @Test
    fun arama_kullaniciAdiVeAdla() {
        assertEquals(listOf("u8"), runSync { FriendRepository.search("@ece") }.map { it.id })
        assertEquals(listOf("u9"), runSync { FriendRepository.search("ALİ") }.map { it.id }) // Türkçe büyük İ
        assertTrue(runSync { FriendRepository.search("   ") }.isEmpty())
        assertTrue(runSync { FriendRepository.search("@") }.isEmpty())
    }

    @Test
    fun arama_turkceHarfFarkiOnemsiz() {
        assertEquals(listOf("u6"), runSync { FriendRepository.search("burak o") }.map { it.id }) // "Burak Ö."
    }

    @Test
    fun istekGonder_veIptal() {
        assertEquals(FriendStatus.NONE, FriendRepository.status("u9"))
        runSync { FriendRepository.sendRequest("u9") }
        assertEquals(FriendStatus.REQUEST_SENT, FriendRepository.status("u9"))
        runSync { FriendRepository.sendRequest("u9") } // iki kez gönderilmez
        assertEquals(1, FriendRepository.outgoingRequests().count { it.id == "u9" })
        runSync { FriendRepository.cancelRequest("u9") }
        assertEquals(FriendStatus.NONE, FriendRepository.status("u9"))
    }

    @Test
    fun gelenIstek_kabulEdilinceArkadasVeGrubaEklenebilir() {
        server.requestFrom("u7")
        runSync { FriendRepository.refresh() }
        assertEquals(FriendStatus.REQUEST_RECEIVED, FriendRepository.status("u7"))
        runSync { FriendRepository.accept("u7") }
        assertEquals(FriendStatus.FRIEND, FriendRepository.status("u7"))
        assertTrue(GroupRepository.friends.any { it.id == "u7" })
        assertFalse(FriendRepository.incomingRequests().any { it.id == "u7" })
    }

    @Test
    fun gelenIstek_reddedilince_kaybolur() {
        server.requestFrom("u3")
        runSync { FriendRepository.refresh() }
        runSync { FriendRepository.decline("u3") }
        assertEquals(FriendStatus.NONE, FriendRepository.status("u3"))
    }

    @Test
    fun karsiTarafIstemisse_istekGondermekArkadasYapar() {
        server.requestFrom("u2")
        runSync { FriendRepository.refresh() }
        runSync { FriendRepository.sendRequest("u2") }
        assertEquals(FriendStatus.FRIEND, FriendRepository.status("u2"))
    }

    @Test
    fun arkadasliktanCikar_grupAdayiOlmaz() {
        runSync { FriendRepository.acceptInvite(FakeUsers.inviteCode(FakeUsers.all.last())) } // Nil B. (u10)
        assertEquals(FriendStatus.FRIEND, FriendRepository.status("u10"))
        runSync { FriendRepository.removeFriend("u10") }
        assertEquals(FriendStatus.NONE, FriendRepository.status("u10"))
        assertFalse(GroupRepository.friends.any { it.id == "u10" })
    }

    @Test
    fun davetBaglantisi_kodTasir() {
        assertEquals("https://kintpon.github.io/bitirme-projesi-Gidelim/davet/?kod=ab12cd34ef", FriendRepository.inviteLink("ab12cd34ef"))
        assertEquals("ab12cd34ef", FriendRepository.parseInvite("gidelim://davet/ab12cd34ef"))
        assertEquals("ab12cd34ef", FriendRepository.parseInvite("gidelim://davet/ab12cd34ef/"))
        assertEquals("ab12cd34ef", FriendRepository.parseInvite(FriendRepository.inviteLink("ab12cd34ef")))
        assertNull(FriendRepository.parseInvite("https://baska.site/davet/?kod=ab12cd34ef"))
        assertNull(FriendRepository.parseInvite("gidelim://davet/kötü kod"))
        assertNull(FriendRepository.parseInvite("gidelim://davet/"))
    }

    @Test
    fun davetKabul_dogrudanArkadas() {
        val ece = FakeUsers.all.first { it.username == "ece.s" }
        val code = FakeUsers.inviteCode(ece)
        assertEquals("Ece S.", runSync { FriendRepository.inviter(code) }?.name)
        runSync { FriendRepository.acceptInvite(code) }
        assertEquals(FriendStatus.FRIEND, FriendRepository.status(ece.id))
        assertNull(runSync { FriendRepository.inviter("olmayankod") })
    }

    @Test
    fun cikista_listelerTemizlenir_davetKalir() {
        runSync { FriendRepository.sendRequest("u1") }
        FriendRepository.pendingInvite = "ab12cd34ef"
        FriendRepository.clear()
        assertFalse(FriendRepository.loaded)
        assertTrue(FriendRepository.outgoingRequests().isEmpty())
        assertEquals("ab12cd34ef", FriendRepository.pendingInvite) // girişten sonra sorulacak
        FriendRepository.pendingInvite = null
    }
}
