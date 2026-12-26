# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

@AGENTS.md

AGENTS.md (imported above) holds the binding contribution rules. This file adds commands and architecture context.

## Commands

Requires JDK 21+ and `ANDROID_HOME`. The build uses the configuration cache and isolated projects.

```bash
# Build (flavor: foss; build types: debug, release, daily, beta)
./gradlew :app-thunderbird:assembleFossDebug
./gradlew -p components :ui:catalog:assembleDebug    # design system catalog app (separate included build)

# Static checks. There is no CI, so run them before pushing
./gradlew spotlessCheck                 # spotlessApply to fix; also formats Markdown
./gradlew detektAll --continue          # includes type-resolved rules that plain `detekt` skips
./gradlew :quality:konsist:test         # architecture and naming conventions
./gradlew dependencyGuard               # app dependency baselines
./gradlew lint
./gradlew testsOnCi                     # all unit tests without redundant release variants
```

### Running a single test

The task depends on the convention plugin in the module's `build.gradle.kts`:

| `ThunderbirdPlugins.Library.*` | Test sources |                               Command                                |
|--------------------------------|--------------|----------------------------------------------------------------------|
| `android`, `androidCompose`    | `src/test`   | `./gradlew :legacy:core:testDebugUnitTest --tests '*UriMatcherTest'` |
| `jvm`                          | `src/test`   | `./gradlew :mail:common:test --tests '*AddressTest'`                 |
| `kmp`, `kmpCompose`            | `src/*Test`  | `./gradlew :core:common:jvmTest --tests '*ExpiringCacheTest'`        |

In KMP modules, `src/androidHostTest` runs with `testAndroidHostTest` instead of `jvmTest`. The app module has a flavor,
so use e.g. `:app-thunderbird:testFossDebugUnitTest`.

Maestro UI flows live in `quality/e2e` (see its README).

## Architecture

### App shell

`app-thunderbird` is a thin shell. It defines the root Koin module `thunderbirdDiModule`, which includes the shared
`appCommonDiModule` and selects app-specific features. This fork has no K-9 Mail app, no Google Play flavor, no donation
code and no Thundermail sign-in, and doesn't merge from upstream.

### Where bindings go

- `app-composition` (Kotlin Multiplatform): binds `core`/`feature` contracts to implementations with no Android or
  legacy dependencies.
- `app-common` (Android): includes `app-composition` and the legacy modules, and holds Android bindings and the
  **legacy bridges**.
- `app-thunderbird`: anything specific to the app itself.

New `feature:*` and `core:*` modules must not depend on `legacy:*`, `mail:*` or `backend:*`. Some existing modules do
(e.g. `feature:launcher`, `feature:widget:message-list`); don't copy that. When a feature needs legacy behavior, declare
an interface in the feature and implement it in `app-common` by delegating to legacy code. Example:
`DefaultAccountProfileLocalDataSource`. See `docs/architecture/legacy-module-integration.md`.

Many modules predate the `:api`/`:internal` split and are still named `:impl` or have no split; ADR-0009 describes the
target.

### Mail pipeline (still legacy)

- `MessagingController` (`legacy:core`) orchestrates sync, sending and message operations. Remote changes are queued as
  pending commands.
- `BackendManager` creates and caches a `Backend` (`backend:api`) per account from a map of `BackendFactory` instances:
  `imap` and `pop3`, plus development backends supplied by the apps.
- `backend:*` implements sync on top of the wire protocols in `mail:protocols:*`.
- Mail is stored in one SQLite database per account. `docs/architecture/database.md` describes a *proposed* global
  database, not the current state.

### UI

New UI is Compose with MVI. A `FooContract` declares `State`, `Event`, `Effect` and `ViewModel`; view models extend
`BaseViewModel` (`core:ui:contract`) or `BaseStateMachineViewModel` (`core:ui:compose:common`). A `FooScreen` takes the
view model and handles effects, and delegates to a stateless `FooContent`. Older screens in `legacy:ui:*` use Views and
Fragments.

The design system, **Bolt**, lives in the included build `components/` (`components/ui/bolt`), which must not depend on
app, `feature` or `core` modules. Local sources replace the published artifact by default; pass
`-Ptb.components.local=false` to test against the release.

### Build logic

Shared Gradle configuration lives in the included build `build-plugin/`. Modules apply its convention plugins through
`ThunderbirdPlugins`, which already add common dependencies such as Koin and test libraries.

## Conventions enforced by Konsist

- Koin modules are named `*DiModule`, one per file, with the file named after the module.
- Implementations are named `<Prefix><InterfaceName>` (`Default`, `Android`, `Fake`, `InMemory`, ...), never `*Impl`,
  and interfaces have no `I` prefix (ADR-0004).
- Only screens take a view model, and screens and view models belong in a `ui` package.
- Mockito is allowed only in `*DiModuleTest.kt`, and only assertk assertions are allowed.

Existing violations are listed in baselines such as `MviBaseline.kt`. Stale entries fail the check, so remove an entry
when you fix, move or delete its code.

## Changes that touch several places

- **Feature flags**: add the flag to `config/featureflag/thunderbird_mobile_featureflag.catalog.json` and update the
  catalog's `version`. `GeneratedFeatureFlagKey` is generated from it; check flags through an injected
  `FeatureFlagProvider`. See `docs/architecture/feature-flags.md`.
- **Mail database schema**: bump `DB_VERSION` and update the create statements in `StoreSchemaDefinition.java`, then add
  and register a `MigrationToXX`. Follow `docs/developer/db-migration-checklist.md`.
- **Settings**: adding or restructuring exported settings requires incrementing `Settings.VERSION` in `legacy:core`. See
  `docs/architecture/settings.md` and `docs/developer/preference-migration-guide.md`.
- **Strings**: edit only the English source (`values/strings.xml`). There is no translation service anymore, so
  only touch `values-*` to move or remove existing translations.

## Commits

Use Conventional Commit subjects with descriptions of at most 70 characters, and no `Co-authored-by:` trailers.
