package com.gidelim.app.ui.screens

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

// Takvimin hesapları (Android'e bağlı değil, CalendarMathTest ile kontrol ediliyor).

enum class DatePickMode { SINGLE, RANGE } // Tek gün / Aralık

object CalendarMath {

    // Ayın takvim ızgarası, pazartesiden başlar. Ayın ilk gününden önceki boş kutular null.
    // Satır sayısı her zaman tam hafta olacak şekilde sonu da null ile doldurulur.
    fun monthGrid(month: YearMonth): List<LocalDate?> {
        val first = month.atDay(1)
        val leading = first.dayOfWeek.value - DayOfWeek.MONDAY.value // pazartesi = 0 boşluk
        val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
        val cells = List(leading) { null } + days
        val trailing = (7 - cells.size % 7) % 7
        return cells + List(trailing) { null }
    }

    // Bir güne dokununca yeni seçim (başlangıç, bitiş).
    // Tek gün: başlangıç = bitiş = o gün.
    // Aralık: ilk dokunuş başlangıç; ikincisi bitiş (önceki bir güne dokunulursa yeni başlangıç olur);
    // aralık tamamken dokunulursa baştan başlar.
    fun select(mode: DatePickMode, start: LocalDate?, end: LocalDate?, day: LocalDate): Pair<LocalDate?, LocalDate?> =
        when {
            mode == DatePickMode.SINGLE -> day to day
            start == null || end != null -> day to null
            day.isBefore(start) -> day to null
            else -> start to day
        }

    // Günün seçili aralıkta olup olmadığı (bitiş yoksa sadece başlangıç günü)
    fun inRange(day: LocalDate, start: LocalDate?, end: LocalDate?): Boolean {
        if (start == null) return false
        val last = end ?: start
        return !day.isBefore(start) && !day.isAfter(last)
    }
}
