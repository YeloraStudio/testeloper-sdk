# Testeloper SDK

Measures how testers use your app during a Testeloper closed test. Pure Java, Android 5+, one dependency (Google's Play in-app updates library).
Works in any Android app: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI.

**AI coding assistants:** to add this SDK to an app, follow [INSTALL_WITH_AI.md](INSTALL_WITH_AI.md).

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
Update Play Console's **Data safety** form and your privacy policy before uploading: [DATA_SAFETY.md](DATA_SAFETY.md).

**What is recorded on a paired install** (basic level): session start and end times, time in front, the number of different
screens and the number of touches (no position is read, neither where on the screen nor on what), crashes and reported errors
with the phone's memory state, why Android closed the app (Android 11 and later), install and update times, the app and SDK
versions, and the Play update answer below. Touches in dialogs and in NativeActivity games are not counted.

Testeloper refuses a build with an outdated SDK before a test is bought, and the SDK logs `sdk_outdated` (logcat tag
`Testeloper`). Update the version in the dependency line.

### Detailed stats (optional)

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
Calling `tap` in a single button's click code works too.

Names are 1 to 40 characters (letters, digits, space, `_ . - /`); other names are ignored. At most 60 pages and 60 buttons are
kept per session. Use fixed names, never ids, e-mail addresses, names or typed text. Never collected: text on the screen, typed
text, screenshots, screen recordings, touch positions.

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
Yüklemeden önce Play Console'daki **Veri güvenliği** formunu ve gizlilik politikanızı güncelleyin: [DATA_SAFETY.md](DATA_SAFETY.md).

**Eşleşmiş kurulumda kaydedilenler** (temel düzey): oturum başlangıç ve bitiş zamanları, ön planda kalma süresi, açılan farklı
ekran sayısı ve dokunma sayısı (konum okunmaz: ne ekranın neresine ne de neye dokunulduğu), çökmeler ve bildirilen hatalar ile
telefonun bellek durumu, Android'in uygulamayı neden kapattığı (Android 11 ve sonrası), kurulma ve güncellenme zamanları,
uygulama ve SDK sürümleri, aşağıdaki Play güncelleme yanıtı. İletişim kutularındaki ve NativeActivity oyunlarındaki dokunmalar
sayılmaz.

Testeloper, eski SDK'lı bir sürümü test satın alınmadan önce reddeder ve SDK `sdk_outdated` yazar (logcat etiketi
`Testeloper`). Bağımlılık satırındaki sürümü güncelleyin.

### Ayrıntılı istatistik (isteğe bağlı)

Manifestte açmadığınız sürece kapalıdır. `<application>` içine:

```xml
<meta-data android:name="com.yelora.testeloper.DETAILED_STATS" android:value="true" />
```

Sayfaları ziyaret sırası ve süresiyle, adlandırdığınız düğmelere kaç kez basıldığını ekler. Activity'ler kendiliğinden
sayfadır; tek activity içindeki sayfaları (Compose, fragment, Flutter, React Native, Unity) siz adlandırın:

```java
Testeloper.screen("menu");
Testeloper.tap("play");
```

Düğmeler için önerilen yol, `tap` çağrısını kendisi yapan tek bir ortak düğme sınıfı ya da bileşenidir; düğmelere yalnız ad
verirsiniz. Android Views, Compose, Flutter, React Native ve Unity için hazır kod: [SHARED_BUTTON.md](SHARED_BUTTON.md#türkçe).
Tek bir düğmenin tıklama kodunda `tap` çağırmak da olur.

Adlar 1 ile 40 karakterdir (harf, rakam, boşluk, `_ . - /`); başka adlar yok sayılır. Oturum başına en fazla 60 sayfa ve
60 düğme tutulur. Sabit adlar kullanın; kimlik, e-posta, isim ya da yazılan metin koymayın. Hiç toplanmayanlar: ekrandaki
metinler, yazılan metinler, ekran görüntüsü, ekran kaydı, dokunma konumu.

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
Testeloper.screen(name);                                  // detailed stats: the page the user is on
Testeloper.tap(name);                                     // detailed stats: a button press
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
