package dev.yclient.app.core.domain

/** Поиск оригинальной версии трека. Не бросает: недоступный список означает «оригинала нет». */
interface LibertyLookup {
    suspend fun lookup(trackId: String): String?
}
