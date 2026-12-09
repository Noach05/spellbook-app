# Spellbook for Android (Kotlin + Jetpack Compose)

The native app. It covers the same features as the PWA at v0.8: character list and delete, the creator (level 1 or 3,
standard array, 4d6 rolls or your own rolls, background bonuses), the level-up stepper (HP, race feat, skills, feat,
expertise, subclass, savant grant, spells), and the sheet. The sheet has four tabs: Stats (AC/HP/initiative, HP
buttons, long rest, saves, skills), Abilities (with Arcane Recovery), Spells (slots, cast, prepare, copy from a scroll)
and Items (currency and inventory).

## Modules
| Folder | What | Needs |
| --- | --- | --- |
| `core/` | Plain Kotlin, no Android: rules model, `RulesLoader` (port of the Java one), character schema v2, all game logic, file and backend stores. | JDK 17+ |
| `app/` | Compose UI, one Activity, `AppViewModel` holds the state (like the PWA's `App` component). | Android SDK |

Game logic lives only in `core` and has tests (`core/src/test`). `CurrencyTest` is a one-to-one port of
`frontend/src/logic.test.js`; keep the two in step. `SheetTest` checks a golden character saved by the PWA
(`core/src/test/resources/golden/`) and expects the same numbers the PWA shows.

## Build and run
- Tests (no SDK needed): `cd android` then `.\gradlew :core:test`
- Android SDK: `android\tools\install-sdk.ps1` installs the command-line tools, platform 35 and build-tools into
  `%LOCALAPPDATA%\Android\Sdk` (where Android Studio looks too) and writes `local.properties`. Or just install Android Studio.
- App: open the `android/` folder in Android Studio and run `app`, or `.\gradlew :app:assembleDebug`
  (APK in `app/build/outputs/apk/debug/`). Without an SDK, `settings.gradle.kts` skips the app module.
- Install on your phone: enable USB debugging, plug it in, then `.\gradlew :app:installDebug`.

## Storage (the "Storage" button on the character list)
- **On this phone** (default): characters are JSON files in the app's private storage (same format as
  `backend/data/characters`). Rules are bundled into the APK at build time from `backend/rules`. Works offline.
- **Backend server**: rules and characters come from the Spring Boot backend, like the PWA. Emulator:
  `http://10.0.2.2:8080`. Phone: `http://<PC Wi-Fi IP>:8080`, on the same network (allow Java through the Windows firewall).
  Characters are not copied between the two modes.

## Licensing
`rulesPacks` in `gradle.properties` picks the bundled packs (default `srd,expanded`, like the backend). An APK with
`expanded` contains private content: keep it on your own phone. Set `rulesPacks=srd` for any APK you share.

## Known differences from the PWA
- Android has the 1-20 mechanics the PWA lacks: Spell Mastery / Signature Spells picks and free casts, Portent dice, Expert Divination slot refund, short-rest Use buttons, Short rest button.
- Fonts: headings use the system condensed font (Roboto Condensed on most phones); Poppins is not bundled yet.
- The header shows the subclass name (Evoker) instead of its id.
- The level-up draft clears dependent picks when you change an earlier one (for example Skilled skills when you change
  the race feat). The PWA keeps them.
- Characters list is sorted by name.
