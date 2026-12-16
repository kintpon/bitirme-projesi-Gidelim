package com.gidelim.app.data

// Sunucunun (ve sahte sunucuların) hata kodları: Supabase fonksiyonları "raise exception 'BLOCKED'"
// gibi hata verir; kod hata mesajının içinde gelir. Ekran koda göre anlaşılır bir mesaj gösterir.
object ServerErrors {
    const val ALREADY_MEMBER = "ALREADY_MEMBER"
    const val NOT_FRIEND = "NOT_FRIEND"
    const val BLOCKED = "BLOCKED"
    const val INVITE_NOT_FOUND = "INVITE_NOT_FOUND"

    private val known = listOf(ALREADY_MEMBER, NOT_FRIEND, BLOCKED, INVITE_NOT_FOUND)

    // Hatanın kodu (bilinen kodlardan biri değilse null)
    fun codeOf(e: Throwable): String? {
        val text = e.message ?: return null
        return known.firstOrNull { text.contains(it) }
    }
}
