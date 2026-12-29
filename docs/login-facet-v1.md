# Rainbow Login facet v1

Normative keywords (MUST, MUST NOT) are as in RFC 2119. Schema: `schemas/login-facet-v1.schema.json`.
Reference types: `ui-data` `LoginFacet.kt` (package `dev.droidtop.lib.plugins.ui`).

## Wire shape

```json
{"id":"provider-login","kind":"login","v":1,"subject":{"type":"plugin"},"targets":["accounts.credentials"],"connection":"site"}
```

- Exactly these six keys. Unknown keys at any level MUST be rejected; so MUST any other `v`, `kind`,
  `subject.type`, or `targets` value. `v` is the number `1` (not a string or Boolean). The stable facet `id` matches `^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$`; multiple distinct login declarations may be supplied. Conflicting connections for one facet ID are rejected.
- `connection` is a local reference matching `^[a-z][a-z0-9_-]{0,63}$`. It is the only body datum.
- v1 defines no `priority` or `ttl`. A plugin MUST NOT supply args, actions, login URLs, signed-in state,
  account names, tokens, passwords, secrets or credentials; any such field is an unknown field.

Source portability: `LoginFacet.kt` is plain common Kotlin with no JVM-only references. The `v` check is an exact
decimal-text comparison with 1 (no `Double` conversion), so it behaves the same on JVM and Kotlin/Native. This only
covers the source file; native host integration is separate work.

## Shared conformance corpus

`schemas/login-facet-v1.vectors.json` is one language-neutral array of `{name, valid, facet}` records. Every validator
and parser consumes this same file. The schema ends `id` and `connection` with `(?![\s\S])` (strict end of input)
instead of `$`, because Python `re` lets `$` match before a trailing newline and ECMAScript does not; the grammar is
unchanged and the Kotlin parser's full-string match already rejects a trailing newline.

```sh
python3 schemas/test_login_facet_vectors.py                  # jsonschema Draft202012Validator
node schemas/test-login-facet-vectors.cjs                    # Ajv2020 (ajv must be resolvable, e.g. NODE_PATH)
# Kotlin/JVM (set SERIAL_JSON_JAR and SERIAL_CORE_JAR to installed 1.9.0 JVM libraries):
model=ui-data/src/main/kotlin/dev/droidtop/lib/plugins/ui/LoginFacet.kt
fixture=ui-data/src/nativeTest/kotlin/dev/droidtop/plugins/conformance/LoginFacetVectorFixture.kt
kotlinc "$model" "$fixture" -classpath "$SERIAL_JSON_JAR:$SERIAL_CORE_JAR" -include-runtime -d vectors.jar
java -cp "vectors.jar:$SERIAL_JSON_JAR:$SERIAL_CORE_JAR" dev.droidtop.plugins.conformance.LoginFacetVectorFixtureKt \
  < schemas/login-facet-v1.vectors.json
# Kotlin/Native Linux (set SERIAL_JSON_KLIB and SERIAL_CORE_KLIB to installed 1.9.0 linuxX64 libraries):
kotlinc-native "$model" "$fixture" -library "$SERIAL_JSON_KLIB" -library "$SERIAL_CORE_KLIB" \
  -target linux_x64 -entry dev.droidtop.plugins.conformance.main -o vectors-native
./vectors-native.kexe < schemas/login-facet-v1.vectors.json
```

Limitations: this is source-only conformance; no production parser, host wiring or package manifest is added. Every
numeric value in the corpus is exactly representable as an IEEE-754 double, so Ajv and the exact parser agree. A host
JSON decoder MUST preserve number precision (the Kotlin fixture keeps the lexical text); exact-number near-one cases
beyond double precision are covered separately by the JVM `LoginFacetTest`; `LoginFacetNativeFixture` also checks
adjacent floating-point values and the native projection.

## Host rules

1. The host determines the owner (built-in, or plugin id) from where the declaration was read, and independently
   verifies the plugin is installed and admitted at its **current installation generation**, using its full host-issued generation token (e.g. exact signed manifest digest), not a truncated number. A facet carrying a
   stale generation is ignored.
2. The host registers the actual connection capability itself. A declaration alone never yields a row.
3. Resolution is by namespaced owner (`builtin:<id>` / `plugin:<id>`, plus generation) and connection.
   A plugin-owned record is admitted only if that same owner+generation declared that connection.
4. Two differing records for the same owner+connection are a conflict: all are rejected. Identical repeats collapse.
5. The facet does not authorize anything. Offering an action (sign-in, reconnect, sign-out, manage) is not
   executing it; no dynamic grants are created.
6. Built-in providers use the same `LoginRecord` model and are subject to the same admission; there is no second
   account store.

## Host record (not wire data)

`LoginRecord`: owner, opaque local connection id, provider display name, optional account display, state
(`SIGNED_OUT`, `SIGNED_IN`, `NEEDS_RECONNECT`, `UNAVAILABLE`), host-verified methods (`OS_PASSWORD_AUTOFILL`, `HOST_WEB_FORM`,
`BROWSER`, `BROWSER_PASSKEY` only when truly supported and with `BROWSER`, `DEVICE_CODE`, `APP_APPROVAL`, `HOST_API_KEY`) and
allowed host actions. It MUST NOT hold credential contents, URLs or plugin-claimed signed-in state; state and
account display come from the host.

Existing host-owned connections remain visible for management/revocation even for legacy plugins that do not emit this new kind. Hosts may bridge a previously admitted manifest-defined account as a host declaration for its exact existing adapter-local connection, not treat a plugin reply as authority. No application should hide existing credentials solely because a plugin declines to return its facet.
