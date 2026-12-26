# Testeloper Demo: Gizlilik

[English](PRIVACY.md) | Türkçe

Testeloper Demo, Testeloper SDK'sını denemek için örnek bir uygulamadır. Testeloper, Android geliştiricilerinin uygulamalarını
Google Play kapalı testinde testerlara denettiği bir hizmettir. Demo uygulamasında hesap yoktur; adınızı, e-posta adresinizi ya
da başka kişisel bilgilerinizi istemez. SDK'nın Testeloper'a ne gönderdiği, uygulamanın bir testerla eşleşip eşleşmediğine
bağlıdır.

**Eşleştirmeden önce, her kurulumda**

- **Uygulama açılırsa.** İlk ekran göründükten yaklaşık iki saniye sonra SDK; uygulamanın paket adını, SDK sürümünü, uygulamanın
  sürüm kodunu ve bir doğrulama kaydı gönderir. Testeloper böylece sürümün SDK'yı içerdiğini ve açıldığını öğrenir. Her uygulama
  ve SDK sürümü için bir kez gönderilir; ulaşmazsa sonraki bir başlatmada yeniden denenir.
- **Uygulama açılışta çökerse.** İlk ekran yaklaşık iki saniye açık kalamadan uygulama çökerse SDK aynı bilgilerle birlikte kurulum
  kimliğini ve çökmenin istisna türünü, mesajını ve yığın izini gönderir. Bu kadar erken çöken bir uygulama eşleştirilemez,
  geliştiricinin başka türlü haberi olmaz. Her uygulama sürümü için bir kez, hemen ya da sonraki bir başlatmada gönderilir.
  Doğrulama kaydı oluşturamayan telefonlar bunu göndermez.

Doğrulama kaydı, Android'in oluşturduğu bir sertifika zinciridir (attestation). Bunun hangi uygulama olduğunu, hangi sertifikayla
imzalandığını ve telefonun güvenlik durumunu gösterir; Testeloper bildirimin gerçek uygulamadan geldiğini bununla denetler.
Android 7'den eski telefonlar bu kaydı oluşturamaz ve ilk bildirimi onsuz gönderir. Kurulum kimliği, SDK'nın bu kurulum için
oluşturduğu rastgele bir değerdir.

Eşleştirmeden önce uygulamayı nasıl kullandığınıza dair hiçbir şey, sonradan eşleştirseniz bile gönderilmez. Uygulama çalışırken
SDK, son oturumun zamanlarını ve açılan ekran sayısını yalnız bellekte tutar. Eşleştirdiğinizde bunlar silinir ve sayım o andan
başlar.

**Eşleştirirken**

Bir Testeloper kapalı testine katılıp uygulamayı Testeloper tester uygulamasından eşleştirirseniz SDK; eşleştirme kodunu, paket
adını, kurulum kimliğini, SDK sürümünü ve bir doğrulama kaydı gönderir.

**Eşleştirmeden sonra, o testi ölçmek için**

- Oturumlar: başlangıç ve bitiş zamanları, uygulamanın ne kadar ön planda kaldığı, açılan farklı ekran sayısı ve dokunma
  sayısı. Ekranın neresine ya da neye dokunduğunuz okunmaz.
- Çökmeler ve uygulamanın bildirdiği hatalar: zaman, istisna türü, mesaj, yığın izi, telefonun kullanılabilir belleği ve belleğin
  azalıp azalmadığı, uygulamanın ön planda olup olmadığı, uygulama başlayalı geçen süre, uygulama sürümü, iş parçacığının
  adı ve öncesindeki son adımlar: uygulamanın başlaması, açılması ve arka plana alınması, açılan uygulama ekranlarının adları,
  dokunma sayısı, belleğin azalması ve önceki hatalar. Adımlar telefonda tutulur, yalnız bir çökme, hata ya da hata bildirimiyle gönderilir.
- Android 11 ve sonrasında, Android'in uygulamayı ne zaman ve neden kapattığı, Android'in açıklamasıyla birlikte.
- Uygulamanın ilk kurulma ve son güncellenme zamanı, sürüm kodu ve SDK sürümü.
- Google Play'in telefonunuza uygulamanın daha yeni bir sürümünü sunup sunmadığı ve o sürümün kodu. SDK bunu Google Play'e sorar;
  Google'ın işlediği veriler: https://developer.android.com/guide/playcore/in-app-updates.
- Hata bildirimleri, yalnız siz gönderirseniz (telefonu sallayarak ya da "Report a bug" düğmesiyle): yazdığınız metin, zaman,
  uygulama ve SDK sürümü, telefonun kullanılabilir belleği, uygulama başlayalı geçen süre, yukarıda sayılan son adımlar ve yalnız
  kutuyu işaretlerseniz uygulama ekranının görüntüsü. Bildirimi uygulamanın geliştiricisi görür. Göndermediğiniz görüntü bildirim
  ekranı kapanınca silinir. Bağlantı yoksa en fazla 5 bildirim telefonda bekler. SDK, sallamayı fark etmek için uygulama öndeyken
  telefonun hareket algılayıcısını okur; ölçtüğü hiçbir şey saklanmaz ve gönderilmez.

İletişim: https://github.com/YeloraStudio/testeloper-sdk/issues
