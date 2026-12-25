# Testeloper Demo: Privacy / Gizlilik

## English

Testeloper Demo is a sample app for testing the Testeloper SDK. It has no accounts and does not ask for your name, e-mail
address or other personal details. What the SDK sends to Testeloper depends on whether the app is paired with a tester.

**Before pairing, on every install**

- **The app opens.** About two seconds after the first screen appears, the SDK sends the app's package name, the SDK version,
  the app's version code and an attestation. This tells Testeloper that the build contains the SDK and opens. It is sent once
  per app and SDK version; if it does not get through, a later start tries again.
- **The app crashes at start.** If the app crashes before its first screen has stayed up for about two seconds, the SDK sends the
  same information plus an install ID and the crash's exception type, message and stack trace. An app that crashes this early
  cannot be paired, so the developer would not hear of it otherwise. It is sent once per app version, right away or on a later
  start. Phones that cannot create an attestation do not send it.

The attestation is a certificate chain made by Android. It shows which app this is, which certificate signed it and the security
state of the phone, so that Testeloper can check that the report comes from the real app. Phones below Android 7 cannot create
one and send the first report without it. The install ID is a random value the SDK creates on this install.

Nothing about how you use the app before pairing is sent, not even after you pair. While the app is running, the SDK keeps the
times of the latest session and the number of screens opened in memory only. When you pair, these are dropped and counting starts
from that moment.

**When you pair**

If you take part in a Testeloper closed test and pair the app from the Testeloper tester app, the SDK sends the pairing code, the
package name, the install ID, the SDK version and an attestation.

**After pairing, to measure that test**

- Sessions: start and end times, how long the app was in front, the number of different screens opened, and the number of
  touches. Where on the screen or on what you touched is not read.
- Crashes and errors the app reports: time, exception type, message, stack trace, the phone's available memory and whether it was
  low, whether the app was in front, and the time since the app started.
- On Android 11 and later, when and why Android closed the app, with Android's description.
- When the app was first installed and last updated, its version code and the SDK version.
- Whether Google Play offers your phone a newer version of the app, and that version's code. The SDK asks Google Play for this;
  what Google handles is described at https://developer.android.com/guide/playcore/in-app-updates.

Contact: https://github.com/YeloraStudio/testeloper-sdk/issues

## Türkçe

Testeloper Demo, Testeloper SDK'sını denemek için örnek bir uygulamadır. Hesap yoktur; adınızı, e-posta adresinizi ya da başka
kişisel bilgilerinizi istemez. SDK'nın Testeloper'a ne gönderdiği, uygulamanın bir testerla eşleşip eşleşmediğine bağlıdır.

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
  azalıp azalmadığı, uygulamanın ön planda olup olmadığı ve uygulama başlayalı geçen süre.
- Android 11 ve sonrasında, Android'in uygulamayı ne zaman ve neden kapattığı, Android'in açıklamasıyla birlikte.
- Uygulamanın ilk kurulma ve son güncellenme zamanı, sürüm kodu ve SDK sürümü.
- Google Play'in telefonunuza uygulamanın daha yeni bir sürümünü sunup sunmadığı ve o sürümün kodu. SDK bunu Google Play'e sorar;
  Google'ın işlediği veriler: https://developer.android.com/guide/playcore/in-app-updates.

İletişim: https://github.com/YeloraStudio/testeloper-sdk/issues
