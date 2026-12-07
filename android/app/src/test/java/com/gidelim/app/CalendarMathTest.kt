package com.gidelim.app

import com.gidelim.app.ui.screens.CalendarMath
import com.gidelim.app.ui.screens.DatePickMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

// Kendi takvimimizin hesapları: ay ızgarası ve tek gün / aralık seçimi.
class CalendarMathTest {

    private fun d(day: Int) = LocalDate.of(2026, 12, day)

    @Test
    fun izgara_pazartesidenBaslarVeTamHaftalardanOlusur() {
        val grid = CalendarMath.monthGrid(YearMonth.of(2026, 12)) // 1 Aralık 2026 salı
        assertEquals(0, grid.size % 7)
        assertNull(grid[0])                          // pazartesi boş
        assertEquals(d(1), grid[1])
        assertEquals(31, grid.count { it != null })
        assertEquals(DayOfWeek.MONDAY, grid.filterNotNull().first { it.dayOfMonth == 7 }.dayOfWeek)
        assertEquals(1, grid.indexOf(d(1)) % 7 + 0)
    }

    @Test
    fun tekGun_baslangicVeBitisAyniGun() {
        assertEquals(d(5) to d(5), CalendarMath.select(DatePickMode.SINGLE, d(1), d(3), d(5)))
    }

    @Test
    fun aralik_ilkDokunusBaslangic_ikinciBitis() {
        val first = CalendarMath.select(DatePickMode.RANGE, null, null, d(4))
        assertEquals(d(4) to null, first)
        val second = CalendarMath.select(DatePickMode.RANGE, first.first, first.second, d(9))
        assertEquals(d(4) to d(9), second)
    }

    @Test
    fun aralik_geriyeDokununcaYeniBaslangicOlur() {
        assertEquals(d(2) to null, CalendarMath.select(DatePickMode.RANGE, d(8), null, d(2)))
    }

    @Test
    fun aralik_tamamlandiktanSonraDokununcaBastanBaslar() {
        assertEquals(d(20) to null, CalendarMath.select(DatePickMode.RANGE, d(4), d(9), d(20)))
    }

    @Test
    fun aralik_ayniGuneIkiKezDokununcaTekGunlukAralik() {
        assertEquals(d(6) to d(6), CalendarMath.select(DatePickMode.RANGE, d(6), null, d(6)))
    }

    @Test
    fun inRange_uclarDahil() {
        assertTrue(CalendarMath.inRange(d(4), d(4), d(9)))
        assertTrue(CalendarMath.inRange(d(9), d(4), d(9)))
        assertTrue(CalendarMath.inRange(d(6), d(4), d(9)))
        assertFalse(CalendarMath.inRange(d(10), d(4), d(9)))
        assertFalse(CalendarMath.inRange(d(6), d(4), null))
    }
}
