package dev.yclient.app.app

import android.app.Application
import kotlinx.coroutines.launch

/** Приложение: создаёт [AppGraph] и восстанавливает сессию. */
class YClientApplication : Application() {
    /** Граф зависимостей процесса. */
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.appScope.launch { graph.session.restore() }
    }
}
