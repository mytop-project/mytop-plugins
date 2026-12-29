package dev.droidtop.lib.plugins.ui

// droidtop runtime-common's dev.droidtop.library.settings NoticeDialogs.kt, moved here (mytop-project/tracker#867, ui-shared step 3):
// the same model, generic over the host [H] its callbacks are handed (droidtop's is android.content.Context, which it
// keeps as typealiases in its own package). SPEC and tracker references are droidtop's.

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * A danger dialog's question (docs/SPEC.md 7k, "Notices": the danger dialog). [notice] is a Danger notice: its
 * title, its outcome as the body, its "We recommend Cancel." as the recommendation and its exact terms as the
 * details. [items] lists the plugins it is about when there are several (one dialog for all of them).
 */
class DangerConfirm(
    val notice: Notice<*>,
    val proceedLabel: String,
    val items: List<String> = emptyList(),
    val cancelLabel: String = "Cancel",
)

/** What a confirm dialog came back with. Anything but a deliberate press of the proceed button is [Cancel]. */
enum class ConfirmAnswer { Proceed, Cancel }

/**
 * The dialogs that ask before something changes (docs/SPEC.md 7k, "Notices"): the danger dialog and the plain
 * confirm. Code anywhere (a catalog's suspend action, the plugin host) asks and suspends; whichever surface is
 * showing has attached itself as the host and draws the question in its own window, with Cancel on the left and
 * focused. With no host attached nothing can be asked, so the answer is Cancel: a risky change never happens
 * without the person seeing it.
 */
object NoticeDialogs {
    /** One open question. [danger] is null for a plain confirm. */
    class Request internal constructor(
        val notice: Notice<*>,
        val proceedLabel: String,
        val cancelLabel: String,
        val items: List<String>,
        val danger: Boolean,
    ) {
        internal val answer = CompletableDeferred<ConfirmAnswer>()
    }

    private val _pending = MutableStateFlow<Request?>(null)

    /** The question a host should draw now, or null. */
    val pending: StateFlow<Request?> = _pending.asStateFlow()

    private val hosts = MutableStateFlow<List<Any>>(emptyList())

    // Guards every change to [hosts] and [_pending] together with [epoch], so a host list change, a publication and
    // an answer or detach are each one step. Nothing suspends while it is held.
    private val lock = Any()

    // Bumped each time the last host detaches. A question remembers the epoch it was asked in and answers Cancel
    // when it wakes in a later one, so a queued ask cannot show on a host that attached after the surface it was
    // asked for went away. Guarded by [lock].
    private var epoch = 0L

    /** Whether [token] is the host that draws: the one attached last (the surface on top). */
    fun drawsHere(token: Any): Boolean = hosts.value.lastOrNull() === token

    /** The hosts in attach order, for a host composable to observe [drawsHere] changing. */
    val hostTokens: StateFlow<List<Any>> = hosts.asStateFlow()

    /** Attaches [token] as the host on top; hosts are told apart by identity, as in [drawsHere]. */
    fun attachHost(token: Any) = synchronized(lock) {
        hosts.value = hosts.value.filterNot { it === token } + token
    }

    /**
     * Detaches [token] (by identity). When it was the last host nothing can draw the open question, so it is answered
     * Cancel and cleared, and the questions queued behind it answer Cancel as they wake, even if another host has
     * attached by then. With another host remaining the open question stays.
     */
    fun detachHost(token: Any): Unit = synchronized(lock) {
        val before = hosts.value
        val after = before.filterNot { it === token }
        if (after.size == before.size) return@synchronized
        hosts.value = after
        if (after.isEmpty()) {
            epoch++
            _pending.value?.let {
                _pending.value = null
                it.answer.complete(ConfirmAnswer.Cancel)
            }
        }
    }

    /**
     * Waits up to [timeoutMs] for a surface to attach; true once one is. For a question asked during a switch, when
     * the screen just left has no host and the one arriving attaches only once it composes (mytop-project/tracker#389:
     * the keep-running offer was answered Cancel before Gaming could draw it).
     */
    suspend fun awaitHost(timeoutMs: Long): Boolean =
        kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { hosts.first { it.isNotEmpty() } } != null

    /** Asks the danger question; suspends until it is answered. Cancel when no surface can ask. */
    suspend fun confirmDanger(confirm: DangerConfirm): ConfirmAnswer =
        ask(Request(confirm.notice, confirm.proceedLabel, confirm.cancelLabel, confirm.items, danger = true))

    /** The same card for an Info or Caution question (a plugin's `ui.prompt confirm` too), with no danger fill. */
    suspend fun confirm(notice: Notice<*>, cancelLabel: String = "Cancel", proceedLabel: String): ConfirmAnswer =
        ask(Request(notice, proceedLabel, cancelLabel, emptyList(), danger = false))

    private suspend fun ask(request: Request): ConfirmAnswer {
        val askedIn = synchronized(lock) { if (hosts.value.isEmpty()) null else epoch } ?: return ConfirmAnswer.Cancel
        // One at a time: a second question waits for the first to be answered, then tries again.
        while (true) {
            val blocker = synchronized(lock) {
                if (hosts.value.isEmpty() || epoch != askedIn) return ConfirmAnswer.Cancel
                val open = _pending.value
                if (open == null) _pending.value = request
                open
            } ?: break
            blocker.answer.await()
        }
        return try {
            request.answer.await()
        } finally {
            synchronized(lock) {
                if (_pending.value === request) _pending.value = null
                request.answer.complete(ConfirmAnswer.Cancel)
            }
        }
    }

    /** The host's answer. A dismissal that is not a press of the proceed button is [ConfirmAnswer.Cancel]. */
    fun answer(request: Request, answer: ConfirmAnswer) {
        synchronized(lock) {
            if (_pending.value !== request) return
            _pending.value = null
            request.answer.complete(answer)
        }
    }
}
