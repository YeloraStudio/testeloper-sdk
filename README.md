# Testeloper SDK

Measures how testers use your app during a Testeloper closed test. Pure Java, no dependencies, Android 5+.
Works in any Android app: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI.

## English

Add it while your app is in the closed test, and remove it before you go to production:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.1.0") }
```

Put your project key (developer panel) in `AndroidManifest.xml`:

```xml
<meta-data android:name="com.yelora.testeloper.SDK_KEY" android:value="tlk_..." />
```

That's all. The SDK starts by itself and stays idle until a tester pairs it from the Testeloper app.

## Türkçe

Uygulamanız kapalı testteyken ekleyin, üretime çıkmadan önce kaldırın:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.1.0") }
```

Proje anahtarınızı (geliştirici paneli) `AndroidManifest.xml` içine yazın:

```xml
<meta-data android:name="com.yelora.testeloper.SDK_KEY" android:value="tlk_..." />
```

Bu kadar. SDK kendiliğinden başlar, bir tester Testeloper uygulamasından eşleştirene kadar hiçbir şey yapmaz.

## API

```java
Testeloper.isPaired();
Testeloper.reportError(type, message, stackTrace); // handled errors, or from Dart / JS / C#
```

License: Apache-2.0
