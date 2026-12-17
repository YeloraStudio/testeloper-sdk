# Testeloper SDK

Measures how testers use your app during a Testeloper closed test. Pure Java, no dependencies, Android 5+.
Works in any Android app: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI.

## English

Add it before you register your app on Testeloper, and remove it before you go to production:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.3.0") }
```

That's all: no key, no code. The SDK starts by itself and stays idle until a tester pairs it from the Testeloper app.
Update Play Console's **Data safety** form before uploading (the Testeloper panel lists what to tick).

## Türkçe

Uygulamanızı Testeloper'a kaydetmeden önce ekleyin, üretime çıkmadan önce kaldırın:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.3.0") }
```

Bu kadar: anahtar yok, kod yok. SDK kendiliğinden başlar, bir tester Testeloper uygulamasından eşleştirene kadar hiçbir şey yapmaz.
Yüklemeden önce Play Console'daki **Veri güvenliği** formunu güncelleyin (Testeloper paneli neyin işaretleneceğini gösterir).

## API

```java
Testeloper.isPaired();
Testeloper.reportError(type, message, stackTrace);        // an error the app handled: not a crash
Testeloper.reportError(type, message, stackTrace, fatal); // fatal = true: the app died of it (counted as a crash)
```

Yakalanmamış Java istisnalarını SDK kendisi kaydeder (çökme). Java'nın görmediği çalışma zamanlarında yakalanmamış hata
işleyicisinden `fatal = true` ile çağırın, yakaladığınız hatalar için `false` (ya da 3 parametreli hali):

- **Flutter:** `FlutterError.onError` ve `PlatformDispatcher.instance.onError` içinden `fatal = true`.
- **React Native:** `ErrorUtils.setGlobalHandler` içinden `isFatal` değeriyle (ölümcülse `true`).
- **Unity:** `Application.logMessageReceived` içinde `LogType.Exception` (yakalanmamış) için `true`.

Geliştirici raporunda ve üretim erişimi formu taslaklarında yalnız `fatal = true` olanlar "çökme" sayılır; ötekiler ayrıca
"hata bildirimi" olarak görünür.

Her çökme ve hata bildirimi, olduğu anın durumunu da taşır (okunamayan alan gönderilmez):

- `lowMemory`: sistem belleği azaldı mı (`ActivityManager.MemoryInfo.lowMemory`)
- `availableMemoryMb`: cihazda kullanılabilir bellek, MB
- `foreground`: uygulama o an ön planda mıydı
- `msSinceStart`: SDK bu süreçte başlayalı geçen milisaniye (telefon saatinden etkilenmez)

License: Apache-2.0
