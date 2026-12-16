package com.gidelim.app

import com.gidelim.app.data.FakeFriendApi
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.FriendStatus
import com.gidelim.app.data.ServerErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Arkadaşlıktan çıkarma ve engelleme; Ayarlar > Engellenen kullanıcılar listesi.
class FriendBlockTest {

    private lateinit var server: FakeFriendApi

    @Before
    fun setUp() {
        server = FakeFriendApi()
        FriendRepository.api = server
        FriendRepository.clear()
        runSync { FriendRepository.sendRequest("u1") }
        server.requestFrom("u2")
        runSync { FriendRepository.refresh() }
        runSync { FriendRepository.accept("u2") } // u2 arkadaşım, u1'e istek gönderdim
    }

    @Test
    fun arkadasliktanCikar_listedenGider() {
        runSync { FriendRepository.removeFriend("u2") }
        assertEquals(FriendStatus.NONE, FriendRepository.status("u2"))
    }

    @Test
    fun engelle_arkadaslikVeIstekSilinir_listeyeEklenir() {
        runSync { FriendRepository.block("u2") }            // arkadaşı engelle
        runSync { FriendRepository.block("u1") }            // istek gönderdiğim kişiyi engelle
        assertEquals(FriendStatus.NONE, FriendRepository.status("u2"))
        assertEquals(FriendStatus.NONE, FriendRepository.status("u1"))
        assertEquals(setOf("u1", "u2"), FriendRepository.blockedUsers().map { it.id }.toSet())
    }

    @Test
    fun engellenenKisi_aramadaCikmaz_istekGonderilemez() {
        runSync { FriendRepository.block("u3") }
        assertFalse(runSync { FriendRepository.search("zeynep") }.any { it.id == "u3" })
        val error = runCatching { runSync { server.sendRequest("u3") } }.exceptionOrNull()
        assertEquals(ServerErrors.BLOCKED, error?.let { ServerErrors.codeOf(it) })
    }

    @Test
    fun beniEngelleyene_istekGonderilemez_ayniGenelHata() {
        server.blockedMe.add("u4") // u4 beni engellemiş: hata aynı, kimin engellediği belli değil
        val error = runCatching { runSync { FriendRepository.sendRequest("u4") } }.exceptionOrNull()
        assertEquals(ServerErrors.BLOCKED, error?.let { ServerErrors.codeOf(it) })
        assertTrue(FriendRepository.blockedUsers().none { it.id == "u4" }) // benim listemde görünmez
    }

    @Test
    fun engeliKaldir_listedenCikar_arkadaslikGeriGelmez() {
        runSync { FriendRepository.block("u2") }
        runSync { FriendRepository.unblock("u2") }
        assertTrue(FriendRepository.blockedUsers().isEmpty())
        assertEquals(FriendStatus.NONE, FriendRepository.status("u2"))
        runSync { FriendRepository.sendRequest("u2") } // artık istek gönderilebilir
        assertEquals(FriendStatus.REQUEST_SENT, FriendRepository.status("u2"))
    }

    @Test
    fun engellenenlerListesi_sunucudanYenilenir() {
        runSync { FriendRepository.block("u5") }
        FriendRepository.clear()
        assertTrue(FriendRepository.blockedUsers().isEmpty())
        runSync { FriendRepository.refreshBlocked() }
        assertEquals(listOf("u5"), FriendRepository.blockedUsers().map { it.id })
    }
}
