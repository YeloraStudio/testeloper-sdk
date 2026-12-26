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
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.6.0") }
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

The SDK also keeps the last 40 steps, at most 6 KB, on the phone. They are sent only together with a crash, an error or a bug
report, never on their own, and start at the moment of pairing. After a restart, steps from the last 30 minutes are kept, so a
report made after reopening the app still shows what came before the crash.

- Without `DETAILED_STATS`: the app started, came to the front or went to the background; the class names of the activities
  opened; the number of touches between two steps; low memory; earlier crashes and handled errors (type only). If your app
  itself has the `ACCESS_NETWORK_STATE` permission, also the connection lost for 2 seconds or more and back (Android 7 and
  later). The SDK does not add that permission.
- Only with `DETAILED_STATS`: the pages and the button presses you name.

Flutter, React Native, Unity and other apps with a single activity should turn on `DETAILED_STATS` and name their pages:
otherwise the steps name only that one activity.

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
kept per session. Use fixed names, never ids, e-mail addresses, names or typed text. Never collected: text on the screen, text
typed into your app, screen recordings, touch positions. A screenshot is sent only when a tester attaches it to a
[bug report](#bug-reports-from-testers-optional).

## Bug reports from testers (optional)

Testers can report a bug to you from inside your app. A small screen opens over it, where they write what went wrong. The report
reaches you with the app version, the phone's memory state and the [last steps](#what-is-recorded). A picture of the app's screen
is attached only when the tester ticks the box for it. Works on paired installs only.

There are two ways to open the screen; use either or both.

**Shaking the phone.** Off by default. Turn it on in your manifest, inside `<application>`:

```xml
<meta-data android:name="com.yelora.testeloper.SHAKE_TO_REPORT" android:value="true" />
```

When it is on, the Testeloper app tells the testers of that build that they can shake the phone. The accelerometer runs only
while your app is in front on a paired install; with the switch off it is never used.

**A button in your app.** `Testeloper.reportBug()` opens the same screen, whether the switch is on or not.

Kotlin:

```kotlin
import com.yelora.testeloper.sdk.Testeloper

reportButton.setOnClickListener { Testeloper.reportBug() }
```

Java:

```java
import com.yelora.testeloper.sdk.Testeloper;

reportButton.setOnClickListener(v -> Testeloper.reportBug());
```

Flutter, in `configureFlutterEngine` of `MainActivity`, and in Dart:

```kotlin
MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "testeloper_report").setMethodCallHandler { _, result ->
    Testeloper.reportBug()
    result.success(null)
}
```

```dart
TextButton(
  onPressed: () => const MethodChannel('testeloper_report').invokeMethod<void>('reportBug'),
  child: const Text('Report a bug'),
)
```

React Native, in a native module named `Testeloper` ([how to add one](INSTALL_WITH_AI.md#react-native)), and in JavaScript:

```kotlin
@ReactMethod
fun reportBug() {
    Testeloper.reportBug()
}
```

```jsx
<Button title="Report a bug" onPress={() => NativeModules.Testeloper?.reportBug()} />
```

Unity, as the click handler of a button:

```csharp
public void OnReportBug()
{
#if UNITY_ANDROID && !UNITY_EDITOR
    using (var sdk = new AndroidJavaClass("com.yelora.testeloper.sdk.Testeloper")) sdk.CallStatic("reportBug");
#endif
}
```

**Games that use shaking or tilting:** leave the switch off and call `reportBug()` from a menu.

- The screen is in the language of the Testeloper app (Turkish or English). Until that is known it follows the phone's language,
  and is English on phones in any other language.
- The picture is taken when the screen opens. Windows with `FLAG_SECURE` and secure surfaces are never in it. A dialog of your app
  is a separate window, so it is missing from the picture too.
- Without a connection the report waits on the phone, at most 5 of them. The picture is a JPEG of at most 150 KB.
- The SDK never makes screen recordings and needs no new permission.
- Before you use this, add the answers in [DATA_SAFETY.md](DATA_SAFETY.md#bug-reports-from-testers) to your Data safety form.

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
Testeloper.reportBug();                                   // opens the bug report screen
```

The SDK records uncaught Java exceptions itself, as crashes. In runtimes Java does not see, call `reportError` with
`fatal = true` from the handler for uncaught errors, and with `false` (or the 3-parameter form) for errors you caught:

- **Flutter:** `fatal = true` from `FlutterError.onError` and `PlatformDispatcher.instance.onError`.
- **React Native:** the `isFatal` value from `ErrorUtils.setGlobalHandler`.
- **Unity:** `true` for `LogType.Exception` (uncaught) in `Application.logMessageReceived`.

In the developer's report and in the drafts for the production access form, only errors with `fatal = true` count as crashes;
the others appear separately as error reports. A call with `fatal = true` waits up to 300 ms until the error is saved, because
the runtime may end the process right after it.

Each crash and error report also carries the [last steps](#what-is-recorded) and the state at that moment (a field that cannot
be read is not sent):

- `lowMemory`: whether the system was low on memory (`ActivityManager.MemoryInfo.lowMemory`)
- `availableMemoryMb`: memory available on the device, in MB
- `foreground`: whether the app was in front
- `msSinceStart`: milliseconds since the SDK started in this process (not affected by the phone's clock)
- `versionCode`, `versionName`: the app version it happened in
- `thread`: the name of the thread; for `reportError`, the one that called it
- `page`: the page in front, only with `DETAILED_STATS`

A stack trace longer than 16,000 characters is shortened in the middle, so its last cause stays.

## License

Apache-2.0
