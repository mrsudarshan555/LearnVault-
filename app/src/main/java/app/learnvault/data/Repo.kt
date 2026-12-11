package app.learnvault.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The single source of truth for the learner's state in the native app (replaces the page's global S and save()).
 *
 *  - state: StateFlow<LvState>. Screens collect it; ViewModels never keep their own copy.
 *  - update { old -> new }: replaces the state at once (UI sees it immediately) and queues ONE disk write on a background
 *    thread. Rapid updates are merged: only the newest state is written.
 *  - load(): reads the file on Dispatchers.IO while the splash is shown; `ready` turns true when done.
 *
 * The feature classes (Tracker, Reels, Alarms, Store ...) are NOT touched; screens call them directly.
 */
object Repo {
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state: MutableStateFlow<LvState> = MutableStateFlow(LvState())
    private val _ready: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val writes: Channel<Unit> = Channel(Channel.CONFLATED)
    private var ctx: Context? = null
    private var writer: Boolean = false

    val state: StateFlow<LvState> = _state.asStateFlow()
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (ctx != null) return
        ctx = context.applicationContext
        val c = ctx!!
        if (!writer) {
            writer = true
            scope.launch {
                for (u in writes) {
                    LvStateStore.save(c, _state.value)
                }
            }
        }
        scope.launch {
            val st = LvStateStore.load(c)
            _state.value = st
            _ready.value = true
        }
    }

    /** Atomic read-modify-write of the whole state. Ignored (returns false) until the state has been loaded, so a change can never overwrite unloaded data. */
    fun update(change: (LvState) -> LvState): Boolean {
        if (!_ready.value) return false
        while (true) {
            val old = _state.value
            val new = change(old)
            if (_state.compareAndSet(old, new)) break
        }
        writes.trySend(Unit)
        return true
    }
}
