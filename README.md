# Personal Keyguard fork

This repository is a personal-use fork of [Keyguard by Artem Chepurnyi](https://github.com/AChep/keyguard-app). It is a client for Bitwarden-compatible servers (including a self-hosted Vaultwarden) and KeePass/KDBX databases. It is not affiliated with Bitwarden, Inc. Keep upstream attribution. Upstream store listings, hosted services, and releases are not releases of this fork.

## Goals and priorities

1. Build working, installable applications for Android phones, Wear OS, macOS Apple Silicon, Windows, and Linux. Preserve local vault security, unlock, autofill where supported, and data integrity.
2. Make the applications work with our own Vaultwarden and synchronize vault changes across devices. Offline creation and editing must remain available, with changes synchronized safely after reconnection.
3. Make the useful Keyguard Premium capabilities available consistently in this personal configuration: vault writes, two-way sync, and, when needed, multiple accounts. Do not make core use depend on upstream purchase systems or hosted relay services. This does not change any server-side Vaultwarden/Bitwarden entitlement.
4. Preserve translations and useful Linux AppStream metadata while integrating compatible upstream improvements. Prefer features that work locally or with our own Vaultwarden; any additional self-hosted service must be an explicit choice.
5. Remove and keep out application telemetry, analytics, and crash reporting. This is a required end state, but it is the last priority after working applications and reliable sync. Do not reintroduce Firebase Analytics or Crashlytics during upstream updates.

After the desktop apps and vault sync work, evaluate the upstream **Chrome-only** browser extension. It is optional and must not delay the core applications. The extension requires the matching desktop connector and native messaging; it is not a standalone vault client. No Chrome Web Store publication is planned.

## Target platforms and current status

| Target | Project module | Current fork status |
| --- | --- | --- |
| Android 17 phone | `androidApp` (`none` flavor) | Compile/target SDK 37 is configured and debug/signed release APK builds passed CI; device compatibility and Vaultwarden integration still need testing. |
| Wear OS 5.0 | `wearApp` | Debug and signed release APK builds passed CI; OnePlus Watch 3 integration still needs testing. |
| macOS Apple Silicon (M2) | `desktopApp` Compose Desktop | ARM64 DMG workflow exists, but its job was cancelled; packaging and application behavior are unverified. |
| Windows 10 | `desktopApp` | Source target exists; this fork has no Windows CI artifact yet. |
| Linux | `desktopApp` | Source target and Flatpak AppStream metadata exist; this fork has no Linux desktop CI artifact yet. |
| Google Chrome on desktop | `browserExtension` + `desktopBrowserHost` | Install the upstream extension from the Chrome Web Store; the fork's desktop builds bundle the connector, which accepts that extension. The fork does not build its own. Untested. |

These are **compatibility goals**, not a claim that every target has been validated. The current source version is 3.14.1: upstream stable 3.14.0 (tag `r20261212`) plus the fork's patches. Every upstream integration requires regression checks, especially for sync, signing, telemetry, and packaging.

Android, Wear and Compose Desktop fall back to a build-included Premium state without a purchase. The fork has **not** rewritten the underlying Premium checks. Linked devices synchronizes **app settings**, not Vaultwarden vault items, and is not part of core vault sync. It stays off until you create or join a link; with a blank relay URL it uses the upstream relay `wss://relay.keyguard.dev`. The app checks this fork's GitHub Releases for updates daily; turn it off in settings.

## Features retained from Keyguard

The codebase retains these upstream capabilities:

- An encrypted local vault with Bitwarden/Vaultwarden and KeePass/KDBX accounts, expressive search, filters, and multi-account views.
- Offline reading and, where entitlement allows, writing; queued changes, two-way account sync, and conflict resolution.
- Android autofill, passkeys where supported, Watchtower, backups, export, attachment upload and preview, and bulk vault actions.
- Password, passphrase, SSH/GPG key, and email-alias generators; custom wordlists, shortcuts, placeholders, and URL overrides.
- SSH/GPG agents and tools, desktop environments, credential exchange, CLI, and MCP integration where supported.

Availability varies by platform, entitlement, server capabilities, and any optional external service selected by the user. The desktop and phone apps must be tested together before relying on cross-device behavior.

## Preview

These are bundled upstream screenshots of the interface; they are not proof that the personal fork has been tested on every target device.

| Android | Wear OS | Linux desktop |
| --- | --- | --- |
| ![Vault on Android](screenshots/phone/Screenshot_20250825_174631.png) | ![Vault on Wear OS](screenshots/wear/vault_list.png) | ![Vault on Linux](screenshots/linux/home_default.png) |

## Builds and installation

See [docs/BUILDING.md](docs/BUILDING.md) for the existing GitHub Actions workflows, signing secrets, local prerequisites, and release procedure. Our CI currently builds Android and Wear; the release workflow additionally attempts an unsigned/not-notarized Apple Silicon DMG. It does **not** yet build Windows or Linux desktop installers. No Google Play, Microsoft Store, Flathub, or other store publication is configured for this fork.

The last attempted GitHub release did not produce all three artifacts. Do not treat Actions artifacts or upstream downloads as a completed release of this fork.

## Translations and AppStream

Keep the bundled translations in `common/src/commonMain/composeResources/` and run the relevant translation checks when resources change. Upstream translations are managed through [Keyguard's Crowdin project](https://crowdin.com/project/keyguard); using this fork does not require Crowdin or another localization service at runtime. Fork-specific text should be translated within this repository before claiming localization support.

Keep the Linux AppStream metadata at `desktopApp/flatpak/com.artemchep.keyguard.metainfo.xml` and validate it when Linux packaging or listings change. It currently carries upstream identifiers and links; do not present it as a published listing for this fork without review.

## Origin and license

This fork retains the upstream project's attribution. It is intended for personal use.
