package dev.droidtop.lib.plugins.ui.hosted

import dev.droidtop.lib.plugins.ui.spokenName

// droidtop runtime-common's test of the same name, moved with the code it tests (mytop-project/tracker#867).

import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The danger dialog's contract and the flash's Recent list (docs/SPEC.md 7k, "Asking before a change, and the
 * flash"; mytop-project/tracker#485, final design tests 15 and 18, the parts that hold without a screen): with no
 * surface to ask on the answer is Cancel; the surface on top draws; questions come one at a time; a flash lands
 * (the Recent list of flashes is droidtop's Notices, and its test stayed there).
 */
class NoticeDialogsTest {
    private val danger = DangerConfirm(Notice(NoticeTone.Danger, "Allow full access?", recommendation = "We recommend Cancel."), "Install anyway")
    private val hosts = mutableListOf<Any>()

    private fun attach(token: Any = Any()): Any = token.also { NoticeDialogs.attachHost(it); hosts += it }

    @After
    fun detach() {
        hosts.forEach { NoticeDialogs.detachHost(it) }
    }

    @Test
    fun `with no surface attached the answer is Cancel`() = runBlocking {
        assertEquals(ConfirmAnswer.Cancel, NoticeDialogs.confirmDanger(danger))
    }

    @Test
    fun `waiting for a host ends when one attaches, and gives up without one`() = runBlocking {
        assertFalse(NoticeDialogs.awaitHost(50))
        val waiting = async { NoticeDialogs.awaitHost(5_000) }
        yield()
        attach()
        assertTrue(waiting.await())
        assertTrue(NoticeDialogs.awaitHost(100))
    }

    @Test
    fun `the last host attached draws, and its answer comes back`() = runBlocking {
        val first = attach()
        val second = attach()
        assertTrue(NoticeDialogs.drawsHere(second))
        assertFalse(NoticeDialogs.drawsHere(first))
        val answer = async { NoticeDialogs.confirmDanger(danger) }
        val request = withTimeout(1_000) {
            while (NoticeDialogs.pending.value == null) yield()
            NoticeDialogs.pending.value!!
        }
        assertTrue(request.danger)
        assertEquals("Cancel", request.cancelLabel)
        assertEquals("Install anyway", request.proceedLabel)
        NoticeDialogs.answer(request, ConfirmAnswer.Proceed)
        assertEquals(ConfirmAnswer.Proceed, answer.await())
        assertNull(NoticeDialogs.pending.value)
    }

    @Test
    fun `a second question waits for the first`() = runBlocking {
        attach()
        val first = async { NoticeDialogs.confirmDanger(danger) }
        val shown = withTimeout(1_000) {
            while (NoticeDialogs.pending.value == null) yield()
            NoticeDialogs.pending.value!!
        }
        val second = async { NoticeDialogs.confirm(Notice(NoticeTone.Caution, "Turn on?"), proceedLabel = "Turn on") }
        yield()
        assertTrue(NoticeDialogs.pending.value === shown)
        NoticeDialogs.answer(shown, ConfirmAnswer.Cancel)
        assertEquals(ConfirmAnswer.Cancel, first.await())
        val next = withTimeout(1_000) {
            while (NoticeDialogs.pending.value == null || NoticeDialogs.pending.value === shown) yield()
            NoticeDialogs.pending.value!!
        }
        assertFalse(next.danger)
        NoticeDialogs.answer(next, ConfirmAnswer.Proceed)
        assertEquals(ConfirmAnswer.Proceed, second.await())
    }

    private suspend fun openRequest(): dev.droidtop.lib.plugins.ui.NoticeDialogs.Request = withTimeout(1_000) {
        while (NoticeDialogs.pending.value == null) yield()
        NoticeDialogs.pending.value!!
    }

    @Test
    fun `the last host detaching cancels the open question and the queued ones`() = runBlocking {
        val host = attach()
        val first = async { NoticeDialogs.confirmDanger(danger) }
        val shown = openRequest()
        val queued = async { NoticeDialogs.confirm(Notice(NoticeTone.Caution, "Turn on?"), proceedLabel = "Turn on") }
        yield()
        assertTrue(NoticeDialogs.pending.value === shown)
        NoticeDialogs.detachHost(host)
        assertEquals(ConfirmAnswer.Cancel, withTimeout(1_000) { first.await() })
        assertEquals(ConfirmAnswer.Cancel, withTimeout(1_000) { queued.await() })
        assertNull(NoticeDialogs.pending.value)
    }

    @Test
    fun `a remaining host still handles the open question`() = runBlocking {
        val first = attach()
        attach()
        val answer = async { NoticeDialogs.confirmDanger(danger) }
        val shown = openRequest()
        NoticeDialogs.detachHost(first)
        yield()
        assertTrue(NoticeDialogs.pending.value === shown)
        NoticeDialogs.answer(shown, ConfirmAnswer.Proceed)
        assertEquals(ConfirmAnswer.Proceed, withTimeout(1_000) { answer.await() })
    }

    @Test
    fun `a stale answer does not clear a different question and a new question after detach is Cancel`() = runBlocking {
        val host = attach()
        val first = async { NoticeDialogs.confirmDanger(danger) }
        val old = openRequest()
        NoticeDialogs.detachHost(host)
        assertEquals(ConfirmAnswer.Cancel, withTimeout(1_000) { first.await() })
        assertEquals(ConfirmAnswer.Cancel, withTimeout(1_000) { NoticeDialogs.confirmDanger(danger) })
        attach()
        val second = async { NoticeDialogs.confirmDanger(danger) }
        val next = openRequest()
        NoticeDialogs.answer(old, ConfirmAnswer.Proceed)
        assertTrue(NoticeDialogs.pending.value === next)
        NoticeDialogs.answer(next, ConfirmAnswer.Proceed)
        assertEquals(ConfirmAnswer.Proceed, withTimeout(1_000) { second.await() })
    }

    @Test
    fun `a queued question stays cancelled when a new host attaches right after the last detaches`() = runBlocking {
        val host = attach()
        val first = async { NoticeDialogs.confirmDanger(danger) }
        val shown = openRequest()
        val queued = async { NoticeDialogs.confirm(Notice(NoticeTone.Caution, "Turn on?"), proceedLabel = "Turn on") }
        yield() // the queued question is now waiting behind [shown]
        assertTrue(NoticeDialogs.pending.value === shown)
        NoticeDialogs.detachHost(host)
        val replacement = attach() // before either waiter has woken
        assertEquals(ConfirmAnswer.Cancel, withTimeout(1_000) { first.await() })
        assertEquals(ConfirmAnswer.Cancel, withTimeout(1_000) { queued.await() })
        assertNull(NoticeDialogs.pending.value)
        // A question asked after the new host attached is a new one and works.
        val fresh = async { NoticeDialogs.confirmDanger(danger) }
        val next = openRequest()
        assertTrue(NoticeDialogs.drawsHere(replacement))
        NoticeDialogs.answer(next, ConfirmAnswer.Proceed)
        assertEquals(ConfirmAnswer.Proceed, withTimeout(1_000) { fresh.await() })
    }

    @Test
    fun `hosts are told apart by identity, not equality`() = runBlocking {
        class Token(val id: Int) {
            override fun equals(other: Any?) = other is Token && other.id == id
            override fun hashCode() = id
        }
        val a = Token(1)
        val b = Token(1)
        assertEquals(a, b)
        attach(a)
        attach(b)
        assertEquals(2, NoticeDialogs.hostTokens.value.size)
        val answer = async { NoticeDialogs.confirmDanger(danger) }
        val shown = openRequest()
        NoticeDialogs.detachHost(a)
        NoticeDialogs.detachHost(a) // already gone: must not take the equal-valued b with it
        yield()
        assertTrue(NoticeDialogs.drawsHere(b))
        assertEquals(1, NoticeDialogs.hostTokens.value.size)
        assertTrue(NoticeDialogs.pending.value === shown)
        NoticeDialogs.answer(shown, ConfirmAnswer.Proceed)
        assertEquals(ConfirmAnswer.Proceed, withTimeout(1_000) { answer.await() })
    }

    @Test
    fun `concurrent attach detach and ask never hang`() = runBlocking {
        repeat(200) {
            val host = attach()
            val asked = async(kotlinx.coroutines.Dispatchers.Default) { NoticeDialogs.confirmDanger(danger) }
            val detached = async(kotlinx.coroutines.Dispatchers.Default) { NoticeDialogs.detachHost(host) }
            detached.await()
            assertEquals(ConfirmAnswer.Cancel, withTimeout(2_000) { asked.await() })
            assertNull(NoticeDialogs.pending.value)
        }
    }
}
