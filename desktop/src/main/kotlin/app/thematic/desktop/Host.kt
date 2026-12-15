package app.thematic.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/** A window's lifecycle and view-model store for the app's screens (also when drawn without a window, in tests). */
@Composable
fun MacHost(content: @Composable () -> Unit) {
    val owner = remember {
        object : LifecycleOwner, ViewModelStoreOwner {
            val registry = LifecycleRegistry.createUnsafe(this).also { it.currentState = Lifecycle.State.RESUMED }
            override val lifecycle: Lifecycle get() = registry
            override val viewModelStore = ViewModelStore()
        }
    }
    CompositionLocalProvider(LocalLifecycleOwner provides owner, LocalViewModelStoreOwner provides owner) { content() }
}
