package nl.mpcjanssen.simpletask.util

import android.util.Log
import java.util.concurrent.Executors

/**
 * Serial background queue for file store operations.
 *
 * All actions are executed one at a time in submission order. Previously this class
 * launched a separate coroutine for every action, which allowed concurrent saves,
 * reloads and archives to race with each other.
 */
open class ActionQueue(val qName: String) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, qName).apply { isDaemon = true }
    }

    fun add(description: String, r: () -> Unit) {
        Log.i(qName, "-> $description")
        executor.execute {
            Log.i(qName, "<- $description")
            try {
                r.invoke()
            } catch (t: Throwable) {
                Log.e(qName, "Action failed: $description", t)
            }
        }
    }

    /**
     * Kept for source compatibility with older callers. The executor is created eagerly,
     * so there is no worker thread that needs an explicit start.
     */
    @Suppress("unused")
    fun start() {
    }
}

object FileStoreActionQueue : ActionQueue("FSQ")
