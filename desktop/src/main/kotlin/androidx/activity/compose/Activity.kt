package androidx.activity.compose

import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** No system back gesture on a Mac window; the app's own back buttons do the job. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") enabled
    @Suppress("UNUSED_EXPRESSION") onBack
}

class ManagedActivityResultLauncher<I, O>(private val onResult: (O) -> Unit, private val answer: (I) -> O) {
    fun launch(input: I) = onResult(answer(input))
}

/** Permission prompts don't exist on the Mac: every request is granted right away. */
@Composable
fun <I, O> rememberLauncherForActivityResult(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): ManagedActivityResultLauncher<I, O> =
    remember(contract) { ManagedActivityResultLauncher(onResult) { contract.grant(it) } }
