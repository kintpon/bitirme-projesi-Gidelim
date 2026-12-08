package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Hesabı sil: kullanıcıya ait her şey silinir ve çıkış yapılır.
class DeleteAccountTest {

    @Test
    fun hesapSilinince_herSeyTemizlenir() {
        runSync { AuthRepository.login("kubra@ornek.com", "gidelim26") }
        ProfileRepository.save("Kübra A.", "kubra", "Merhaba")
        ProfileRepository.setPhoto("/tmp/profile.jpg")
        EventRepository.setInterests(setOf(Category.KONSER))
        EventRepository.setGoing(1, true)
        EventRepository.answerAttendance(14, true)
        EventRepository.addReview(14, 4, "güzeldi")

        runSync { AuthRepository.deleteAccount() }

        assertFalse(AuthRepository.isLoggedIn)
        assertEquals("", AuthRepository.email)
        assertEquals("ornekkullanici", ProfileRepository.username)
        assertEquals("", ProfileRepository.bio)
        assertNull(ProfileRepository.photoPath)
        assertFalse(EventRepository.hasInterests())
        assertTrue(EventRepository.getGoingEvents().isEmpty())
        assertTrue(EventRepository.getAttendedEvents().isEmpty())
        assertTrue(EventRepository.getMyReviews().isEmpty())
        assertTrue(EventRepository.pendingAttendance().isEmpty())
    }
}
