# Testeloper SDK

[English](README.md) | Türkçe

Testeloper, Android geliştiricilerinin uygulamalarını Google Play kapalı testinde testerlara denettiği bir hizmettir. Bu SDK, o
testerların uygulamayı nasıl kullandığını ölçer. Saf Java, Android 5 ve sonrası, tek bağımlılık (Google'ın Play uygulama içi
güncelleme kütüphanesi). Her Android uygulamasında çalışır: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI.

**Yapay zeka kodlama asistanları:** SDK'yı bir uygulamaya eklemek için [INSTALL_WITH_AI.md](INSTALL_WITH_AI.md) dosyasını
izleyin (İngilizce).

## Kurulum

Uygulamanızı Testeloper'a kaydetmeden önce ekleyin, üretime çıkmadan önce kaldırın:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
dependencies { implementation("com.github.YeloraStudio:testeloper-sdk:0.6.0") }
```

Bu kadar: anahtar yok, kod yok. SDK kendiliğinden başlar. Eşleştirme için uygulamanızın bir Testeloper testi olmalıdır: teste
katılan tester, kurulumu Testeloper tester uygulamasından teste bağlar. O zamana kadar SDK kullanım kaydetmez; yalnız uygulama
sürümü başına bir kez uygulamanın açıldığını, ilk ekrandan önce çökerse de çökmeyi (istisna türü, mesajı, yığın izi) bildirir.
Böyle bir sürüm hiç eşleşemez, bu yüzden başka türlü kimsenin haberi olmazdı. Kullanım eşleşme anından itibaren sayılır: o
sırada açık olan oturum baştan başlar, öncesi hiç gönderilmez. Yüklemeden önce Play Console'daki **Veri güvenliği** formunu ve
gizlilik politikanızı güncelleyin: [DATA_SAFETY.tr.md](DATA_SAFETY.tr.md).

## Kaydedilenler

Eşleşmiş kurulumda, temel düzeyde: oturum başlangıç ve bitiş zamanları, ön planda kalma süresi, açılan farklı ekran sayısı ve
dokunma sayısı (konum okunmaz: ne ekranın neresine ne de neye dokunulduğu), çökmeler ve bildirilen hatalar ile telefonun bellek
durumu, Android'in uygulamayı neden kapattığı (Android 11 ve sonrası), kurulma ve güncellenme zamanları, uygulama ve SDK
sürümleri, [Play güncelleme kontrolünün](#play-güncelleme-kontrolü) yanıtı. İletişim kutularındaki ve NativeActivity
oyunlarındaki dokunmalar sayılmaz.

SDK son 40 adımı da telefonda tutar (en fazla 6 KB). Adımlar yalnız bir çökme, hata ya da hata bildirimiyle birlikte
gönderilir, tek başına hiç gönderilmez ve eşleşme anında başlar. Uygulama yeniden başladığında son 30 dakikanın adımları kalır;
böylece uygulama yeniden açıldıktan sonra yapılan bir bildirim de çökmeden öncesini gösterir.

- `DETAILED_STATS` olmadan: uygulamanın başlaması, öne gelmesi ve arka plana geçmesi; açılan activity'lerin sınıf adları; iki
  adım arasındaki dokunma sayısı; belleğin azalması; önceki çökmeler ve yakalanan hatalar (yalnız türü). Uygulamanızın kendisinde
  `ACCESS_NETWORK_STATE` izni varsa bağlantının 2 saniye ve daha uzun kopması ile geri gelmesi de (Android 7 ve sonrası). SDK bu
  izni eklemez.
- Yalnız `DETAILED_STATS` ile: adlandırdığınız sayfalar ve düğme basışları.

Flutter, React Native, Unity ve tek activity'li öteki uygulamalarda `DETAILED_STATS` ayarını açıp sayfaları adlandırmanızı
öneririz; yoksa adımlarda yalnız o tek activity'nin adı görünür.

Testeloper, eski SDK'lı bir sürümü test satın alınmadan önce reddeder ve SDK `sdk_outdated` yazar (logcat etiketi
`Testeloper`). Bağımlılık satırındaki sürümü güncelleyin.

## Ayrıntılı istatistik (isteğe bağlı)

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
verirsiniz. Android Views, Compose, Flutter, React Native ve Unity için hazır kod: [SHARED_BUTTON.tr.md](SHARED_BUTTON.tr.md).
Tek bir düğmenin tıklama kodunda `tap` çağırmak da olur. SDK basışları kendisi algılamaz;
[nedenleri](SHARED_BUTTON.tr.md#sdk-basışları-neden-kendisi-algılamıyor).

Adlar 1 ile 40 karakterdir (harf, rakam, boşluk, `_ . - /`); başka adlar yok sayılır. Oturum başına en fazla 60 sayfa ve
60 düğme tutulur. Sabit adlar kullanın; kimlik, e-posta, isim ya da yazılan metin koymayın. Hiç toplanmayanlar: ekrandaki
metinler, yazılan metinler, ekran görüntüsü, ekran kaydı, dokunma konumu.

## Play güncelleme kontrolü

SDK, eşleşmiş kurulumda Google Play'e o telefona uygulamanızın daha yeni bir sürümünün sunulup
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
Testeloper.reportError(type, message, stackTrace);        // uygulamanın yakaladığı hata: çökme değil
Testeloper.reportError(type, message, stackTrace, fatal); // fatal = true: uygulama bu yüzden kapandı (çökme sayılır)
Testeloper.screen(name);                                  // ayrıntılı istatistik: kullanıcının bulunduğu sayfa
Testeloper.tap(name);                                     // ayrıntılı istatistik: düğme basışı
```

Yakalanmamış Java istisnalarını SDK kendisi kaydeder (çökme). Java'nın görmediği çalışma zamanlarında yakalanmamış hata
işleyicisinden `fatal = true` ile çağırın, yakaladığınız hatalar için `false` (ya da 3 parametreli hali):

- **Flutter:** `FlutterError.onError` ve `PlatformDispatcher.instance.onError` içinden `fatal = true`.
- **React Native:** `ErrorUtils.setGlobalHandler` içinden `isFatal` değeriyle (ölümcülse `true`).
- **Unity:** `Application.logMessageReceived` içinde `LogType.Exception` (yakalanmamış) için `true`.

Geliştirici raporunda ve üretim erişimi formu taslaklarında yalnız `fatal = true` olanlar "çökme" sayılır; ötekiler ayrıca
"hata bildirimi" olarak görünür. `fatal = true` ile yapılan çağrı, hata kaydedilene kadar en fazla 300 ms bekler; çünkü çalışma
zamanı süreci hemen ardından kapatabilir.

Her çökme ve hata bildirimi [son adımları](#kaydedilenler) ve olduğu anın durumunu da taşır (okunamayan alan gönderilmez):

- `lowMemory`: sistem belleği azaldı mı (`ActivityManager.MemoryInfo.lowMemory`)
- `availableMemoryMb`: cihazda kullanılabilir bellek, MB
- `foreground`: uygulama o an ön planda mıydı
- `msSinceStart`: SDK bu süreçte başlayalı geçen milisaniye (telefon saatinden etkilenmez)
- `versionCode`, `versionName`: hatanın olduğu uygulama sürümü
- `thread`: iş parçacığının adı; `reportError` için onu çağıranınki
- `page`: öndeki sayfa, yalnız `DETAILED_STATS` ile

16.000 karakterden uzun yığın izi ortasından kısaltılır, böylece son neden kalır.

## Lisans

Apache-2.0
