# Spellbook for Android (Kotlin + Jetpack Compose)

The native app: characters, the creator, level-up, the sheet (Stats, Battle, Effects, Abilities, Spells, Items), homebrew and
the import from D&D Beyond. What was added when is in [docs/HANDOVER.md](../docs/HANDOVER.md).

## Modules
| Folder | What | Needs |
| --- | --- | --- |
| `core/` | Plain Kotlin, no Android: rules model, `RulesLoader` (port of the Java one), character schema v2, all game logic, file and backend stores. | JDK 17+ |
| `web-core/` | The same files as `core/` compiled to JavaScript for `pwa/`, with a facade that takes and gives plain JSON (`Web*.kt`). `PlatformJs.kt` replaces the parts that need Java. | JDK 17+, Node |
| `app/` | Compose UI, one Activity, `AppViewModel` holds the state . | Android SDK |

Game logic lives only in `core` and has tests (`core/src/test`). `:web-core:jsNodeTest` runs those tests as JavaScript.

## Build and run
- Tests (no SDK needed): `cd android` then `.\gradlew :core:test`
- Android SDK: `android\tools\install-sdk.ps1` installs the command-line tools, platform 35 and build-tools into
  `%LOCALAPPDATA%\Android\Sdk` (where Android Studio looks too) and writes `local.properties`. Or just install Android Studio.
- App: open the `android/` folder in Android Studio and run `app`, or `.\gradlew :app:assembleDebug`
  (APK in `app/build/outputs/apk/debug/`). Without an SDK, `settings.gradle.kts` skips the app module.
- Install on your phone: enable USB debugging, plug it in, then `.\gradlew :app:installDebug`.

## Storage (the "Storage" button on the character list)
- **On this phone** (default): characters are JSON files in the app's private storage (same format as
  `backend/data/characters`). Rules are bundled into the APK at build time from `rules/`. Works offline.
- **Backend server**: rules and characters come from the Spring Boot backend, like the PWA. Emulator:
  `http://10.0.2.2:8080`. Phone: `http://<PC Wi-Fi IP>:8080`, on the same network (allow Java through the Windows firewall).
  Characters are not copied between the two modes.

## Licensing
`rulesPacks` in `gradle.properties` picks the bundled packs (default `srd,expanded`, like the backend). An APK with
`expanded` contains private content: keep it on your own phone. Set `rulesPacks=srd` for any APK you share.

## Known differences from the web version
- Only Android has the import from D&D Beyond and the storage choice.
- The web version rolls dice in a corner of the screen and shows the numbers next to the tabs on a wide screen.
