package dev.yclient.app.app

import androidx.compose.runtime.staticCompositionLocalOf

/** Граф зависимостей для экранов. Экраны не создают клиентов сами (ТЗ, раздел 6.1). */
val LocalAppGraph =
    staticCompositionLocalOf<AppGraph> {
        throw IllegalStateException("AppGraph is not provided: wrap the content in MainActivity")
    }
