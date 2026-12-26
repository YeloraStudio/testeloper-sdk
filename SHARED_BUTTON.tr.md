# Basışlarını kendisi bildiren tek ortak düğme

[English](SHARED_BUTTON.md) | Türkçe

Düğme basışlarını saymanın önerilen yolu: uygulamada tek bir ortak düğme sınıfı ya da bileşeni olsun, `Testeloper.tap` çağrısı
yalnız onun içinde bir kez yazılsın. Düğmeyi kullanan yer sadece `statName` ile sabit bir ad verir.

- Uygulamanızda zaten ortak bir düğme varsa yenisini eklemeyin; ona `statName` parametresini ve örneklerde
  `the reporting line` diye işaretli satırı ekleyin.
- Basış, düğmenin kendi işinden hemen önce bildirilir; bu yüzden düğmenin bulunduğu sayfaya yazılır. Sayfa takibi aynı kalır.
- Devre dışı düğme ve adı olmayan düğme bildirim yapmaz. Ayrıntılı düzey kapalıyken `tap` hiçbir şey yapmaz.
- Adı kodda siz yazın: 1 ile 40 karakter (harf, rakam, boşluk, `_ . - /`), oturum başına en fazla 60 farklı düğme. Düğmenin
  üzerindeki yazıdan, çeviri metninden, yazılan metinden ya da içerikten almayın; bunlarda kişisel veri olabilir. Liste
  satırlarındaki düğmeler, satırın kimliği ya da başlığı olmadan tek bir ortak ad kullanır.
- Ortak düğmeyi kullanamayan yerde `tap` çağrısını tıklama kodunun ilk satırına yazın ([tek tek
  çağrılar](SHARED_BUTTON.md#one-off-calls)).
- Üretime çıkmadan önce ortak düğme kalır, yalnız bildirim satırı silinir.

## Hazır kod

Kod ve yorumları İngilizcedir, tek yerde durur: [Android Views](SHARED_BUTTON.md#android-views) (Java ve Kotlin),
[Jetpack Compose](SHARED_BUTTON.md#jetpack-compose), [Flutter](SHARED_BUTTON.md#flutter),
[React Native](SHARED_BUTTON.md#react-native), [Unity](SHARED_BUTTON.md#unity).

## SDK basışları neden kendisi algılamıyor

Bu bilinçli bir seçimdir:

- **Çoğu çatıyı kaçırırdı.** Flutter, Compose ve Unity düğmelerini kendisi çizer, Android orada bir düğme görmez; React Native
  görünümlerinin de genellikle ad olarak kullanılacak bir kimliği yoktur. Yalnız kimliği olan klasik Android Views kapsanırdı.
- **Sayılar yaklaşık olurdu.** Her dokunma basış değildir: parmak düğmeden kayabilir ya da dokunma kaydırma başlatabilir. Klavye
  ve TalkBack basışlarında ise böyle bir dokunma yoktur.
- **Gerekenden fazlasını okurdu.** SDK'nın ekranın neresine dokunulduğunu ve orada hangi görünümün olduğunu okuması gerekirdi.
  Bunu hiç yapmaz; bildiği düğmeler yalnız sizin adlandırdıklarınızdır.

Ortak düğmede bu sorunlar yoktur: buradaki her çatıda, sizin seçtiğiniz adlarla gerçek basışları sayar.
