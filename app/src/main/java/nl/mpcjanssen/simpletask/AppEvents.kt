package nl.mpcjanssen.simpletask

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Application-wide UI/data events. Replaces the deprecated
 * androidx.localbroadcastmanager implementation with a coroutine-friendly
 * SharedFlow. Collectors are lifecycle-aware in Activities/Fragments.
 */
sealed class AppEvent {
    data object TaskListChanged : AppEvent()
    data object SelectionChanged : AppEvent()
    data object SyncStart : AppEvent()
    data object SyncDone : AppEvent()
    data object UpdateStateIndicator : AppEvent()
    data object ThemeChanged : AppEvent()
    data object DatebarSizeChanged : AppEvent()
    data object MainFontSizeChanged : AppEvent()
    data object AuthFailed : AppEvent()
    data object FileSync : AppEvent()
    data object UpdateWidgets : AppEvent()
}

object AppEvents {
    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    fun emit(event: AppEvent) {
        _events.tryEmit(event)
    }
}
