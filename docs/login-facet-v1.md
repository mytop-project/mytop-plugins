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
