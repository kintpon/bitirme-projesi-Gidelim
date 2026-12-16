package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.SubInterest
import com.gidelim.app.data.FakeAuthApi
import com.gidelim.app.data.FakeFriendApi
import com.gidelim.app.data.FakeGroupApi
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Profil düzenleme ve fotoğraf sunucuya gidiyor; başka hesapla girişte öncekinin bilgileri siliniyor.
class ProfileServerTest {

    private fun freshLogin(): FakeAuthApi {
        val api = FakeAuthApi()
        AuthRepository.api = api
        runSync { AuthRepository.logout() }
        assertNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, java.time.LocalDate.of(2000, 1, 1)) })
        return api
    }

    @Test
    fun profilDuzenle_sunucuyaVeTelefonaKaydedilir() {
        val api = freshLogin()
        assertNull(runSync { ProfileRepository.update("  Kübra Alkan ", "kubra.a", "  Merhaba ") })
        assertEquals("Kübra Alkan", ProfileRepository.name)
        assertEquals("kubra.a", ProfileRepository.username)
        val remote = runSync { api.loadProfile() }!!
        assertEquals("Kübra Alkan", remote.name)
        assertEquals("kubra.a", remote.username)
        assertEquals("Merhaba", remote.bio)
    }

    @Test
    fun profilDuzenle_alinmisKullaniciAdi_hataVerirDegismez() {
        freshLogin()
        val before = ProfileRepository.username
        assertNotNull(runSync { ProfileRepository.update("Kübra", "alinmis", "") })
        assertEquals(before, ProfileRepository.username)
        assertNotNull(runSync { ProfileRepository.update("Kübra", "x", "") }) // geçersiz, sunucuya gitmez
    }

    @Test
    fun fotograf_yuklenir_veKaldirilir() {
        val api = freshLogin()
        assertNull(ProfileRepository.photoUrl)
        assertNull(runSync { ProfileRepository.uploadPhoto(ByteArray(10)) })
        val url = ProfileRepository.photoUrl
        assertNotNull(url)
        assertEquals(url, runSync { api.loadProfile() }!!.avatarUrl)
        assertNull(runSync { ProfileRepository.removePhoto() })
        assertNull(ProfileRepository.photoUrl)
        assertNull(ProfileRepository.photoPath)
        assertNull(runSync { api.loadProfile() }!!.avatarUrl)
    }

    @Test
    fun girisSonrasi_sunucudakiFotografVeDavetKoduGelir() {
        ProfileRepository.setPhoto("/tmp/eski-kullanici.jpg")
        ProfileRepository.applyRemote("Ad", "ad", "", "https://ornek/yeni.jpg", "abc123")
        assertEquals("https://ornek/yeni.jpg", ProfileRepository.photoUrl)
        assertNull(ProfileRepository.photoPath) // eski fotoğraf dosyası kullanılmaz
        assertEquals("abc123", ProfileRepository.inviteCode)
    }

    @Test
    fun baskaHesaplaGiris_oncekininFotografiVeArkadaslariSilinir() {
        freshLogin()
        ProfileRepository.setPhoto("/tmp/onceki.jpg")
        FriendRepository.api = FakeFriendApi()
        GroupRepository.api = FakeGroupApi()
        runSync { FriendRepository.sendRequest("u1") }
        runSync { GroupRepository.createGroup("Eski", emptyList()) }
        assertTrue(FriendRepository.outgoingRequests().isNotEmpty())

        // Çıkış yapmadan (ör. eski sürümden kalan veriyle) başka hesapla giriş
        assertNull(runSync { AuthRepository.login("baska@ornek.com", "gidelim26") })
        assertNull(ProfileRepository.photoPath)
        assertNull(ProfileRepository.photoUrl)
        assertTrue(FriendRepository.outgoingRequests().isEmpty())
        assertFalse(FriendRepository.loaded)
        assertTrue(GroupRepository.myGroups().isEmpty())
    }

    @Test
    fun altTurler_sunucuyaGiderVeGiristeGeriGelir() {
        val api = freshLogin()
        runSync { AuthRepository.saveInterests(setOf(Category.SPOR, Category.KONSER), listOf(SubInterest.BASKETBOL, SubInterest.CAZ)) }
        val remote = runSync { api.loadProfile() }!!
        assertEquals(listOf("KONSER", "SPOR"), remote.interests)
        assertEquals(listOf("caz", "basketbol"), remote.interestTags)

        // Telefondaki silinse de girişte sunucudan geri gelir
        EventRepository.setSubInterests(emptyList())
        runSync { AuthRepository.syncProfile() }
        assertEquals(listOf(SubInterest.CAZ, SubInterest.BASKETBOL), EventRepository.getSubInterests())
        EventRepository.setSubInterests(emptyList())
    }

    @Test
    fun etiketlerden_turler_kategoriyeGore() {
        assertEquals(listOf(SubInterest.BASKETBOL), SubInterest.fromTags(listOf("#Basketbol", "caz"), listOf(Category.SPOR)))
        assertEquals(listOf(SubInterest.TURK), SubInterest.fromTags(listOf("türkmüziği"), listOf(Category.KONSER)))
        assertTrue(SubInterest.fromTags(listOf("bilinmeyen"), Category.entries).isEmpty())
    }

    @Test
    fun benimKimligim_oturumdan() {
        AuthRepository.api = FakeAuthApi()
        assertEquals(FakeAuthApi.FAKE_USER_ID, AuthRepository.userId)
        assertEquals(FakeAuthApi.FAKE_USER_ID, com.gidelim.app.data.ME)
    }
}
