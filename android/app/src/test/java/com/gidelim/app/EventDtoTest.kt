package com.gidelim.app

import com.gidelim.app.data.remote.EventDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Sunucudan gelen etkinliğin (EventDto) uygulamadaki Event'e dönüşmesi.
class EventDtoTest {

    private fun dto(ageLimit: Int?) = EventDto(id = 42, name = "Gece Stand-up", category = "STANDUP", date = "2026-12-20", ageLimit = ageLimit)

    @Test
    fun yasSiniri_modeleTasinir() {
        assertEquals(18, dto(18).toEvent()?.ageLimit)
        assertEquals(16, dto(16).toEvent()?.ageLimit)
    }

    @Test
    fun yasSiniriYoksaVeyaSifirsa_null() {
        assertNull(dto(null).toEvent()?.ageLimit)
        assertNull(dto(0).toEvent()?.ageLimit)
    }

    @Test
    fun bilinmeyenKategori_atlanir() {
        assertNull(EventDto(id = 1, name = "x", category = "YOK", date = "2026-12-20").toEvent())
    }
}
