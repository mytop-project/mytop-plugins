package dev.droidtop.lib.plugins.ui

// Portability fixture, not a Gradle test. Compile with kotlinc-native together with LoginFacet.kt, e.g.
//   kotlinc-native ui-data/src/main/kotlin/dev/droidtop/lib/plugins/ui/LoginFacet.kt \
//     ui-data/src/nativeTest/kotlin/dev/droidtop/lib/plugins/ui/LoginFacetNativeFixture.kt -target linux_x64 -entry dev.droidtop.lib.plugins.ui.main -o login-facet-native
// Exits non-zero (uncaught exception) on the first failed check.

private fun check(ok: Boolean, what: String) {
    if (!ok) throw IllegalStateException("FAILED: $what")
}

private fun wire(v: Any?): Map<String, Any?> = mapOf(
    "id" to "provider-login",
    "kind" to "login",
    "v" to v,
    "subject" to mapOf("type" to "plugin"),
    "targets" to listOf("accounts.credentials"),
    "connection" to "site",
)

private fun accepted(v: Any?) = LoginFacetV1.parse(wire(v)) is LoginFacetParse.Accepted

private fun record(owner: LoginOwner, name: String = "Acme") = LoginRecord(
    owner, "site", name, null, LoginState.SIGNED_OUT, setOf(LoginMethod.BROWSER), setOf(LoginAction.SIGN_IN),
)

fun main() {
    for (v in listOf<Any?>(1, 1L, 1.0, 1.0f)) check(accepted(v), "accept v=$v")
    val near = listOf<Any?>(
        1.0000000000000002, 0.9999999999999999, 1.1, 0, 2, -1, Double.NaN, Double.POSITIVE_INFINITY,
        Double.NEGATIVE_INFINITY, "1", true, null,
    )
    for (v in near) check(!accepted(v), "reject v=$v")

    val facet = (LoginFacetV1.parse(wire(1)) as LoginFacetParse.Accepted).facet
    val current = LoginOwner.Plugin("acme", "digest-3")
    val stale = LoginOwner.Plugin("acme", "digest-2")
    val admitted = AdmittedOwners(emptySet(), mapOf("acme" to "digest-3"))
    val decl = listOf(LoginDeclaration(current, facet))

    val ok = LoginProjection.admit(decl, listOf(record(current)), admitted)
    check(ok.records == listOf(record(current)), "current record admitted")
    check(ok.resolve(current, "site") != null, "current resolves")
    check(ok.resolve(stale, "site") == null, "stale generation does not resolve")

    val withStale = LoginProjection.admit(decl, listOf(record(stale, "Old"), record(current)), admitted)
    check(withStale.records == listOf(record(current)), "stale copy does not poison current")
    check(withStale.rejections.size == 1, "stale copy rejected")

    val collision = LoginProjection.admit(decl, listOf(record(current), record(current, "Evil")), admitted)
    check(collision.records.isEmpty(), "conflicting duplicates dropped")
    check(collision.rejections.size == 2, "both conflicting copies rejected")

    println("LoginFacet native fixture OK")
}
