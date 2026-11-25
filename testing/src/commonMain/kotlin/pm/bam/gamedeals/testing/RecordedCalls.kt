package pm.bam.gamedeals.testing

/**
 * Callbacks that record how they were called, for tests that would otherwise mock a Kotlin function type. The lab's
 * combined device-test APK runs every module's tests inside the app's process, where MockK can't build proxies for
 * function types; these work everywhere. Pass one wherever the callback goes, then check it:
 *
 * ```
 * val onOpen = RecordedCalls1<String>()
 * Screen(onOpen = onOpen)
 * onOpen.assertCalled(1, "hades")      // exactly one call with "hades"
 * onOpen.assertCalled(0, ANY_ARG)      // no calls at all
 * ```
 */
sealed class RecordedCalls {
    /** Every call's arguments, in order. */
    val calls = mutableListOf<List<Any?>>()

    /** Fails unless exactly [times] calls match [expected]; [ANY_ARG] matches any value. */
    fun assertCalled(times: Int, vararg expected: Any?) {
        val matching = calls.count { args -> args.size == expected.size && args.indices.all { expected[it] === ANY_ARG || expected[it] == args[it] } }
        if (matching != times) {
            throw AssertionError("expected $times call(s) with ${expected.toList()}, got $matching; all calls: $calls")
        }
    }

    /** Fails unless at least one call matches [expected]. */
    fun assertCalledAtLeastOnce(vararg expected: Any?) {
        val matching = calls.count { args -> args.size == expected.size && args.indices.all { expected[it] === ANY_ARG || expected[it] == args[it] } }
        if (matching == 0) throw AssertionError("expected a call with ${expected.toList()}; all calls: $calls")
    }
}

/** Matches any argument in [RecordedCalls.assertCalled]. */
object ANY_ARG

class RecordedCalls0 : RecordedCalls(), () -> Unit {
    override fun invoke() { calls += listOf<Any?>() }
}

class RecordedCalls1<A> : RecordedCalls(), (A) -> Unit {
    override fun invoke(a: A) { calls += listOf<Any?>(a) }
}

class RecordedCalls2<A, B> : RecordedCalls(), (A, B) -> Unit {
    override fun invoke(a: A, b: B) { calls += listOf<Any?>(a, b) }
}

class RecordedCalls3<A, B, C> : RecordedCalls(), (A, B, C) -> Unit {
    override fun invoke(a: A, b: B, c: C) { calls += listOf<Any?>(a, b, c) }
}
