# Testeloper SDK

The SDK that goes into an app under a Testeloper closed test. It measures how testers use the app (foreground
sessions), records crashes and Android's exit reasons, and proves that the data comes from the real app on a real
phone. Normal users of the app are not measured: the SDK stays idle until the Testeloper tester app pairs it.

Add it to the **closed-test build only** (a test build type or flavor), never to your production release.

## Compatibility

- Pure Java, **no runtime dependencies** (not even the Kotlin standard library), Java 8 bytecode.
- `minSdk 21`. Pairing with an attested key needs Android 7+, exit reasons need Android 11+; on older phones these
  switch themselves off.
- Starts by itself when the app starts (a `ContentProvider`, the way Firebase does), in the main process only. No code
  is needed in the app, so it works the same in Java/Kotlin, Jetpack Compose, Flutter, React Native, Unity, .NET MAUI
  and Cordova apps.
- It never touches the app's windows, views or themes, and it hands crashes on to whatever crash handler was there
  before (Crashlytics, Sentry...).
- No URL scheme or other setup: the tester app hands the pairing code to the SDK with an explicit intent.

## Setup

1. Add the dependency to the test build (publishing to Maven Central comes with 1.0; until then use the AAR).
2. Put your project's SDK key (developer panel, setup step 2) in the manifest:

   ```xml
   <meta-data android:name="com.yelora.testeloper.SDK_KEY" android:value="tlk_..." />
   ```

   or, if adding a string resource is easier in your build system (Unity, some Flutter setups):

   ```xml
   <string name="testeloper_sdk_key">tlk_...</string>
   ```

3. Upload the build to your closed test. The SDK tells the platform it is there the first time the app opens.

Optional manifest settings:

| `meta-data` name | Meaning |
|---|---|
| `com.yelora.testeloper.AUTO_INIT` = `false` | Do not start automatically; call `Testeloper.init(application)` in `Application.onCreate()`. |
| `com.yelora.testeloper.API_URL` | Another API (development). |

## API

```java
Testeloper.isPaired();                                  // paired with a tester?
Testeloper.reportError(type, message, stackTrace);      // a handled error, or one from Dart / JS / C#
Testeloper.init(application);                           // only with AUTO_INIT = false
```

Framework notes:

- **Flutter / React Native / Unity:** nothing to call. To also send Dart, JavaScript or C# errors (they never reach
  Java's crash handler), call `reportError` from your error hook; thin wrapper packages for these come next.
- **Apps with several processes:** the SDK runs in the main process only.

## Security

The SDK is meant to be open source, so nothing in it is secret. At pairing it creates a key in Android Keystore, which
Android attests together with the app's package name and signing certificate. Every report is signed with that key
and a sequence number that only grows. The platform accepts only apps signed with the key the developer registered
(Play app signing). See the platform's API documentation for the protocol.

## Building

```
cd android
./gradlew :sdk:testDebugUnitTest :sdk:assembleRelease :demo:assembleDebug
```

The `demo` app is a plain app with the SDK. Local settings go in `android/local.properties`:
`testeloperSdkKey=tlk_...` and `testeloperApiUrl=http://<your-machine>:5280`.
