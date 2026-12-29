package dev.droidtop.lib.plugins.ui

// Rainbow Login facet, v1: pure typed data, no Android/Qt, no I/O, no secrets. Normative text: docs/login-facet-v1.md,
// wire schema: schemas/login-facet-v1.schema.json. A facet only NAMES a local connection reference; it authorizes nothing.
// The host owns every fact in [LoginRecord] and decides admission with [LoginProjection.admit].

private val LOCAL_CONNECTION = Regex("^[a-z][a-z0-9_-]{0,63}$")
private val FACET_ID = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
private val STABLE_ID = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")
private val GENERATION = Regex("^[A-Za-z0-9][A-Za-z0-9._:-]{0,159}$")
private const val MAX_DISPLAY = 80

private fun cleanDisplay(s: String): Boolean =
    s.isNotBlank() && s.length <= MAX_DISPLAY && s.none { it.isISOControl() }

private val DECIMAL_TEXT = Regex("^\\+?([0-9]*)(?:\\.([0-9]*))?(?:[eE]([+-]?[0-9]+))?$")

/**
 * True only for a [Number] whose exact decimal text equals 1 (`1`, `1.0`, `1E0`, `0.1E1`, ...). Portable: no JVM-only
 * types and no Double conversion, so arbitrary-precision values extremely near 1 are rejected. NaN, infinities,
 * negatives, strings and Booleans never match.
 */
private fun isOne(v: Any?): Boolean {
    if (v !is Number) return false
    val text = runCatching { v.toString() }.getOrNull() ?: return false
    val m = DECIMAL_TEXT.matchEntire(text) ?: return false
    val intPart = m.groupValues[1]
    val digits = intPart + m.groupValues[2]
    val exp = m.groupValues[3].ifEmpty { "0" }.toLongOrNull() ?: return false
    val nonZero = digits.filter { it != '0' }
    if (nonZero != "1") return false
    // value = 0.<digits> * 10^(intPart.length + exp); the lone 1 at index i makes it 10^(point - i - 1).
    return exp == digits.indexOf('1') + 1L - intPart.length
}

/** Outcome of strict facet parsing: either an accepted [LoginFacetV1] or a stable rejection [reason]. */
sealed interface LoginFacetParse {
    data class Accepted(val facet: LoginFacetV1) : LoginFacetParse
    data class Rejected(val reason: String) : LoginFacetParse
}

/**
 * The only thing a plugin supplies: a LOCAL [connection] reference. Envelope (exact, unknown keys rejected):
 * `{"id":"provider-login","kind":"login","v":1,"subject":{"type":"plugin"},"targets":["accounts.credentials"],"connection":"site"}`.
 */
class LoginFacetV1 private constructor(val id: String, val connection: String) {
    override fun equals(other: Any?): Boolean = other is LoginFacetV1 && other.id == id && other.connection == connection
    override fun hashCode(): Int = 31 * id.hashCode() + connection.hashCode()
    override fun toString(): String = "LoginFacetV1"

    companion object {
        const val KIND = "login"
        const val VERSION = 1L
        const val TARGET = "accounts.credentials"
        private val KEYS = setOf("id", "kind", "v", "subject", "targets", "connection")

        fun parse(raw: Map<*, *>): LoginFacetParse {
            fun no(r: String) = LoginFacetParse.Rejected(r)
            if (raw.keys.any { it !is String }) return no("non-string key")
            val unknown = raw.keys.filterIsInstance<String>().filter { it !in KEYS }
            if (unknown.isNotEmpty()) return no("unknown field")
            val missing = KEYS.sorted().firstOrNull { it !in raw }
            if (missing != null) return no("missing field: $missing")
            val id = raw["id"] as? String ?: return no("bad id")
            if (!FACET_ID.matches(id)) return no("bad id")
            if (raw["kind"] != KIND) return no("bad kind")
            if (!isOne(raw["v"])) return no("unsupported v")
            val subject = raw["subject"] as? Map<*, *> ?: return no("bad subject")
            if (subject.size != 1 || subject["type"] != "plugin") return no("bad subject")
            val targets = raw["targets"] as? List<*> ?: return no("bad targets")
            if (targets.size != 1 || targets[0] != TARGET) return no("bad targets")
            val connection = raw["connection"] as? String ?: return no("bad connection")
            if (!LOCAL_CONNECTION.matches(connection)) return no("bad connection")
            return LoginFacetParse.Accepted(LoginFacetV1(id, connection))
        }
    }
}

/** Host-authoritative owner of a connection. Never taken from a plugin's own claim. */
sealed interface LoginOwner {
    /** Namespaced, collision-free key: `builtin:<id>` or `plugin:<id>`. */
    val key: String

    data class BuiltIn(val id: String) : LoginOwner {
        init { require(STABLE_ID.matches(id)) { "bad built-in owner id" } }
        override val key: String get() = "builtin:$id"
    }

    /** A plugin at one exact installation [generation]; a reinstall/update with a new generation is a different owner. */
    data class Plugin(val id: String, val generation: String) : LoginOwner {
        init {
            require(STABLE_ID.matches(id)) { "bad plugin owner id" }
            require(GENERATION.matches(generation)) { "bad generation" }
        }
        override val key: String get() = "plugin:$id"
    }
}

/** Login methods the host ACTUALLY supports for a connection, never a plugin's claim. */
enum class LoginMethod { OS_PASSWORD_AUTOFILL, HOST_WEB_FORM, BROWSER, BROWSER_PASSKEY, DEVICE_CODE, APP_APPROVAL, HOST_API_KEY }

enum class LoginState { SIGNED_OUT, SIGNED_IN, NEEDS_RECONNECT, UNAVAILABLE }

/** Actions the host may offer. Offering one is not executing it and grants nothing. */
enum class LoginAction { SIGN_IN, RECONNECT, SIGN_OUT, MANAGE }

/**
 * What a surface may show about one connection. Holds no credential contents. [connectionId] is opaque and local to
 * [owner]; resolution is always by owner + connection.
 */
data class LoginRecord(
    val owner: LoginOwner,
    val connectionId: String,
    val providerDisplayName: String,
    val accountDisplay: String? = null,
    val state: LoginState,
    val methods: Set<LoginMethod>,
    val actions: Set<LoginAction>,
) {
    init {
        require(LOCAL_CONNECTION.matches(connectionId)) { "bad connection id" }
        require(cleanDisplay(providerDisplayName)) { "bad provider display name" }
        require(accountDisplay == null || cleanDisplay(accountDisplay)) { "bad account display" }
        require(LoginMethod.BROWSER_PASSKEY !in methods || LoginMethod.BROWSER in methods) { "passkey requires browser" }
        require(LoginAction.SIGN_IN !in actions || (state == LoginState.SIGNED_OUT && methods.isNotEmpty())) { "sign-in not offerable" }
        require(LoginAction.RECONNECT !in actions || (state == LoginState.NEEDS_RECONNECT && methods.isNotEmpty())) { "reconnect not offerable" }
        require(LoginAction.SIGN_OUT !in actions || state == LoginState.SIGNED_IN || state == LoginState.NEEDS_RECONNECT) { "sign-out not offerable" }
        require(accountDisplay == null || state == LoginState.SIGNED_IN || state == LoginState.NEEDS_RECONNECT) { "account without connection" }
    }

    /** Identity used for resolution and duplicate detection. */
    val resolutionKey: String get() = owner.key + "/" + connectionId
}

/** A plugin's parsed facet, bound by the HOST to the owner it was read from. */
data class LoginDeclaration(val owner: LoginOwner.Plugin, val facet: LoginFacetV1)

/** The host's current admission truth: admitted built-in ids and each admitted plugin's CURRENT generation. */
class AdmittedOwners(builtIns: Set<String>, plugins: Map<String, String>) {
    private val builtIns = builtIns.toSet()
    private val plugins = plugins.toMap()

    fun admits(owner: LoginOwner): Boolean = when (owner) {
        is LoginOwner.BuiltIn -> owner.id in builtIns
        is LoginOwner.Plugin -> plugins[owner.id] == owner.generation
    }
}

data class LoginRejection(val resolutionKey: String, val reason: String)

data class LoginProjectionResult(val records: List<LoginRecord>, val rejections: List<LoginRejection>) {
    /** Resolve by exact owner (incl. generation) + connection; null when not admitted. */
    fun resolve(owner: LoginOwner, connectionId: String): LoginRecord? =
        records.firstOrNull { it.owner == owner && it.connectionId == connectionId }
}

object LoginProjection {
    /**
     * Admits host [records]. A record survives only if its owner is admitted at that exact generation, a plugin-owned
     * record has a [declarations] entry for the same owner (id AND generation) and connection, and no other differing
     * record claims the same owner+connection (all conflicting copies are dropped; byte-identical repeats collapse).
     * Declarations alone never produce a row. Output order follows [records].
     */
    fun admit(
        declarations: List<LoginDeclaration>,
        records: List<LoginRecord>,
        admitted: AdmittedOwners,
    ): LoginProjectionResult {
        val rejections = mutableListOf<LoginRejection>()
        val declared = declarations.filter { admitted.admits(it.owner) }
            .groupBy { it.owner to it.facet.id }
            .values.filter { duplicates -> duplicates.map { it.facet.connection }.distinct().size == 1 }
            .flatten().map { it.owner to it.facet.connection }.toSet()
        // Stale or untrusted copies are rejected on their own and must not poison a current record's key.
        val byKey = records.filter { admitted.admits(it.owner) }.groupBy { it.resolutionKey }
        val out = mutableListOf<LoginRecord>()
        val seen = mutableSetOf<String>()
        for (r in records) {
            val key = r.resolutionKey
            val reason = when {
                !admitted.admits(r.owner) -> "owner not admitted or stale generation"
                r.owner is LoginOwner.Plugin && (r.owner to r.connectionId) !in declared -> "connection not declared by owner"
                byKey.getValue(key).toSet().size > 1 -> "conflicting duplicate"
                else -> null
            }
            if (reason != null) rejections += LoginRejection(key, reason) else if (seen.add(key)) out += r
        }
        return LoginProjectionResult(out, rejections)
    }
}
