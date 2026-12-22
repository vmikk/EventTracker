# EventTracker

A fast "did it happen today?" tracker for Android. Define various event types (🏋️ Workout, 📚 Study, ...), mark each day as *happened* / *didn't happen* / unset, and see a month calendar and stats. Event propertis (e.g., number of kilometers run, pages read, etc.) and custom (unique per day) events are also possible. Data is backed up to Google Drive (app data folder) and can be exported for subsequent analysis.

<p align="center">
  <img src="docs/demo.webp" width="300" alt="EventTracker demo: logging a day, then the yearly stats of one habit">
</p>

Full demo video:
https://github.com/user-attachments/assets/6c9317b8-9add-410c-b40b-a8ab294241c8


## To build the app yourself

Requirements: Android SDK (compileSdk 37.2 is downloaded automatically by AGP if licences are accepted). Gradle runs on the JDK set in `gradle/gradle-daemon-jvm.properties` (provisioned via the Foojay toolchain resolver); sources target Java 17.

```bash
./gradlew assembleDebug                 # build debug APK
./gradlew installDebug                  # install on a connected device/emulator (app id dev.vmikk.eventtracker)
./gradlew testDebugUnitTest             # JVM unit tests (incl. Robolectric Room tests)
./gradlew lintDebug ktlintCheck         # Android Lint + ktlint
./gradlew ktlintFormat                  # auto-fix formatting
```

CI-equivalent check (must pass before every commit):

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug ktlintCheck
```

### Project layout

```
app/src/main/java/dev/vmikk/eventtracker
├── data/     db/ (Room entities, DAOs, AppDatabase), repo/, prefs/ (DataStore), backup/
├── domain/   model/ (pure Kotlin), usecase/, repository/ (interfaces)
├── di/       Hilt modules
├── ui/       theme/, navigation/, components/, calendar/, day/, stats/, types/, settings/, onboarding/
├── widget/   Glance widgets
└── work/     WorkManager workers
```

Rules: `domain` has no Android imports; UI never touches DAOs; entity ↔ domain mapping lives in `data`;
screens expose one `StateFlow<UiState>` from a ViewModel and never reload manually; all user-visible strings in
`strings.xml`.
