package app.rakho

import android.app.Application
import kotlinx.coroutines.launch

class RakhoApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        // A job that was rendering when the process died is marked interrupted so it can be resumed.
        graph.scope.launch { graph.coordinator.recoverAfterRestart() }
    }
}

val android.content.Context.graph: AppGraph get() = (applicationContext as RakhoApp).graph
