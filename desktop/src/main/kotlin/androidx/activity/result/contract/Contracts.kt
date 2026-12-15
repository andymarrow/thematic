package androidx.activity.result.contract

abstract class ActivityResultContract<I, O> {
    abstract fun grant(input: I): O
}

object ActivityResultContracts {
    class RequestPermission : ActivityResultContract<String, Boolean>() {
        override fun grant(input: String) = true
    }
    class RequestMultiplePermissions : ActivityResultContract<Array<String>, Map<String, Boolean>>() {
        override fun grant(input: Array<String>) = input.associateWith { true }
    }
}
