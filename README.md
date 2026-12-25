# Testeloper SDK

Measures how testers use your app during a Testeloper closed test. Pure Java, Android 5+, one dependency (Google's Play in-app updates library).
Works in any Android app: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI.

## English

Add it before you register your app on Testeloper, and remove it before you go to production:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.5.0") }
```

That's all: no key, no code. The SDK starts by itself. Until a tester pairs it from the Testeloper app it records nothing about
use; it only tells Testeloper, once per app version, that the build opens, or, if the app crashes before its first screen, what
the crash was (exception type, message, stack trace). Such a build can never be paired, so nobody would hear about it otherwise.
Use counts from the moment of pairing: a session already running then starts over, and what came before it is never sent.
Update Play Console's **Data safety** form before uploading (the Testeloper panel lists what to tick).

**Play update check.** On a paired install the SDK asks Google Play whether a newer build of your app is offered to that phone.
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

## Türkçe

Uygulamanızı Testeloper'a kaydetmeden önce ekleyin, üretime çıkmadan önce kaldırın:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.5.0") }
```

Bu kadar: anahtar yok, kod yok. SDK kendiliğinden başlar. Bir tester Testeloper uygulamasından eşleştirene kadar kullanım kaydetmez;
yalnız uygulama sürümü başına bir kez uygulamanın açıldığını, ilk ekrandan önce çökerse de çökmeyi (istisna türü, mesajı, yığın izi)
bildirir. Böyle bir sürüm hiç eşleşemez, bu yüzden başka türlü kimsenin haberi olmazdı.
Kullanım eşleşme anından itibaren sayılır: o sırada açık olan oturum baştan başlar, öncesi hiç gönderilmez.
Yüklemeden önce Play Console'daki **Veri güvenliği** formunu güncelleyin (Testeloper paneli neyin işaretleneceğini gösterir).

**Play güncelleme kontrolü.** SDK, eşleşmiş kurulumda Google Play'e o telefona uygulamanızın daha yeni bir sürümünün sunulup
sunulmadığını sorar. Uygulama her başladığında sorar. Uygulama çalışmaya devam ederken, son yanıt bir saatten eskiyse ya da Play
kullanılabilir bir yanıt vermediyse sonraki açılışta yeniden sorar. Yanıtı (sunuluyor mu, sunulan sürüm kodu) ve uygulamanın son
güncellenme zamanını Testeloper'a gönderir. Ekranda hiçbir şey göstermez, güncelleme başlatmaz. Play Store yoksa sessiz kalır.

- `com.google.android.play:app-update:2.1.0` kütüphanesini kullanır; derlemeniz onu, gereken Google Play services ve AndroidX
  kütüphaneleriyle birlikte kendisi indirir. `gradle.properties` içinde `android.useAndroidX=true` olmalı (yeni projelerde varsayılan).
- Projeniz hâlâ eski tek parça `com.google.android.play:core` kütüphanesini kullanıyorsa onu Google'ın ayrı kütüphaneleriyle
  değiştirin ([geçiş rehberi](https://developer.android.com/guide/playcore#playcore-migration)). İkisi birlikteyken derleme "Duplicate class" hatasıyla durur.
- Bu kütüphane bu deponun lisansına değil, [Play Core SDK Hizmet Şartları'na](https://developer.android.com/guide/playcore#license) tabidir.
- Google'ın bu kontrolde işlediği veriler [Play Core veri güvenliği tablosunda](https://developer.android.com/guide/playcore/in-app-updates):
  cihaz meta verileri, uygulama sürümü, yüklü modül ve varlık paketlerinin listesi. Veri güvenliği formunda bunu da hesaba katın.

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
