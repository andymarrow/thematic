package app.thematic.net

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow

/** Where signing in stands, for the screen that started it. */
object SignIn {
    sealed interface State {
        data object Idle : State
        data object Waiting : State          // the browser is open
        data object Finishing : State        // back with a code, swapping it for a session
        data class Failed(val key: String) : State
    }

    val state = MutableStateFlow<State>(State.Idle)

    suspend fun finish(uri: Uri) {
        state.value = State.Finishing
        state.value = try {
            Supa.finish(uri)
            Account.refresh()
            State.Idle
        } catch (f: Supa.Fail) {
            State.Failed(f.key)
        }
    }
}
