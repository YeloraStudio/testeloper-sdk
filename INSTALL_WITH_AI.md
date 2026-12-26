# Installing the Testeloper SDK: instructions for a coding assistant

You were given a link to this repository and asked to add the SDK to an Android app. Follow this file from top to bottom.
Every choice below has a default, so you can finish without asking anything. Where it says "stop and report", end your work
and tell the developer what you found.

Testeloper is a service where Android developers have their app tried by testers in a Google Play closed test. The SDK measures
how those testers use the app. [README.md](README.md) describes what it records.

## 1. Rules

- Add the SDK only to the build that goes to the closed-test track. It is removed before production (section 9).
  Default: a plain `implementation` dependency in the working copy the closed-test build is made from. If the project already
  has a product flavor used only for closed testing and you add no code, use `<flavor>Implementation` instead.
- Use the version written in [README.md](README.md) (currently `0.6.0`).
- Detailed stats stay OFF unless the developer asked for page or button statistics. If they asked for pages only, add no
  `tap` calls.
- Bug reports from testers (section 6) stay OFF unless the developer said yes to them.
- Never publish, upload or push. Commit only if the developer asked for commits.
- Do not change signing, `applicationId`, `minSdk`, the version code or unrelated files.
- The SDK needs `minSdk` 21 or higher. If the app's is lower, stop and report it.
- If the project depends on the old `com.google.android.play:core` library, stop and report it: together with the SDK the
  build fails with "Duplicate class"
  ([migration guide](https://developer.android.com/guide/playcore#playcore-migration)).

## 2. Detect the project

Check in this order and take the first match:

| Found in the project root | Project type | Android build folder |
|---|---|---|
| `pubspec.yaml` with a Flutter dependency | Flutter | `android/` |
| `package.json` with `react-native` | React Native | `android/` |
| `Assets/` and `ProjectSettings/` | Unity | see section 3, Unity |
| `*.csproj` with an `-android` target framework | .NET MAUI | see section 3, other tools |
| none of the above | native Android | project root |

A React Native project without an `android/` folder (Expo managed): stop and report it.

Then, in the Android build folder:

- **Script language:** files ending in `.gradle.kts` are Kotlin DSL, files ending in `.gradle` are Groovy. Edit each file in
  its own language.
- **Where repositories are declared:** a `dependencyResolutionManagement { repositories { ... } }` block in
  `settings.gradle(.kts)`. If there is none, the `allprojects { repositories { ... } }` block in the root
  `build.gradle(.kts)`. If there is neither, add the `allprojects` block to the root `build.gradle(.kts)`.
  The `repositories` blocks under `pluginManagement` and `buildscript` are not the right ones.
- **App module:** the one that applies `com.android.application` (usually `app/`).
- **minSdk:** `minSdk` or `minSdkVersion` in the app module. Flutter: `flutter.minSdkVersion` is 21 or higher on current
  Flutter. React Native: `minSdkVersion` in the root `build.gradle`. Unity: `AndroidMinSdkVersion` in
  `ProjectSettings/ProjectSettings.asset`. .NET MAUI: `SupportedOSPlatformVersion` for Android.

## 3. Add the repository and the dependency

Add the JitPack line to the existing block and leave the other entries as they are.

Kotlin DSL, `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Kotlin DSL, root `build.gradle.kts` (only when settings do not declare repositories):

```kotlin
allprojects {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Kotlin DSL, `app/build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.YeloraStudio:testeloper-sdk:0.6.0")
}
```

Groovy, `settings.gradle`:

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = 'https://jitpack.io' }
    }
}
```

Groovy, root `build.gradle` (only when settings do not declare repositories):

```groovy
allprojects {
    repositories {
        google()
        mavenCentral()
        maven { url = 'https://jitpack.io' }
    }
}
```

Groovy, `app/build.gradle`:

```groovy
dependencies {
    implementation 'com.github.YeloraStudio:testeloper-sdk:0.6.0'
}
```

A Flutter app module may have no `dependencies` block: add one at the end of the file.

**AndroidX.** `gradle.properties` must contain `android.useAndroidX=true`; add the line if it is missing. If it is missing and
the project still uses `com.android.support` libraries, stop and report it.

No key and no initialization code are needed. The SDK starts by itself.

### Unity

The Gradle files are generated from templates in `Assets/Plugins/Android/`. A template is enabled when its file exists there
(Project Settings, Player, Publishing Settings shows the same switches). Enable these, keeping any that already exist:

- Custom Main Gradle Template: `mainTemplate.gradle`
- Custom Gradle Settings Template: `settingsTemplate.gradle` (Unity 2022.2 and later)
- Custom Gradle Properties Template: `gradleTemplate.properties`

For a missing file, copy Unity's own template of the same name from the editor installation
(`<editor>/Data/PlaybackEngines/AndroidPlayer/Tools/GradleTemplates/`). If you cannot find it, stop and report which switch
the developer has to turn on. Never write a template from scratch.

`mainTemplate.gradle`, inside `dependencies`:

```groovy
    implementation 'com.github.YeloraStudio:testeloper-sdk:0.6.0'
```

`settingsTemplate.gradle`, inside `dependencyResolutionManagement { repositories { ... } }`:

```groovy
        maven { url = 'https://jitpack.io' }
```

`gradleTemplate.properties`:

```properties
android.useAndroidX=true
```

On a Unity version without the settings template, enable Custom Base Gradle Template (`baseProjectTemplate.gradle`) and add
the `maven` line inside `allprojects { repositories { ... } }` there.

### .NET MAUI and other tools

The SDK is an ordinary Android library. Add its AAR to the Android build together with its Maven dependencies (the SDK's POM
lists `com.google.android.play:app-update:2.1.0`, which brings Google Play services and AndroidX libraries). The files are at
`https://jitpack.io/com/github/YeloraStudio/testeloper-sdk/0.6.0/`. Use the tool's own way of adding a Maven library. The
calls in sections 4, 5 and 6 are the static Java methods of `com.yelora.testeloper.sdk.Testeloper`:

```java
Testeloper.reportError(String type, String message, String stackTrace, boolean fatal);
Testeloper.screen(String name);
Testeloper.tap(String name);
Testeloper.reportBug();
```

If the tool cannot add a Maven library with its dependencies, stop and report it.

## 4. Error reporting for runtimes Java does not see

The SDK records uncaught Java and Kotlin exceptions by itself, so native Android apps skip this section. Flutter, React Native
and Unity add the code below, at both levels. Keep every handler the app already has. Each snippet reports a distinct error
once per run, so an error that repeats on every frame is not sent again and again.

### Flutter

New file `android/app/src/main/kotlin/<package path>/TesteloperChannel.kt`, next to `MainActivity`. Replace `com.example.app`
with the package of `MainActivity`. It also carries the calls of section 5, so it stays the same at both levels.

```kotlin
package com.example.app

import com.yelora.testeloper.sdk.Testeloper
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

object TesteloperChannel {
    fun register(engine: FlutterEngine) {
        MethodChannel(engine.dartExecutor.binaryMessenger, "testeloper").setMethodCallHandler { call, result ->
            when (call.method) {
                "reportError" -> Testeloper.reportError(
                    call.argument<String>("type"),
                    call.argument<String>("message"),
                    call.argument<String>("stackTrace"),
                    true,
                )
                "screen" -> Testeloper.screen(call.argument<String>("name"))
                "tap" -> Testeloper.tap(call.argument<String>("name"))
                else -> return@setMethodCallHandler result.notImplemented()
            }
            result.success(null)
        }
    }
}
```

In `MainActivity`, call it from `configureFlutterEngine` (add the override if there is none):

```kotlin
package com.example.app

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        TesteloperChannel.register(flutterEngine)
    }
}
```

If the project has only Java sources, write the same class in Java.

New file `lib/testeloper.dart`:

```dart
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

const MethodChannel _channel = MethodChannel('testeloper');
final Set<String> _reported = <String>{};

void _call(String method, Map<String, Object?> arguments) {
  // A failed call must not become an uncaught error of its own.
  _channel.invokeMethod<void>(method, arguments).catchError((Object _) {});
}

void testeloperReport(Object error, StackTrace? stack) {
  final type = error.runtimeType.toString();
  final message = error.toString();
  if (!_reported.add('$type $message')) return;
  _call('reportError', {'type': type, 'message': message, 'stackTrace': stack?.toString()});
}

/// Call once, after the app has set its own error handlers.
void testeloperInit() {
  final previousFlutter = FlutterError.onError;
  FlutterError.onError = (FlutterErrorDetails details) {
    testeloperReport(details.exception, details.stack);
    previousFlutter?.call(details);
  };
  final previousPlatform = PlatformDispatcher.instance.onError;
  PlatformDispatcher.instance.onError = (Object error, StackTrace stack) {
    testeloperReport(error, stack);
    return previousPlatform?.call(error, stack) ?? false;
  };
}
```

In `main()`, after `WidgetsFlutterBinding.ensureInitialized()` (add it if missing) and after any other error handler setup
(Crashlytics, Sentry), before `runApp`:

```dart
testeloperInit();
```

If the app uses `runZonedGuarded`, also call `testeloperReport(error, stack)` in its error callback.

### React Native

New file `TesteloperModule.kt` next to `MainApplication`. Replace `com.example.app` with the package of `MainApplication`.

```kotlin
package com.example.app

import com.facebook.react.ReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.uimanager.ViewManager
import com.yelora.testeloper.sdk.Testeloper

class TesteloperModule(context: ReactApplicationContext) : ReactContextBaseJavaModule(context) {
    override fun getName() = "Testeloper"

    @ReactMethod
    fun reportError(type: String?, message: String?, stackTrace: String?, fatal: Boolean) {
        Testeloper.reportError(type, message, stackTrace, fatal)
    }

    @ReactMethod
    fun screen(name: String?) {
        Testeloper.screen(name)
    }

    @ReactMethod
    fun tap(name: String?) {
        Testeloper.tap(name)
    }
}

class TesteloperPackage : ReactPackage {
    override fun createNativeModules(reactContext: ReactApplicationContext): List<NativeModule> =
        listOf(TesteloperModule(reactContext))

    override fun createViewManagers(reactContext: ReactApplicationContext): List<ViewManager<*, *>> = emptyList()
}
```

Register the package in `MainApplication`, where the package list is built. Kotlin:

```kotlin
PackageList(this).packages.apply {
    add(TesteloperPackage())
}
```

Java:

```java
packages.add(new TesteloperPackage());
```

New file `testeloper.js` (or `.ts`, matching the project):

```js
import {NativeModules} from 'react-native';

const native = NativeModules.Testeloper;
const reported = new Set();

export function initTesteloper() {
  const previous = ErrorUtils.getGlobalHandler();
  ErrorUtils.setGlobalHandler((error, isFatal) => {
    const type = String(error?.name ?? 'Error');
    const message = String(error?.message ?? error);
    if (!reported.has(`${type} ${message}`)) {
      reported.add(`${type} ${message}`);
      native?.reportError(type, message, String(error?.stack ?? ''), !!isFatal);
    }
    previous?.(error, isFatal);
  });
}

export function screen(name) {
  if (name) native?.screen(clean(name));
}

export function tap(name) {
  native?.tap(name);
}

// Route names may hold characters the SDK does not accept, such as [ ] : ( ).
function clean(name) {
  return String(name).replace(/[^\p{L}\p{N} _.\/-]/gu, '_').slice(0, 40);
}
```

Call `initTesteloper()` once in `index.js`, after the app's own error handler setup.

### Unity

New file `Assets/Scripts/TesteloperBridge.cs` (any folder that is not an `Editor` folder). It also carries the calls of
section 5.

```csharp
using System.Collections.Generic;
using UnityEngine;

public static class TesteloperBridge
{
    private static readonly HashSet<string> Reported = new HashSet<string>();

    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.BeforeSceneLoad)]
    private static void Init()
    {
        // An event: handlers the game already has keep working.
        Application.logMessageReceived += OnLog;
    }

    private static void OnLog(string condition, string stackTrace, LogType type)
    {
        if (type != LogType.Exception || !Reported.Add(condition)) return;
        int colon = condition.IndexOf(':');
        string name = colon > 0 ? condition.Substring(0, colon) : "Exception";
        Call("reportError", name, condition, stackTrace ?? "", true);
    }

    public static void Page(string name)
    {
        Call("screen", name);
    }

    public static void Tap(string name)
    {
        Call("tap", name);
    }

    private static void Call(string method, params object[] args)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        using (var sdk = new AndroidJavaClass("com.yelora.testeloper.sdk.Testeloper"))
        {
            sdk.CallStatic(method, args);
        }
#endif
    }
}
```

## 5. Optional: detailed level (pages and buttons)

Skip this section unless the developer asked for page or button statistics.

Add this line inside `<application>` of the app module's `src/main/AndroidManifest.xml`:

```xml
<meta-data android:name="com.yelora.testeloper.DETAILED_STATS" android:value="true" />
```

Unity: the file is `Assets/Plugins/Android/AndroidManifest.xml`. If it is missing, enable Custom Main Manifest by copying
Unity's default manifest from the editor installation; if you cannot find it, stop and report that the developer has to turn
that switch on.

**Naming rules**

- 1 to 40 characters: letters of any language, digits, space, underscore, dot, hyphen, slash. The SDK ignores any other name,
  including route patterns with `{`, `}` or `:`.
- Fixed names that you write, such as `menu`, `checkout`, `buy`. Never put ids, e-mail addresses, names or typed text in a
  name. Use the route pattern, never the filled-in arguments.
- At most 60 pages and 60 buttons are kept per session.
- Name each page after what the user does there (`checkout`, not `screen3`): these names are the steps shown with an error.
- Default choice: every page the user can reach. Buttons: every button that uses the shared button below, the main ones first
  if there are more than 60; with one-off calls, up to three main buttons per page.

Keep all calls in one file of the app (`TesteloperStats.java` for native activities, `TesteloperStats.kt` for Compose,
`lib/testeloper.dart`, `testeloper.js`, `TesteloperBridge.cs`); the rest of the app calls that file, so removal is easy.

**Buttons: one shared button**

Report presses from one shared button instead of from every click handler. The code for each framework is in
[SHARED_BUTTON.md](SHARED_BUTTON.md). First add the helper file and the page tracking for the framework below, then:

1. Search the app for a button class or component of its own that many screens use (names such as `AppButton`,
   `PrimaryButton`, `CustomButton`; in Unity also a button prefab).
2. If there is one, use it: add an optional `statName` parameter and the reporting line to it, and pass a name where it is used.
   Do not create a second one. If there are several (primary, icon, text), do the same in each, or in the one they all build on;
   a press must be reported once.
3. If there is none, create `AppButton` from [SHARED_BUTTON.md](SHARED_BUTTON.md), based on the button the app uses now.
4. Ask the developer before replacing the app's existing buttons with it, and say how many buttons in how many files would
   change. Without an answer, replace nothing: skip step 3, use one-off `tap` calls for the main buttons and mention the shared
   button in your report.
5. Write every name yourself, as fixed text in the code. Never take it from the label, a translated string, typed text or
   content. Remove a `tap` call from the click code of a button that now has a `statName`.

The one-off calls named below are the alternative, for single buttons and other controls.

### Native activities

Activities are recorded as pages automatically, named after the class without a trailing `Activity`. No code is needed for
pages. For buttons and for fragments, add one file, `TesteloperStats.java` (replace the package):

```java
package com.example.app;

import com.yelora.testeloper.sdk.Testeloper;

public final class TesteloperStats {
    private TesteloperStats() {
    }

    /** A page inside an activity, for example a fragment. Call it from onResume(). */
    public static void screen(String name) {
        Testeloper.screen(name);
    }

    public static void tap(String name) {
        Testeloper.tap(name);
    }
}
```

Buttons: [shared button](SHARED_BUTTON.md#android-views). One-off, in a click listener: `TesteloperStats.tap("buy");`

### Jetpack Compose

New file `TesteloperStats.kt` (replace the package):

```kotlin
package com.example.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.NavController
import com.yelora.testeloper.sdk.Testeloper

@Composable
fun TesteloperPages(navController: NavController) {
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            destination.route?.let { Testeloper.screen(pageName(it)) }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
}

fun testeloperTap(name: String) = Testeloper.tap(name)

/** "shop/product/{id}?ref={ref}" becomes "shop/product". The filled-in arguments are never read. */
private fun pageName(route: String): String =
    route.substringBefore('?')
        .split('/')
        .filterNot { it.startsWith("{") }
        .joinToString("/")
        .substringAfterLast('.')
        .map { if (it.isLetterOrDigit() || it in " _.-/") it else '_' }
        .joinToString("")
        .take(40)
```

Call `TesteloperPages(navController)` next to the `NavHost`. Buttons: [shared button](SHARED_BUTTON.md#jetpack-compose);
one-off, `testeloperTap("buy")` in an `onClick` handler. Without Navigation Compose, call `Testeloper.screen("name")` from a
`LaunchedEffect(Unit)` in each screen composable, through this file.

### Flutter

`TesteloperChannel.kt` from section 4 already handles the calls. Add to `lib/testeloper.dart`, and add
`import 'package:flutter/widgets.dart';` to its imports:

```dart
void testeloperScreen(String name) => _call('screen', {'name': name});

void testeloperTap(String name) => _call('tap', {'name': name});

class TesteloperObserver extends NavigatorObserver {
  @override
  void didPush(Route<dynamic> route, Route<dynamic>? previousRoute) => _page(route);

  @override
  void didPop(Route<dynamic> route, Route<dynamic>? previousRoute) => _page(previousRoute);

  @override
  void didReplace({Route<dynamic>? newRoute, Route<dynamic>? oldRoute}) => _page(newRoute);

  void _page(Route<dynamic>? route) {
    final name = route?.settings.name;
    if (name == null) return;
    // Drops the query and every part that is a parameter or holds a digit, so no id gets into a name.
    final parts = name.split('?').first.split('/').where((p) => !p.startsWith(':') && !p.contains(RegExp(r'\d')));
    final page = parts.join('/').replaceAll(RegExp(r'[^\p{L}\p{N} _./-]', unicode: true), '_');
    if (page.isNotEmpty) testeloperScreen(page.length > 40 ? page.substring(0, 40) : page);
  }
}
```

Add `navigatorObservers: [TesteloperObserver()]` to `MaterialApp` or `CupertinoApp` (with `go_router`: `observers:` of
`GoRouter`), keeping the existing observers. Routes without a name are not seen: give them one with
`RouteSettings(name: 'checkout')` or call `testeloperScreen('checkout')` when the page opens. If the app builds route names
with ids or other user data in them (for example `/user/jane`), map them to fixed names.

Buttons: [shared button](SHARED_BUTTON.md#flutter). One-off, in an `onPressed` handler: `testeloperTap('buy');`

### React Native

The native module from section 4 already handles the calls. With React Navigation, on the navigation container:

```jsx
import {NavigationContainer, createNavigationContainerRef} from '@react-navigation/native';
import {screen} from './testeloper';

const navigationRef = createNavigationContainerRef();
const trackPage = () => screen(navigationRef.getCurrentRoute()?.name);

<NavigationContainer ref={navigationRef} onReady={trackPage} onStateChange={trackPage}>
```

Keep an existing `ref`, `onReady` or `onStateChange` and add these to it. With Expo Router, call `screen` from an effect in
the root layout with `useSegments().join('/')`, never with `usePathname()`, which holds the filled-in values.

Buttons: [shared button](SHARED_BUTTON.md#react-native). One-off, in a press handler: `tap('buy');`

### Unity

`TesteloperBridge.cs` from section 4 already handles the calls. Call `TesteloperBridge.Page("menu")` when a scene or panel
opens. Buttons: [shared button](SHARED_BUTTON.md#unity); one-off, `TesteloperBridge.Tap("play")` in a button handler.
Underneath, this is `new AndroidJavaClass("com.yelora.testeloper.sdk.Testeloper").CallStatic("screen", "menu")`.

## 6. Optional: bug reports from testers

Testers can report a bug to the developer on a small screen inside the app. It opens by shaking the phone, by a button of the
app, or both. [README.md](README.md#bug-reports-from-testers-optional) describes what a report contains.

**Ask the developer first:** do they want this, and by shaking, by a button, or both? Say that the Data safety form needs more
answers then ([DATA_SAFETY.md](DATA_SAFETY.md#bug-reports-from-testers)). Never turn it on without asking. Without an answer, skip
this section and mention the feature in your report.

If the app is a game that uses shaking or tilting, advise against shaking: leave the switch off and add a button to a menu.

**Shaking.** Add this line inside `<application>` of the app module's `src/main/AndroidManifest.xml` (Unity: the manifest named in
section 5). No code is needed:

```xml
<meta-data android:name="com.yelora.testeloper.SHAKE_TO_REPORT" android:value="true" />
```

**A button.** It opens the same screen and does not need the line above. Put it where the developer wants it, for example in the
settings or the menu, and give it a label in the app's language. On an install that is not paired it does nothing, so show it
only when `Testeloper.isPaired()` is true if the app can ask for that easily.

- Kotlin and Java: call `Testeloper.reportBug()` in the click handler.
- Flutter: in `TesteloperChannel.kt` add a line to the `when`, and in `lib/testeloper.dart` a function; call it in `onPressed`:

  ```kotlin
  "reportBug" -> Testeloper.reportBug()
  ```

  ```dart
  void testeloperReportBug() => _call('reportBug', const {});
  ```

- React Native: add a method to `TesteloperModule` and an export to `testeloper.js`; call it in `onPress`:

  ```kotlin
  @ReactMethod
  fun reportBug() {
      Testeloper.reportBug()
  }
  ```

  ```js
  export function reportBug() {
    native?.reportBug();
  }
  ```

- Unity: add a method to `TesteloperBridge.cs` and call it from the button's click handler:

  ```csharp
  public static void ReportBug()
  {
      Call("reportBug");
  }
  ```

## 7. Check the work

1. Build the app the way the project builds it (`./gradlew :app:assembleDebug`, `flutter build apk --debug`,
   `npx react-native build-android`, a Unity or .NET build). If you cannot build, say so in your report.
2. Check the dependency. From the Android build folder:

   ```sh
   ./gradlew :app:dependencies --configuration releaseRuntimeClasspath
   ```

   The output must contain `com.github.YeloraStudio:testeloper-sdk:0.6.0`. Flutter and React Native: run it in `android/`.
   Where there is no Gradle project to run it in (Unity, .NET), look for the text `com/yelora/testeloper/sdk` in the
   `classes*.dex` files of the built APK.
3. If a device is connected:

   ```sh
   adb shell setprop log.tag.Testeloper DEBUG
   adb logcat -s Testeloper
   ```

   Install and open the app. At the detailed level, each `screen` and `tap` call prints a line such as
   `screen menu (not paired: not recorded)`. Pages taken automatically from activity names print nothing, and at the basic
   level there are no such lines.

"Not paired" is normal on a developer's own phone: only a tester who takes part in a Testeloper test can pair an install. A
local build that is not signed by Google Play also does not count as seen by Testeloper, so a line such as
`Presence not accepted` is expected there.

## 8. What to tell the developer at the end

- The files you changed or added.
- The level in use: basic or detailed.
- At the detailed level: the button names, and whether they come from a shared button or from one-off calls.
- Whether testers can report bugs from inside the app, and how: shaking, a button, or not turned on.
- Fill in Play Console's Data safety form and privacy policy for that level: the steps and the sentence are in
  [DATA_SAFETY.md](DATA_SAFETY.md). With bug reports turned on, also its section about them.
- Upload the build to the **closed testing** track (not internal testing), with a higher version code than the last upload.
- Then install the app from Google Play on a phone and open it once.
- Remove the SDK before going to production (section 9).
- Anything you could not build or check.

## 9. Removal before production

1. Delete the dependency line, the JitPack repository line, the `DETAILED_STATS` and `SHAKE_TO_REPORT` manifest lines, the files
   you added, every call into them and the bug report button. A shared button stays: delete only its reporting line. Keep `android.useAndroidX=true` if
   other libraries need AndroidX.
2. Build the app.
3. Once no build with the SDK is active on any track (internal, closed, open or production), update the Data safety form and
   the privacy policy again.
