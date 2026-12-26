# Veri güvenliği formu

[English](DATA_SAFETY.md) | Türkçe

SDK 0.6.0. [Testeloper nedir](README.tr.md).

Aşağıdaki adımlar ve cümleler Testeloper SDK'sının topladığı veriler içindir. Google son beyanı geliştiriciye bırakır: formda
ne yazdığından uygulamanın sahibi sorumludur.

- [Veri güvenliği formu](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Gizlilik politikası](https://support.google.com/googleplay/android-developer/answer/10144311): Play Console'da ve uygulamanın
  içinde bulunmalıdır.
- [Google'ın güncelleme kütüphanesinin işlediği veriler](https://developer.android.com/guide/playcore/in-app-updates): formu
  doldururken bunu da hesaba katın.

## Form adımları

1. Play Console'da uygulamanızı açın, "Uygulama içeriği" sayfasında "Veri güvenliği" formuna girin.
2. Veri toplama sorusuna "Evet" deyin. Aktarımda şifreleme için Testeloper'ın verisi şifreli gider; uygulamanızın geri kalanı da öyleyse "Evet" deyin.
3. Silme isteği sorusunu uygulamanızın kendi durumuna göre yanıtlayın. SDK bu soruya "Evet" demeniz için bir yol sağlamaz.
4. Şu türleri işaretleyin: Uygulama etkinliği: "Uygulama işlemleri" (bazı ekranlarda "Uygulama etkileşimleri"). Uygulama bilgileri ve performansı: "Kilitlenme günlükleri" ve "Teşhisler". Cihaz veya diğer kimlikler: "Cihaz veya diğer kimlikler".
5. Her tür için: "Toplanıyor" seçin, "Paylaşılıyor" seçmeyin. Geçici olarak işlenmiyor. Zorunlu olarak toplanıyor. Amaç: "Analiz". Cihaz kimliğinde ayrıca "Sahtekarlığı önleme, güvenlik ve kanunlara uygunluk".
6. Uygulamanızın kendi topladığı veriler için işaretlerinizi değiştirmeyin.

Ayrıntılı düzeyde: Kutular aynıdır, gizlilik politikası cümlesi değişir. Adlandırdığınız düğmeler oyun hamlesi, beğeni ya da iletişim kutusu seçimi kaydediyorsa "Diğer işlemler" türünü de işaretleyin.

Testten sonra: SDK'yı kaldırıp SDK'lı sürüm hiçbir kanalda kalmayınca formu yeniden güncelleyin.

## Gizlilik politikası cümlesi: temel düzey

> Bu uygulamanın kapalı test sürümünde Testeloper SDK'sı bulunur. Testeloper testine katılıp uygulamayı eşleştiren kişilerin uygulamayı kullanma süresi ve oturum zamanları, açtığı ekran sayısı, dokunma sayısı, çökme ve hata kayıtları, bir hatadan önceki son adımlar (uygulamanın başlaması, açılması ve arka plana alınması, açılan uygulama ekranlarının adları, dokunma sayısı, belleğin azalması, bağlantının kopması ve önceki hatalar), telefonun bellek durumu, uygulamanın kapanma nedenleri, sürümü ve güncelleme durumu, rastgele üretilmiş bir kurulum kimliğiyle Testeloper'a gönderilir. Uygulamanın açıldığı bilgisi ve ilk ekrandan önceki çökme kaydı eşleştirme olmadan da gönderilir. Veriler yalnız testi ölçmek ve kötüye kullanımı önlemek için kullanılır, şifreli bağlantıyla aktarılır. Ham kullanım verileri test kapandıktan 3 ay sonra silinir.

## Ayrıntılı düzeyde eklenecek

> Ayrıca hangi sayfaların hangi sırayla ve ne kadar süre açıldığı ile adlandırılmış düğmelere kaç kez basıldığı kaydedilir; hatadan önceki adımlarda bu sayfalar ve düğmeler de yer alır. Ekrandaki metinler, uygulamaya yazılan metinler ve dokunma konumu toplanmaz.

## Testerlardan hata bildirimi

Yalnız `SHAKE_TO_REPORT` ayarını açarsanız ya da `Testeloper.reportBug()` çağırırsanız geçerlidir
([README](README.tr.md#testerlardan-hata-bildirimi-isteğe-bağlı)). İkisini de kullanmıyorsanız bu bölüm sizi ilgilendirmez: form ve
gizlilik politikası yukarıda anlatıldığı gibi kalır, ekran görüntüsü hiç alınmaz.

Yukarıdaki form adımlarına ekleyin:

1. Uygulama etkinliği altında bir tür daha işaretleyin: "Kullanıcı tarafından oluşturulan diğer içerikler" (testerın yazdığı metin).
2. Bu tür için: "Toplanıyor" seçin, "Paylaşılıyor" seçmeyin. Geçici olarak işlenmiyor. "Kullanıcılar bu verinin toplanıp
   toplanmayacağını seçebilir" yanıtını verin. Amaç: "Uygulama işlevselliği" ve "Analiz". Aktarımda şifrelenir.
3. Uygulama ekranının görüntüsü "Uygulama işlemleri" türüne girer; Google bu türün tanımında ekran görüntülerini de sayar. Bu türü
   zaten işaretlediniz. Görüntü isteğe bağlıdır: yalnız tester kutuyu işaretlerse gönderilir.

SDK hiçbir zaman ekran kaydı almaz; bu yüzden onun için "Videolar" türünü işaretlemeyin.

Gizlilik politikasına ekleyin:

> Uygulamayı eşleştiren testerlar uygulamanın içinden hata bildirimi gönderebilir. Bildirimde yazdıkları metin, uygulama sürümü, telefonun bellek durumu, uygulamadaki son adımlar ve yalnız eklemeyi seçerlerse uygulama ekranının görüntüsü bulunur. Bildirim şifreli bağlantıyla Testeloper'a gönderilir ve uygulamanın geliştiricisine gösterilir. Bildirim göndermek isteğe bağlıdır.
