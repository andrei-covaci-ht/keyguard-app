# Keyguard

This is a **personal-use fork** of upstream Keyguard. It maintains a local encrypted
vault and connects to a self-hosted Vaultwarden (Bitwarden-compatible) server or
KeePass/KDBX databases. Keep upstream attribution; do not treat
upstream store listings, hosted services, or release artifacts as this fork's.

## Fork goals, in priority order

1. Working, installable apps and safe vault data on Android 17 phones, Wear OS 5.0
   (including OnePlus Watch 3), macOS Apple Silicon/M2, Windows 10, and Linux.
   These are targets, not claims of currently verified compatibility.
2. Reliable vault synchronization between our devices through our own Vaultwarden,
   including offline writes, reconnect, and conflict handling. Do not require
   production Vaultwarden credentials in CI; test with the real server separately.
3. Make useful Keyguard Premium capabilities work in this personal setup across
   target platforms: writing and editing vault data, two-way sync, and multiple
   accounts when needed. Distinguish application gates from server-side
   Bitwarden/Vaultwarden entitlements. Do not assume changing UI labels unlocks
   the underlying operations.
4. Preserve translations and Linux AppStream metadata. Integrate upstream fixes
   that work locally or with our own server. A new external or self-hosted service
   is an explicit architectural choice, not a silent dependency.
5. Keep application telemetry, analytics, and crash reporting out. This is a
   required end state but the last implementation priority after functioning
   apps and sync. Check dependency graphs and built artifacts after updates;
   do not remove unrelated Google platform libraries just for their vendor name.

For Chrome, use the upstream extension from the Chrome Web Store: the release
connector in `desktopBrowserHost` only accepts its store ID. Do not build or
publish a fork extension, and do not add Firefox, Edge or Safari, without a
request. After each upstream sync, check the connector still speaks the store
extension's protocol. Decided: keep the upstream relay fallback for linked
devices and the default-on update check (pointed at this fork's releases).

Current baseline is 3.14.1 (upstream stable 3.14.0, tag r20261212, plus fork patches). Android `none`, Wear and Compose Desktop
receive `Premium.INCLUDED` (desktop from upstream code, the rest from fork patches). This is not a tested
end-to-end unlock of every feature. The custom CI currently builds only Android
and Wear, and the existing release workflow additionally attempts an Apple
Silicon DMG. Windows/Linux installers and Chrome extension builds are future
work. Read `docs/BUILDING.md` before changing build or signing steps.

For upstream updates, start from a published stable tag, not an unreleased
`master`. Compare toolchains, account encryption, Vaultwarden compatibility,
offline behavior, and data-safety fixes before merging. Re-check the fork's
signing, workflows, and telemetry removal after every integration. Google
Drive, upstream hosted relay, and browser-store publishing are not prerequisites
for our core apps; do not silently add those runtime service dependencies.

## Structure

The app is written using Kotlin Multiplatform + Compose Multiplatform + native Rust modules. We are using Gradle as the build system.

Kotlin is preferred for implementing common features. If a feature requires a large platform-dependent surface, then a native Rust module is preferred. For small one-function cases we can use Kotlin's `actual`/`expect`.

_Rust is preferred over use of JNA for new code._

### Modules

Main modules for different platforms:
- `androidApp/` for Android phones;
- `wearApp/` for Wear OS;
- `desktopApp/` JVM/Compose Desktop target for Linux, Windows and macOS;
- `browserExtension/` and `desktopBrowserHost/` for the optional Chrome
  extension (see below).

Upstream also contains Apple-native and iOS modules. They are not current fork
deliverables. Preserve shared-code compatibility when practical, but do not add
their builds or deployment jobs without a request.

Browser specific modules: `browserExtension/` is the upstream Chrome and Firefox extension; this fork builds Chrome only (TypeScript + Svelte, built with pnpm); `desktopBrowserHost/` the Rust native messaging host that relays it to the desktop app; `feature/browser-extension/` the app side. `browserExtension/protocol/README.md` specifies the protocol, which the Rust, Kotlin and TypeScript code all follow.

The shared-module split is incremental:
- `standard/presentation/` contains full-app state producers without Compose dependencies;
- `feature/*/` contain the optional features.

New pure presentation modules must not depend on `common/` or application modules,
even transitively. During migration, adapters in `common/` or optional UI modules connect
pure producers to the existing screen lifecycle, persisted fields, navigation, and localized resources.
Apply `keyguard.compose-free` to enforce this boundary.

Utility modules each implement a library we wish existed; the modules are independent and granular.
The exception is `util/ffi/`, the shared native-bridge leaf.

Integration modules implement projects that are useful for testing Keyguard. For example,
it's a good idea to put a test implementation of Android Credential provider app that we
can later use to test the Keyguard's own implementation.

Server modules include upstream companion services such as the documentation
website and license server. The personal build must not depend on the upstream
license service. Linked devices from newer upstream versions sync **app settings**,
not Vaultwarden items; they may need a separate self-hosted relay and are not
part of the required Vaultwarden sync path.

## Development

Optimize for safe, incremental, reviewable changes. Keep edits tightly scoped to the user request. Simpler solutions are usually better. Code re-use is important. Preserve existing architecture and naming patterns inside each feature area.

### Check every surface

The most common defect is a change that works on the path you tested and is missing everywhere else.
Before starting the work, here's a minimal list to keep in mind:

- **Platforms.** Check the target Android, Wear, macOS Apple Silicon, Windows,
  and Linux paths affected by a change. Do not expand scope to other upstream
  platforms automatically.
- **Environments.** Linux Flatpak may need sandbox-specific handling. CI may
  lack local tools. Keep platform-specific fallbacks explicit.
- **Localization.** Do not hardcode strings. Do not overly avoid plurals. Use placeholders when needed.
- **Docs.** Update this fork's `README.md` and `docs/BUILDING.md` when claims
  or release steps change. Maintain `server/web/` only when editing that site;
  do not copy upstream marketing claims into fork docs.
- **Delivery.** Changes in the build process usually affect CI/CD scripts.
  Keep routine push/PR checks on Linux and expensive macOS work release-only.

### Building

Several builds often run on the same machine at once, so keep every build small and on shared settings:

GitHub Actions is the normal build path. Do not install JDK, Android SDK/NDK,
Rust, or signing tools on the user's machine for a routine release. Never print,
commit, or upload `.release-secrets/`, keystores, passwords, or Vaultwarden
credentials. Keep signing keys persistent; do not generate one per build.

- **Scope.** Run the narrowest task that proves the change, e.g. `./gradlew :common:desktopTest --tests '...'`. Avoid root-level `build`, `check` and `assemble`.
- **Settings.** Don't override memory or daemon settings: no `-Dorg.gradle.jvmargs`, `kotlin.daemon.jvmargs`, `kotlin.compiler.execution.strategy` or `org.gradle.daemon.registry.base`. Each override starts a daemon other builds can't reuse.
- **Daemons.** Avoid stopping or killing Gradle or Kotlin daemons (`--stop`, `pkill java`). Other builds might run on them. The exception is a daemon the stall report lists as stuck: no build can use it, so kill it by PID. `--stop` does not reach it.
- **Stalls.** Run long builds in the background. If one makes no progress for 10 minutes, run `python3 scripts/report_build_stall.py` and report its output instead of retrying.

### Lint checks

Run the checks relevant to the changed language, for each affected module:

- **Kotlin:** `./gradlew :<module>:detekt` for static analysis, and `./gradlew :<module>:detektCustomRules` for Keyguard-specific rules;
- **Rust:** Run `cargo fmt --all -- --check` and Clippy for the affected crate or workspace;
- **Swift:** If an upstream merge changes Apple-native sources, `xcode/scripts/lint-swift.sh` runs strict `swift format` checks; add `--fix` to format sources.
- **TypeScript:** in `browserExtension/`, run `pnpm typecheck`, `pnpm lint`, `pnpm format:check` and `pnpm test`. `browserExtension/BUILDING.md` lists the setup they need.

Run the checks relevant to the changed platform:

- **Android:** `./gradlew lint` for Android Lint.

### Localization

Keep the bundled translations in `common/src/commonMain/composeResources/`.
Upstream manages many translations through Crowdin, but this fork must not
require that service at runtime. Edit base strings in the repo, retain
localized resources, and run translation checks when resources change. Do not
enable upstream synchronization workflows without reviewing their effects.

### AppStream

Preserve `desktopApp/flatpak/com.artemchep.keyguard.metainfo.xml` for Linux.
Review identifiers, links and screenshots before any fork-specific package or
listing; do not claim upstream store listings as this fork's. Validate metadata
when Linux packaging changes.

The browser extension reuses the app's strings: add each key it uses to `browserExtension/strings.allowlist`.
`pnpm generate:strings` exports them; the output is not committed.

### Documentation

The upstream website lives at `server/web/`. If that site is changed, its users
need concise, factual documentation:
- Say what it does, not how it feels.
- Shorten or split dense sentences. Less is better.
- Cut adverbs, or use a stronger verb.
- Prefer simpler terms.

### High-level architecture

#### Dependency injection

Platform entrypoints bootstrap DI and platform services:

- Android app bootstrap: `androidApp/src/main/java/com/artemchep/keyguard/Main.kt`
- Desktop app bootstrap: `desktopApp/src/jvmMain/kotlin/com/artemchep/keyguard/Main.kt`
- there are also common shared DI entrypoints.

We use Koin with the compiler plugin. Apply `keyguard.koin` to modules that own DI wiring, group definitions into explicit modules per domain, and prefer the compiler DSL for constructor injection. Keep domain and presentation constructors free of Koin; resolve dependencies at composition boundaries. Vault-scoped definitions live in a typed scope that is created on unlock and closed on lock.

Keep module holders as `val module = module { ... }` referenced directly from `modules(...)`/`includes(...)`, avoid runtime module loading and blanket `@Provided`, and treat `KOIN-W003` at a production entry point as a failed build. Test fixtures that load caller-supplied override modules can't be verified and may report it. Only compiling an application root validates the full graph.

#### Navigation + screens

- Navigation is route-driven (`Route`, `NavigationIntent`, `NavigationNode`) and hosts screen content in a stack-based router.
- A router keeps its stacks in a `NavigationPile`. A pure reducer (`NavigationReducer.kt`) turns an intent into a new stack state, then the pile creates and destroys entries to match it.
- Screen state is usually produced via `produceScreenState(...)`, which connects a feature state flow to navigation lifecycle and persisted screen state.
- `RememberScreenStateFlow` and `RememberStateFlowScopeImpl` provide:
    - lifecycle-aware flow sharing,
    - persisted screen fields (in-memory + disk-backed),
    - scoped side effects (navigation, messaging, background actions).

For reference, here are the files for the **feedback feature**:

- Screen: `common/src/commonMain/kotlin/com/artemchep/keyguard/feature/feedback/FeedbackScreen.kt`
- State: `common/src/commonMain/kotlin/com/artemchep/keyguard/feature/feedback/FeedbackState.kt`
- State producer: `common/src/commonMain/kotlin/com/artemchep/keyguard/feature/feedback/FeedbackStateProducer.kt`

Practical rule: for new screens, follow the same split:

- `XxxScreen.kt` for rendering,
- `XxxState.kt` for UI contract,
- `XxxStateProducer.kt` for state composition, persistence, and side effects.
