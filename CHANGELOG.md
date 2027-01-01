# Changelog

All notable changes to mytop-plugins. Versions follow [Semantic Versioning](https://semver.org/)
(in 0.x, only a new minor version may break the interface; CI's `semver` job enforces it).

## [Unreleased]

### Changed
- Pins mytop-sync e0cef54 (0.6.2, libonii-sync) instead of e6bb104, so a program that links libonii-sync through `onii-sync-rs` has one sync-core in its graph (mytop-project/tracker#1035, #1041 slice C). No interface change.

## [0.7.0]

### Changed (breaking)
- Moves with mytop-sync 0.6.0, which calls windowcast's identity and pairing in the shared library libonii-windowcast through `onii-windowcast-rs` (mytop-project/tracker#1035, dynamic linking). `PeerId` in mytop-sync's types is now `onii_windowcast_rs::PeerId`; consumers update the family together. This crate's own interface is unchanged.
- Building or running anything that uses it needs libonii-windowcast 0.41 (the `libonii-windowcast0.41` package on Linux, `onii_windowcast.dll` on Windows, the APK's own `libonii_windowcast.so` on Android); `scripts/stage-windowcast-lib.sh` builds it for this checkout's tests and CI.

## [0.6.1]

### Added
- Define the shared Login facet v1 and host-owned account projection, with strict declaration admission and no credential payloads.
- Restore the shared Kotlin manifest identifiers and portable plugin interoperability design contract. Manifest identifiers are metadata, not runtime support or permission grants.

### Fixed
- Make the Login facet v1 schema reject a trailing newline in `id` and `connection` under Python and ECMAScript validators alike, matching the Kotlin parser; add a shared conformance corpus with Python, Ajv and Kotlin fixtures. The accepted grammar is unchanged.
- Make the shared Login facet source compilable on Kotlin/Native without changing its exact JVM numeric version semantics.
- Cancel pending and queued plugin confirmation dialogs when their final UI surface closes; keep the open dialog on another attached surface.

### Changed
- Release qualified unstable, testing and stable source from their matching branches; preserve existing version tags.

## [0.6.0]

### Changed (breaking)
- Align shared public plugin context types with mytop-sync 0.5 and the corresponding library family. Consumers must update the family together.

## [0.5.0]

### Changed (breaking)
- Use mytop-sync v0.4.0, which adds the `apps` protocol (Android apps following the person between paired devices,
  mytop-project/tracker#1012). Its core types are a new minor version, so a program moves mytop-sync and this library
  together. Nothing else changed here.

## [0.4.0]

### Changed (breaking)
- Use mytop-sync v0.3.0, which adds the whole-desktop watch request and keeps the address a device was met at when it
  pairs. Its core types are a new minor version, so a program must move mytop-sync and this library together.

## [0.3.6]

### Changed
- Use mytop-sync v0.2.4 so the agent family shares the invitation-host cancellation fix and one set of core types. Consumer CI checks the released sync source with this candidate.

## [0.3.5]

### Added
- Define the optional isolated document retrieval relay and its bounded response transport.

## [0.3.4]

### Changed
- Use mytop-sync v0.2.3 throughout the shared library family, including cancellable pairing and generation-owned discovery offers. Consumer CI resolves the coordinated family together before testing.

## [0.3.3]

### Added
- A surface-independent response-body relay for Android 26+: `IWebDownloadHost` and
  `IWebDownloadProvider`. Activity fallbacks can hand actual download bodies to the host's
  existing jobs, with the same offer acknowledgement, scope and cancellation limits.
  Existing surface interface transaction order is unchanged.

## [0.3.2]

### Added
- Android web-provider surface interfaces: an API 30+ remote view, bounded navigation events,
  explicit isolated-browse and download-body capabilities, one-use response pipes, and acceptance/cancellation.
  The existing plugin runtime method order is unchanged. Consumers compile the new AIDL files from this repository.

## [0.3.1]

### Changed
- The manifest names mytop-project and moves its pins to the renamed libraries (mytop-sync v0.2.2), so a program that pins this
  tag finds one source for each library (a crate under two URLs is two crates to Cargo). Same code otherwise.

## [0.3.0]

### Changed
- Rust 1.91 is the oldest these crates build with (`rust-version` 1.85 -> 1.91), as mytop-sync 0.2.1 needs: Ubuntu's newest
  versioned rustc in noble-updates and jammy-updates, which Pythia builds with (owner, 2026-11-12). The lock takes the
  newest compatible version of every dependency.
- Pins mytop-sync v0.2.1 (was v0.1.6). plugins-contexts re-exports sync-core's `valid_context` as `valid_id`, so this is
  a new minor version. droidtop, droidtop-agent, mytop-games and mytop-saves move to mytop-sync 0.2 together
  (mytop-project/tracker#573).

## [0.2.3]

### Added
- `ui-data`, a plain-JVM Kotlin module: the catalog model droidtop's settings and pages are built from, moved from
  droidtop runtime-common's `dev.droidtop.library.settings` (`SettingsCatalog.kt`, `Notice.kt`, `CatalogPage.kt`,
  `JobLook.kt`, `StatusMark.kt`, `NoticeDialogs.kt`), generic over the host [H] its callbacks are handed, so the shared
  UI can draw it without droidtop (mytop-project/tracker#867, ui-shared step 3). What only one host can show (droidtop's
  folder and document pickers, Launcher3's settings) extends the new `PlatformItem`; `NestedScreenItem.resolve` takes the
  host's registry of screens. droidtop's tests of this code (`NoticeTest`, `NoticeDialogsTest`) moved with it, run through
  typealiases over a host as droidtop will use them; `CatalogTest` is new. Its API is checked in
  (`ui-data/api/ui-data.api`), and CI's `kotlin` job holds the code to it.

## [0.2.2]

### Changed
- Builds with Rust 1.85 (`rust-version` 1.89 → 1.85): Pythia builds these crates with Ubuntu's rustc-1.85, as
  Launchpad does. 1.89 came from droidtop-agent b5e7094, only for std's `File::lock`, which mytop-sync 0.1.6 no
  longer needs. A new `msrv` CI job checks the workspace with 1.85, resolving dependencies to versions 1.85 can
  build, as a consumer's lock would.
- Pins mytop-sync v0.1.6, the release that builds with 1.85.

## [0.2.1]

### Added
- CI's `semver` job: `cargo-semver-checks` against the last release, so a breaking change fails unless its version and
  this CHANGELOG say so (mytop-project/tracker#867).

### Changed
- `plugins-contexts`: built on mytop-sync v0.1.2 (cross-store links, mytop-project/tracker#798), so droidtop-agent can take
  mytop-sync v0.1.2 and link one sync-core.

## [0.2.0]

### Added
- `android/aidl`: the plugin host's Android interface (`IPluginRuntime`, `IPluginRuntimeCallback`,
  `IPluginHostBroker`, `IAppInterfaceDoor`, package `dev.droidtop.pluginhost`), which droidtop and Enginehost each
  copied by hand and whose copies had drifted (Enginehost's `IPluginRuntime` still described contract 1). droidtop's
  current files, moved unchanged; CI compiles them with the SDK's `aidl`. mytop-project/tracker#867 step 1.

## [0.1.3]

### Changed
- `plugins-contexts`: a snapshot is never taken over a copy still waiting to be taken in. A copy the adapter
  deferred (the app was open) holds the handheld's changes the app has not got, so `refresh` takes no snapshot
  while a copy is pending, and the copy is delivered first. From droidtop-agent 5222686, which landed in
  droidtop-agent's copy of this crate after it moved here.

## [0.1.2]

### Changed
- Built on mytop-sync v0.1.1, as 0.1.1 meant to be. 0.1.1 was released with its pins unchanged (still mytop-sync
  v0.1.0), so it is the same as 0.1.0; use 0.1.2.

## [0.1.1]

### Changed
- Built on mytop-sync v0.1.1 (sync-core 0.1.1: a forgotten device is told it is not paired), so a program
  using this library and mytop-sync links one copy of sync-core.

## [0.1.0]

### Added
- `plugins-contexts`: context adapters: the programs plugins publish to sync their supporting state, offered, approved, installed and run. Moved from droidtop-agent `0ec4110` `crates/contexts` unchanged but for its package name (mytop-project/tracker#867 step 1).
