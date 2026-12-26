# Testeloper SDK

English | [Turkish](README.tr.md)

Testeloper is a service where Android developers have their app tried by testers in a Google Play closed test. This SDK measures
how those testers use the app. Pure Java, Android 5+, one dependency (Google's Play in-app updates library).
Works in any Android app: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI.

**AI coding assistants:** to add this SDK to an app, follow [INSTALL_WITH_AI.md](INSTALL_WITH_AI.md).

## Install

Add it before you register your app on Testeloper, and remove it before you go to production:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.5.0") }
```

That's all: no key, no code. The SDK starts by itself. Pairing needs a Testeloper test of your app: a tester who takes part in
it links the install to the test from the Testeloper tester app. Until then the SDK records nothing about use; it only tells
Testeloper, once per app version, that the build opens, or, if the app crashes before its first screen, what the crash was
(exception type, message, stack trace). Such a build can never be paired, so nobody would hear about it otherwise. Use counts
from the moment of pairing: a session already running then starts over, and what came before it is never sent. Update Play
Console's **Data safety** form and your privacy policy before uploading: [DATA_SAFETY.md](DATA_SAFETY.md).

## What is recorded

On a paired install, at the basic level: session start and end times, time in front, the number of different screens and the
number of touches (no position is read, neither where on the screen nor on what), crashes and reported errors with the phone's
memory state, why Android closed the app (Android 11 and later), install and update times, the app and SDK versions, and the
answer of the [Play update check](#play-update-check). Touches in dialogs and in NativeActivity games are not counted.

Testeloper refuses a build with an outdated SDK before a test is bought, and the SDK logs `sdk_outdated` (logcat tag
`Testeloper`). Update the version in the dependency line.

## Detailed stats (optional)

Off unless your manifest turns it on, inside `<application>`:

```xml
<meta-data android:name="com.yelora.testeloper.DETAILED_STATS" android:value="true" />
```

It adds the pages in visit order with their time, and how many times the buttons you name were pressed. Activities are pages by
themselves; inside one activity (Compose, fragments, Flutter, React Native, Unity) name them yourself:

```java
Testeloper.screen("menu");
Testeloper.tap("play");
```

For buttons, the recommended way is one shared button class or component that calls `tap` itself; each button then only gets a
name. Copy-paste code for Android Views, Compose, Flutter, React Native and Unity: [SHARED_BUTTON.md](SHARED_BUTTON.md).
Calling `tap` in a single button's click code works too. The SDK does not detect presses by itself;
[here is why](SHARED_BUTTON.md#why-the-sdk-does-not-detect-presses-by-itself).

Names are 1 to 40 characters (letters, digits, space, `_ . - /`); other names are ignored. At most 60 pages and 60 buttons are
kept per session. Use fixed names, never ids, e-mail addresses, names or typed text. Never collected: text on the screen, typed
text, screenshots, screen recordings, touch positions.

## Play update check

On a paired install the SDK asks Google Play whether a newer build of your app is offered to that phone.
It asks each time the app starts. While the app keeps running, a later open asks again if the last answer is more than an hour old
or if Play gave no usable answer. It sends Testeloper the answer (offered or not, and the offered version code) and the
time the app was last updated. It never shows anything and never starts an update. Without the Play Store it stays silent.

- It uses `com.google.android.play:app-update:2.1.0`, which your build downloads by itself, along with the Google Play services
  and AndroidX libraries it needs. Your project needs `android.useAndroidX=true` in `gradle.properties` (the default in new projects).
- If your project still uses the old single library `com.google.android.play:core`, replace it with Google's separate libraries
  ([migration guide](https://developer.android.com/guide/playcore#playcore-migration)). With both, the build stops with "Duplicate class".
- That library is covered by the [Play Core SDK Terms of Service](https://developer.android.com/guide/playcore#license), not by this
  repository's license.
- Google lists the data it handles for this check in the [Play Core data safety table](https://developer.android.com/guide/playcore/in-app-updates):
  device metadata, application version, and the list of installed modules and asset packs. Take it into account in your Data safety form.

## API

```java
Testeloper.isPaired();
Testeloper.reportError(type, message, stackTrace);        // an error the app handled: not a crash
Testeloper.reportError(type, message, stackTrace, fatal); // fatal = true: the app died of it (counted as a crash)
Testeloper.screen(name);                                  // detailed stats: the page the user is on
Testeloper.tap(name);                                     // detailed stats: a button press
```

The SDK records uncaught Java exceptions itself, as crashes. In runtimes Java does not see, call `reportError` with
`fatal = true` from the handler for uncaught errors, and with `false` (or the 3-parameter form) for errors you caught:

- **Flutter:** `fatal = true` from `FlutterError.onError` and `PlatformDispatcher.instance.onError`.
- **React Native:** the `isFatal` value from `ErrorUtils.setGlobalHandler`.
- **Unity:** `true` for `LogType.Exception` (uncaught) in `Application.logMessageReceived`.

In the developer's report and in the drafts for the production access form, only errors with `fatal = true` count as crashes;
the others appear separately as error reports.

Each crash and error report also carries the state at that moment (a field that cannot be read is not sent):

- `lowMemory`: whether the system was low on memory (`ActivityManager.MemoryInfo.lowMemory`)
- `availableMemoryMb`: memory available on the device, in MB
- `foreground`: whether the app was in front
- `msSinceStart`: milliseconds since the SDK started in this process (not affected by the phone's clock)

## License

Apache-2.0
