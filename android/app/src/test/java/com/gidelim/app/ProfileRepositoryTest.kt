package com.gidelim.app

import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Profil bilgileri: kullanıcı adı ve ad kuralları, kaydetme.
class ProfileRepositoryTest {

    @Test
    fun kullaniciAdi_kurallar() {
        assertNull(ProfileRepository.validateUsername("kubra.alkan_26"))
        assertNotNull(ProfileRepository.validateUsername("kb"))                  // çok kısa
        assertNotNull(ProfileRepository.validateUsername("a".repeat(21)))        // çok uzun
        assertNotNull(ProfileRepository.validateUsername("kübra"))               // Türkçe harf
        assertNotNull(ProfileRepository.validateUsername("Kubra"))               // büyük harf
        assertNotNull(ProfileRepository.validateUsername("kubra alkan"))         // boşluk
    }

    @Test
    fun ad_kurallar() {
        assertNull(ProfileRepository.validateName("Kübra Alkan"))
        assertNotNull(ProfileRepository.validateName("   "))
        assertNotNull(ProfileRepository.validateName("a".repeat(41)))
    }

    @Test
    fun gecersizBilgi_kaydedilmez() {
        val before = ProfileRepository.username
        assertFalse(ProfileRepository.save("Ad", "x", ""))
        assertEquals(before, ProfileRepository.username)
        assertFalse(ProfileRepository.save("Ad", "gecerli", "a".repeat(151)))
    }

    @Test
    fun gecerliBilgi_kaydedilir_veYorumlardaAdKullanilir() {
        assertTrue(ProfileRepository.save("  Deneme Kişi ", "deneme", "  Merhaba  "))
        assertEquals("Deneme Kişi", ProfileRepository.name)
        assertEquals("deneme", ProfileRepository.username)
        assertEquals("Merhaba", ProfileRepository.bio)
        assertEquals("Deneme Kişi", EventRepository.getCurrentUser().name)
    }

    @Test
    fun fotograf_degisinceSurumArtar() {
        val v = ProfileRepository.photoVersion
        ProfileRepository.setPhoto("/tmp/profile.jpg")
        assertEquals("/tmp/profile.jpg", ProfileRepository.photoPath)
        ProfileRepository.setPhoto(null)
        assertNull(ProfileRepository.photoPath)
        assertEquals(v + 2, ProfileRepository.photoVersion)
    }
}
