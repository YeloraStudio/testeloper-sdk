# Veri güvenliği formu / Data safety form

SDK 0.5.0. [Türkçe](#türkçe) · [English](#english)

## Türkçe

Aşağıdaki adımlar ve cümleler Testeloper SDK'sının topladığı veriler içindir. Google son beyanı geliştiriciye bırakır: formda
ne yazdığından uygulamanın sahibi sorumludur.

- [Veri güvenliği formu](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Gizlilik politikası](https://support.google.com/googleplay/android-developer/answer/10144311): Play Console'da ve uygulamanın
  içinde bulunmalıdır.
- [Google'ın güncelleme kütüphanesinin işlediği veriler](https://developer.android.com/guide/playcore/in-app-updates): formu
  doldururken bunu da hesaba katın.

### Form adımları

1. Play Console'da uygulamanızı açın, "Uygulama içeriği" sayfasında "Veri güvenliği" formuna girin.
2. Veri toplama sorusuna "Evet" deyin. Aktarımda şifreleme için Testeloper'ın verisi şifreli gider; uygulamanızın geri kalanı da öyleyse "Evet" deyin.
3. Silme isteği sorusunu uygulamanızın kendi durumuna göre yanıtlayın. SDK bu soruya "Evet" demeniz için bir yol sağlamaz.
4. Şu türleri işaretleyin: Uygulama etkinliği: "Uygulama işlemleri" (bazı ekranlarda "Uygulama etkileşimleri"). Uygulama bilgileri ve performansı: "Kilitlenme günlükleri" ve "Teşhisler". Cihaz veya diğer kimlikler: "Cihaz veya diğer kimlikler".
5. Her tür için: "Toplanıyor" seçin, "Paylaşılıyor" seçmeyin. Geçici olarak işlenmiyor. Zorunlu olarak toplanıyor. Amaç: "Analiz". Cihaz kimliğinde ayrıca "Sahtekarlığı önleme, güvenlik ve kanunlara uygunluk".
6. Uygulamanızın kendi topladığı veriler için işaretlerinizi değiştirmeyin.

Ayrıntılı düzeyde: Kutular aynıdır, gizlilik politikası cümlesi değişir. Adlandırdığınız düğmeler oyun hamlesi, beğeni ya da iletişim kutusu seçimi kaydediyorsa "Diğer işlemler" türünü de işaretleyin.

Testten sonra: SDK'yı kaldırıp SDK'lı sürüm hiçbir kanalda kalmayınca formu yeniden güncelleyin.

### Gizlilik politikası cümlesi: temel düzey

> Bu uygulamanın kapalı test sürümünde Testeloper SDK'sı bulunur. Testeloper testine katılıp uygulamayı eşleştiren kişilerin uygulamayı kullanma süresi ve oturum zamanları, açtığı ekran sayısı, dokunma sayısı, çökme ve hata kayıtları, telefonun bellek durumu, uygulamanın kapanma nedenleri, sürümü ve güncelleme durumu, rastgele üretilmiş bir kurulum kimliğiyle Testeloper'a gönderilir. Uygulamanın açıldığı bilgisi ve ilk ekrandan önceki çökme kaydı eşleştirme olmadan da gönderilir. Veriler yalnız testi ölçmek ve kötüye kullanımı önlemek için kullanılır, şifreli bağlantıyla aktarılır. Ham kullanım verileri test kapandıktan 3 ay sonra silinir.

### Ayrıntılı düzeyde eklenecek

> Ayrıca hangi sayfaların hangi sırayla ve ne kadar süre açıldığı ile adlandırılmış düğmelere kaç kez basıldığı kaydedilir. Ekrandaki ya da yazılan metinler, ekran görüntüsü ve dokunma konumu toplanmaz.

## English

The steps and sentences below cover the data the Testeloper SDK collects. Google leaves the final declaration to the developer:
the owner of the app is responsible for what the form says.

- [Data safety form](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Privacy policy](https://support.google.com/googleplay/android-developer/answer/10144311): needed in Play Console and in the
  app.
- [Data handled by Google's update library](https://developer.android.com/guide/playcore/in-app-updates): take it into account
  when you fill in the form.

### Form steps

1. Open your app in Play Console and, on the "App content" page, go into the "Data safety" form.
2. Answer "Yes" to the data collection question. As for encryption in transit, Testeloper's data is sent encrypted; if the rest of your app's data is too, answer "Yes".
3. Answer the deletion request question according to your app's own situation. The SDK gives you no way that would let you answer "Yes" to it.
4. Tick these types: App activity: "App interactions". App info and performance: "Crash logs" and "Diagnostics". Device or other IDs: "Device or other IDs".
5. For each type: choose "Collected", do not choose "Shared". It is not processed ephemerally. Its collection is required. Purpose: "Analytics". For the device ID, also "Fraud prevention, security, and compliance".
6. Do not change your ticks for the data your app collects itself.

At the detailed level: the boxes are the same, the privacy policy sentence changes. If the buttons you named record game moves, likes or dialog choices, also tick the "Other actions" type.

After the test: once you have removed the SDK and no build with the SDK is left on any track, update the form again.

### Privacy policy sentence: basic level

> The closed-test version of this app contains the Testeloper SDK. For people who join a Testeloper test and pair the app, the time they use the app and their session times, the number of screens they open, the number of touches, crash and error records, the phone's memory state, the reasons the app was closed, its version and update state are sent to Testeloper with a randomly generated install ID. The information that the app was opened, and the record of a crash before the first screen, are also sent without pairing. The data is used only to measure the test and to prevent abuse, and is transferred over an encrypted connection. Raw usage data is deleted 3 months after the test closes.

### To add at the detailed level

> It also records which pages were opened, in which order and for how long, and how many times named buttons were pressed. Text on the screen or typed text, screenshots and touch positions are not collected.
