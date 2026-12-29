package dev.droidtop.lib.plugins.ui.hosted

import dev.droidtop.lib.plugins.ui.AdmittedOwners
import dev.droidtop.lib.plugins.ui.LoginAction
import dev.droidtop.lib.plugins.ui.LoginDeclaration
import dev.droidtop.lib.plugins.ui.LoginFacetParse
import dev.droidtop.lib.plugins.ui.LoginFacetV1
import dev.droidtop.lib.plugins.ui.LoginMethod
import dev.droidtop.lib.plugins.ui.LoginOwner
import dev.droidtop.lib.plugins.ui.LoginProjection
import dev.droidtop.lib.plugins.ui.LoginRecord
import dev.droidtop.lib.plugins.ui.LoginState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LoginFacetTest {
    private fun wire(): MutableMap<String, Any?> = mutableMapOf(
        "id" to "provider-login",
        "kind" to "login",
        "v" to 1,
        "subject" to mapOf("type" to "plugin"),
        "targets" to listOf("accounts.credentials"),
        "connection" to "site",
    )

    private fun rejected(m: Map<*, *>) = LoginFacetParse.Rejected::class.java.isInstance(LoginFacetV1.parse(m))

    private val plugin = LoginOwner.Plugin("acme", "digest-3")
    private val facet = (LoginFacetV1.parse(wire()) as LoginFacetParse.Accepted).facet
    private val admitted = AdmittedOwners(setOf("host-store"), mapOf("acme" to "digest-3"))

    private fun record(
        owner: LoginOwner = plugin,
        conn: String = "site",
        name: String = "Acme",
        state: LoginState = LoginState.SIGNED_OUT,
    ) = LoginRecord(owner, conn, name, null, state, setOf(LoginMethod.BROWSER), setOf(LoginAction.SIGN_IN, LoginAction.MANAGE))

    @Test
    fun `exact envelope is accepted`() {
        assertEquals("site", facet.connection)
        assertTrue(LoginFacetV1.parse(wire().apply { put("v", 1L) }) is LoginFacetParse.Accepted)
    }

    @Test
    fun `unknown keys are rejected at both levels`() {
        for (k in listOf("args", "action", "url", "signedIn", "account", "token", "password", "secret", "credential", "priority", "ttl")) {
            assertTrue(k, rejected(wire().apply { put(k, "x") }))
        }
        assertTrue(rejected(wire().apply { put("subject", mapOf("type" to "plugin", "id" to "x")) }))
    }

    @Test
    fun `wrong or missing wire values are rejected`() {
        assertTrue(rejected(wire().apply { put("v", 2) }))
        assertTrue(LoginFacetV1.parse(wire().apply { put("v", 1.0) }) is LoginFacetParse.Accepted)
        assertTrue(rejected(wire().apply { put("v", 1.1) }))
        assertTrue(rejected(wire().apply { put("v", "1") }))
        assertTrue(rejected(wire().apply { put("v", true) }))
        assertTrue(rejected(wire().apply { put("id", "other/id") }))
        assertTrue(rejected(wire().apply { put("id", "x".repeat(65)) }))
        assertTrue(rejected(wire().apply { put("kind", "link") }))
        assertTrue(rejected(wire().apply { put("subject", mapOf("type" to "host")) }))
        assertTrue(rejected(wire().apply { put("targets", listOf("accounts.credentials", "x")) }))
        assertTrue(rejected(wire().apply { put("targets", listOf("other")) }))
        assertTrue(rejected(wire().apply { put("connection", "https://evil.example/login") }))
        assertTrue(rejected(wire().apply { put("connection", "Site") }))
        assertTrue(rejected(wire().apply { put("connection", null) }))
        for (k in wire().keys) assertTrue(k, rejected(wire().apply { remove(k) }))
        assertTrue(rejected(mapOf(1 to 2)))
    }

    @Test
    fun `version accepts every numeric form equal to one`() {
        val ones = listOf<Number>(
            1, 1L, 1.toShort(), 1.toByte(), 1.0, 1.0f,
            java.math.BigInteger.ONE, java.math.BigDecimal.ONE, java.math.BigDecimal("1.000"),
            java.math.BigDecimal("1E0"), java.math.BigDecimal("1e+0"), java.math.BigDecimal("0.1E1"),
            java.math.BigDecimal("10E-1"), java.math.BigDecimal("0.01E2"),
            java.math.BigDecimal("1." + "0".repeat(400)),
        )
        for (n in ones) assertTrue(n.toString(), LoginFacetV1.parse(wire().apply { put("v", n) }) is LoginFacetParse.Accepted)
    }

    @Test
    fun `version rejects near-one non-one and non-number values`() {
        val bad = listOf<Any?>(
            0, -1, 2, 10, 0L, 1.1, 0.1, -1.0, 1.0000000000000002, 0.9999999999999999,
            Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Float.NaN,
            java.math.BigInteger.TEN, java.math.BigInteger.ZERO, java.math.BigInteger.ONE.negate(),
            java.math.BigDecimal("1." + "0".repeat(400) + "1"), java.math.BigDecimal("0." + "9".repeat(400)),
            java.math.BigDecimal("1E1"), java.math.BigDecimal("0.1E0"), java.math.BigDecimal("-1"),
            "1", "1.0", true, false, null, listOf(1), mapOf("v" to 1),
        )
        for (n in bad) assertTrue(n.toString(), rejected(wire().apply { put("v", n) }))
    }

    @Test
    fun `version preserves exact decimal representations and rejects a failing Number`() {
        // Some JVM JSON adapters provide a Number wrapper whose text preserves the wire decimal.
        fun wrapped(text: String?) = object : Number() {
            override fun toByte() = 0.toByte()
            override fun toShort() = 0.toShort()
            override fun toInt() = 0
            override fun toLong() = 0L
            override fun toFloat() = 0f
            override fun toDouble() = 0.0
            override fun toString() = text ?: error("unreadable number")
        }
        for (v in listOf(".1E1", "1.", "+01.000", "1e-0", "001E0")) {
            assertTrue(v, LoginFacetV1.parse(wire().apply { put("v", wrapped(v)) }) is LoginFacetParse.Accepted)
        }
        for (v in listOf("", ".", "1e9223372036854775807", "1E-9223372036854775808", "1e", "1.0001", null)) {
            assertTrue(rejected(wire().apply { put("v", wrapped(v)) }))
        }
    }

    @Test
    fun `record model refuses unsupported combinations`() {
        fun bad(block: () -> Unit) = try { block(); fail() } catch (_: IllegalArgumentException) {}
        bad { LoginRecord(plugin, "site", "A", null, LoginState.SIGNED_OUT, setOf(LoginMethod.BROWSER_PASSKEY), emptySet()) }
        bad { LoginRecord(plugin, "site", "A", "me", LoginState.SIGNED_OUT, setOf(LoginMethod.BROWSER), emptySet()) }
        bad { LoginRecord(plugin, "site", "A", null, LoginState.SIGNED_IN, setOf(LoginMethod.BROWSER), setOf(LoginAction.SIGN_IN)) }
        bad { LoginRecord(plugin, "site", "A", null, LoginState.SIGNED_OUT, emptySet(), setOf(LoginAction.SIGN_IN)) }
        bad { LoginRecord(plugin, "Not Local", "A", null, LoginState.SIGNED_OUT, emptySet(), emptySet()) }
        bad { LoginRecord(plugin, "site", " ", null, LoginState.SIGNED_OUT, emptySet(), emptySet()) }
    }

    @Test
    fun `admitted plugin record resolves by exact owner generation and connection`() {
        val r = record()
        val res = LoginProjection.admit(listOf(LoginDeclaration(plugin, facet)), listOf(r), admitted)
        assertEquals(listOf(r), res.records)
        assertEquals(r, res.resolve(plugin, "site"))
        assertNull(res.resolve(LoginOwner.Plugin("acme", "digest-2"), "site"))
        assertNull(res.resolve(plugin, "other"))
        assertNull(res.resolve(LoginOwner.BuiltIn("acme"), "site"))
    }

    @Test
    fun `untrusted stale or mismatched connection is rejected`() {
        val decl = listOf(LoginDeclaration(plugin, facet))
        val unknown = LoginOwner.Plugin("ghost", "digest-1")
        val stale = LoginOwner.Plugin("acme", "digest-2")
        val res = LoginProjection.admit(
            decl + LoginDeclaration(unknown, facet) + LoginDeclaration(stale, facet),
            listOf(record(unknown), record(stale), record(conn = "other"), record()),
            admitted,
        )
        assertEquals(listOf(record()), res.records)
        assertEquals(3, res.rejections.size)
        // a declaration at an older generation does not vouch for a current-generation record
        val onlyOld = LoginProjection.admit(listOf(LoginDeclaration(stale, facet)), listOf(record()), admitted)
        assertTrue(onlyOld.records.isEmpty())
        // a declaration alone makes no row
        assertTrue(LoginProjection.admit(decl, emptyList(), admitted).records.isEmpty())
    }

    @Test
    fun `duplicates conflicting are dropped and identical collapse`() {
        val decl = listOf(LoginDeclaration(plugin, facet))
        val same = LoginProjection.admit(decl, listOf(record(), record()), admitted)
        assertEquals(1, same.records.size)
        val conflict = LoginProjection.admit(decl, listOf(record(), record(name = "Acme Evil")), admitted)
        assertTrue(conflict.records.isEmpty())
        assertEquals(2, conflict.rejections.size)
        // a stale copy does not poison the current record
        val withStale = LoginProjection.admit(decl, listOf(record(LoginOwner.Plugin("acme", "digest-2"), name = "Old"), record()), admitted)
        assertEquals(listOf(record()), withStale.records)
    }

    @Test
    fun `built-in records use the same model and need no declaration but need admission`() {
        val b = LoginOwner.BuiltIn("host-store")
        val ok = LoginProjection.admit(emptyList(), listOf(record(b)), admitted)
        assertNotNull(ok.resolve(b, "site"))
        assertEquals("builtin:host-store/site", ok.records[0].resolutionKey)
        assertTrue(LoginProjection.admit(emptyList(), listOf(record(LoginOwner.BuiltIn("unknown"))), admitted).records.isEmpty())
    }

    @Test fun distinctFacetIdsSupportMultipleConnectionsButConflictingIdDoesNotGrant() {
        val second = (LoginFacetV1.parse(wire().apply { put("id", "second-login"); put("connection", "other") }) as LoginFacetParse.Accepted).facet
        val conflict = (LoginFacetV1.parse(wire().apply { put("connection", "other") }) as LoginFacetParse.Accepted).facet
        val records = listOf(record(), record(conn = "other"))
        assertEquals(2, LoginProjection.admit(listOf(LoginDeclaration(plugin, facet), LoginDeclaration(plugin, second)), records, admitted).records.size)
        assertTrue(LoginProjection.admit(listOf(LoginDeclaration(plugin, facet), LoginDeclaration(plugin, conflict)), records, admitted).records.isEmpty())
    }
}
