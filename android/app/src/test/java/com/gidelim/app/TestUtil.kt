package com.gidelim.app

import com.gidelim.app.data.Category
import com.gidelim.app.data.DateFilter
import com.gidelim.app.data.Event
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeData
import java.time.LocalDate
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

// Testlerde sunucu yerine sahte veri (FakeEventApi / FakeAuthApi) kullanılıyor; onlar beklemeden
// cevap verdiği için "suspend" fonksiyonlar burada doğrudan çalıştırılabilir (ek kütüphane gerekmez).
fun <T> runSync(block: suspend () -> T): T {
    var result: Result<T>? = null
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
    return checkNotNull(result) { "Sahte sunucu beklemeden cevap vermeliydi" }.getOrThrow()
}

// Eski getEvents testleri için: sunucu aramasını (sahte veriyle) çalıştırır.
fun searchSync(
    categories: Set<Category> = emptySet(),
    dateFilter: DateFilter = DateFilter.ALL,
    onlyFree: Boolean = false,
    maxKm: Double? = null,
    query: String = "",
    from: LocalDate? = null,
    to: LocalDate? = null,
    minPrice: Int = 0,
    maxPrice: Int? = null,
    studentDiscount: Boolean = false,
    accessible: Boolean = false
): List<Event> = runSync {
    EventRepository.search(categories, dateFilter, onlyFree, maxKm, query, from, to, minPrice, maxPrice, studentDiscount, accessible)
}

fun eventSync(id: Int): Event? = runSync { EventRepository.loadEvent(id) }

// Sahte etkinlikleri ve yorumlarını telefondaki listeye yükler (sunucudan gelmiş gibi).
fun preloadFakeEvents() {
    runSync {
        (FakeData.events + FakeData.pastEvents).forEach {
            EventRepository.loadEvent(it.id)
            EventRepository.loadReviews(it.id)
        }
    }
}
