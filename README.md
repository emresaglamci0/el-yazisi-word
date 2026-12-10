# El Yazısı → Word

Kâğıda el yazısıyla yazılmış metni telefonla tarayıp birkaç dokunuşla **Word** veya **PDF** dosyasına çeviren, ücretsiz bir Android uygulaması.

## Ne işe yarar?

**Yapay zekâyla çalışırken maliyeti düşürür.** El yazısı bir sayfanın fotoğrafını yapay zekâya gönderdiğinizde, model işe önce görseli çözmekle, yani yazıyı okumakla başlar. Bu ek bir iş yükü ve maliyettir. Aynı sayfayla birkaç kez çalıştığınızda bu işlem her seferinde baştan yapılır. Bu uygulama yazıyı bir kez metne çevirir. Sonra elinizde düzenlenebilir bir metin olur ve onu istediğiniz kadar kullanabilirsiniz.

**Günlük hayata pratiklik katar.** Bir notu, bir formu ya da bir sayfa yazıyı **acilen Word'e** aktarmanız gerektiğinde sayfanın fotoğrafını çekmeniz yeterli. Kısa sürede düzenlenebilir bir belgeniz olur.

## Özellikler

- 📷 **Tarama:** Kamera uygulamanın içinden açılır. Kâğıdın kenarlarını otomatik bulur, eğikliği düzeltir ve aynı anda birden fazla sayfa çekmenize izin verir.
- ✍️ **Türkçe el yazısını okuma:** Okuma Google Gemini ile yapılır; ç, ğ, ı, İ, ö, ş, ü harflerini tanır. Okunamayan kelimeler `[?]` ile işaretlenir.
- 🔍 **Düzeltme:** Sayfanın fotoğrafı ile okunan metin aynı ekranda görünür, metni elle düzeltebilirsiniz.
- 📄 **Dışa aktarma:** Word ve PDF dosyaları Times New Roman 14 punto olarak oluşturulur, İndirilenler klasörüne kaydedilir ya da paylaşılır.
- 🗂️ **Projeler:** Birden fazla projeyle çalışabilirsiniz. Projeler telefonda son değişiklikten itibaren 7 gün saklanır, istenirse bu süre 30 güne kadar uzatılır. Silinmeden bir gün önce bildirim gelir.
- 🎨 **Üç tema:** Açık, Koyu ve Akademik.
- 💸 **Ücretsiz:** Her kullanıcı kendi ücretsiz Gemini kotasını kullanır. Anahtar, Google ile giriş yapıldığında otomatik alınır.

## Gizlilik

Sayfa görüntüleri okunmak için Google Gemini'ye gönderilir. Ücretsiz kullanımda Google bu verileri ürünlerini geliştirmek için kullanabilir. Kişisel bilgi içeren belgeleri taramadan önce bunu göz önünde bulundurun.

## Kurulum

Uygulama yalnızca Android'de çalışır ve şu an Play Store'da değildir. Kurulum adımları için [docs/ARKADAS-KURULUM.md](docs/ARKADAS-KURULUM.md) dosyasına bakın. Google ile giriş yapabilmek için e-postanızın test kullanıcısı olarak eklenmiş olması gerekir.

## Teknik

Kotlin · Jetpack Compose · Google ML Kit Belge Tarayıcı · Gemini API · WorkManager

## Yol haritası

- İnternet olmadan çalışan, Türkçe el yazısı için eğitilmiş açık kaynak bir model
