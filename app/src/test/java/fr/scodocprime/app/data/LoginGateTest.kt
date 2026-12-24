package fr.scodocprime.app.data

import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LoginGateTest {
    private fun together(n: Int, gate: LoginGate, login: () -> Unit): Int {
        val seen = gate.tries
        val go = CountDownLatch(1)
        val failed = AtomicInteger()
        val all = List(n) {
            thread {
                go.await()
                try { gate.pass(seen) { login() } } catch (_: Exception) { failed.incrementAndGet() }
            }
        }
        go.countDown()
        all.forEach { it.join() }
        return failed.get()
    }

    @Test fun simultaneousRequestsLogInOnce() {
        val gate = LoginGate()
        val sent = AtomicInteger()
        assertEquals(0, together(8, gate) { sent.incrementAndGet(); Thread.sleep(20) })
        assertEquals(1, sent.get())
    }

    @Test fun oneRefusalIsNotSentAgainByTheOthers() {
        val gate = LoginGate()
        val sent = AtomicInteger()
        assertEquals(8, together(8, gate) { sent.incrementAndGet(); throw LoginRetryException("essai") })
        assertEquals(1, sent.get())
    }

    @Test fun aLaterRequestMayTryAgain() {
        val gate = LoginGate()
        assertFailsWith<LoginRetryException> { gate.pass(gate.tries) { throw LoginRetryException("essai") } }
        var sent = 0
        gate.pass(gate.tries) { sent++ }
        assertEquals(1, sent)
    }

    @Test fun typedCredentialsAreAlwaysTried() {
        val gate = LoginGate()
        val seen = gate.tries
        assertFailsWith<LoginRetryException> { gate.pass(seen) { throw LoginRetryException("essai") } }
        var sent = 0
        gate.pass(seen, always = true) { sent++ }
        assertEquals(1, sent)
    }
}
