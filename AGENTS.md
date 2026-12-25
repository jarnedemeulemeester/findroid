# AGENTS.md

Findroid: a third-party native Android client for Jellyfin (phone and TV apps).

## Project scope

[`docs/scope.md`](docs/scope.md) defines what Findroid will add, may add and will never add. Read it before implementing features or acting on user or issue requests.

- Findroid plays movies and TV shows only — no music, photos, books, Live TV or other media types. Don't widen the supported set in `data/src/main/java/dev/jdtech/jellyfin/models/CollectionType.kt` (`supported`) or the `BaseItemKind` mapping in `FindroidItem.kt`.
- Official Jellyfin servers only (12.0+) — no other media servers, no plugin ecosystems, no third-party content providers.
- Native Jetpack Compose UI only — no WebView wrappers.
- If a request falls under "Features that will not be added" in the scope doc, don't implement it — point at the doc instead. Anything outside the "will be added" and "may be added" lists needs maintainer sign-off first.

## Commands

- Build (what CI runs): `./gradlew assembleDebug`
- Format check (CI fails on this): `./gradlew ktfmtCheck`
- Auto-format: `./gradlew ktfmtFormat` — run before committing `.kt`/`.kts` changes
- JDK 17 is required (CI uses Temurin 17; Gradle toolchain is pinned to 17)

Formatting is ktfmt in `kotlinLangStyle` (4-space indent), applied to all subprojects.

## Verification

There are no unit or instrumentation tests in this repo. Verify changes with `ktfmtCheck` plus `assembleDebug` (or a narrower `assembleLibreDebug`).

## Build variants (easy to get wrong)

- Every module has a single product flavor `libre` (dimension `variant`) plus build types `debug`, `release`, `staging`. Task names and output paths include the flavor, e.g. `:app:phone:assembleLibreRelease`, APKs land in `app/phone/build/outputs/apk/libre/...`.
- APK builds are split per ABI (arm64-v8a, armeabi-v7a, x86, x86_64) — one build produces 4 APKs per app. Splits are auto-disabled for `bundle*` tasks.
- Debug app id is `dev.jdtech.jellyfin.debug`, staging `.staging` (can be installed alongside release).

## Versioning / SDK config

- App version (`APP_CODE`, `APP_NAME`), compile/target/min SDK, and build tools versions live in `buildSrc/src/main/kotlin/Versions.kt` — not in the app build files or the version catalog.
- Dependency versions: `gradle/libs.versions.toml`.
- Release changelogs: `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (add one when bumping `APP_CODE`).

## Module layout

- `app:phone`, `app:tv` — application modules (`MainActivity`/`BaseApplication` live here)
- `core` — shared UI: viewmodels, navigation, models, Hilt modules
- `data` — Room database and Jellyfin SDK data layer
- `player:core`, `player:local` — player abstraction and local playback (ExoPlayer, mpv)
- `setup`, `modes:film`, `settings` — setup wizard, "film" Jellyfin mode, settings UI
- Dependency direction: apps depend on all modules; `core` depends on `data`, `player:core`, `settings`
- Typesafe project accessors are enabled: use `projects.core`, `projects.data`, etc. in Gradle files

## Gotchas

- Room schema export directory is `data/schemas/` and the JSON files are committed. Changing `@Database` entities requires a migration and produces a new schema file — don't delete old ones.
- Non-English `strings.xml` files are managed via Weblate (see README); don't hand-edit them. Root `lint.xml` ignores `MissingTranslation` for this reason.
- `local.properties` (SDK path) is gitignored and required for builds.
- Releases are published by the `Publish` GitHub workflow on `v*` tags via fastlane (`bundle exec fastlane publish`); it requires keystore/Play credentials that are not available locally.
