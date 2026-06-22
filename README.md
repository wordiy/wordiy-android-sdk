# Wordiy Android SDK

Over-the-air (OTA) translations for Android — the native Android counterpart to the Wordiy iOS SDK.

## Modules
- **`:wordiy-core`** — UI-agnostic engine: config, OTA pipeline (check → download → extract → atomic install), file cache + in-memory map, ICU formatting, key-first `t()`. *(built first)*
- **`:wordiy-views`** — Android Views/XML adapter: `Resources` override + `LayoutInflater.Factory2` + `retranslate()`. *(built second)*
- **`:demo`** — sample app exercising the SDK against the staging API.
- **`:wordiy-compose`** — Jetpack Compose adapter. *(post-v1; not yet included)*

## Status
Phase 0 scaffold. See the design + build plan in the research repo:
`docs/wordiy/` → `ARCHITECTURE.md`, `PUBLIC_API.md`, `CORE_INTERNALS.md`, `VIEWS_ADAPTER.md`, `COMPOSE_ADAPTER.md`, `IMPLEMENTATION_PLAN.md`.

## Build
- Requires the Android SDK and JDK 17. `minSdk 21`, `compileSdk 35`.
- Open in Android Studio (first sync generates the Gradle wrapper), or run `gradle wrapper` once then:
  ```
  ./gradlew assemble        # build all modules
  ./gradlew test            # unit tests
  ./gradlew apiDump         # update public-API baselines after intentional API changes
  ./gradlew apiCheck        # verify public ABI (CI)
  ```

## Dependencies (genuine third-party, runtime)
OkHttp · kotlinx-coroutines · i18n4k. Everything else is platform or first-party. No Realm/Room, Retrofit, Gson, ViewPump, or compiler plugin.

License: TBD.
