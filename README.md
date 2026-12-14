<p align="center"><img src="docs/logo.png" alt="El Yazısı logosu" width="160"></p>

# El Yazısı → Word

Kâğıda el yazısıyla yazılmış metni telefonla tarayıp birkaç dokunuşla **Word** veya **PDF** dosyasına çeviren, ücretsiz bir Android uygulaması.

<p align="center">
  <a href="https://github.com/emresaglamci0/el-yazisi-word/releases/latest/download/elyazisi.apk"><b>📥 Uygulamayı indir (elyazisi.apk)</b></a>
  <br>
  <sub>Android · ücretsiz · kurulum adımları aşağıda, <a href="#kurulum">Kurulum</a> bölümünde</sub>
</p>

## Ne işe yarar?

**Yapay zekâyla çalışırken maliyeti düşürür.** El yazısı bir sayfanın fotoğrafını yapay zekâya gönderdiğinizde, model işe önce görseli çözmekle, yani yazıyı okumakla başlar. Bu ek bir iş yükü ve maliyettir. Aynı sayfayla birkaç kez çalıştığınızda bu işlem her seferinde baştan yapılır. Bu uygulama yazıyı bir kez metne çevirir. Sonra elinizde düzenlenebilir bir metin olur ve onu istediğiniz kadar kullanabilirsiniz.

**Günlük hayata pratiklik katar.** Bir notu, bir formu ya da bir sayfa yazıyı **acilen Word'e** aktarmanız gerektiğinde sayfanın fotoğrafını çekmeniz yeterli. Kısa sürede düzenlenebilir bir belgeniz olur.

## Özellikler

- 📷 **Tarama:** Kamera uygulamanın içinden açılır. Kâğıdın kenarlarını otomatik bulur, eğikliği düzeltir ve aynı anda birden fazla sayfa çekmenize izin verir.
- ✍️ **Türkçe el yazısını okuma:** Okuma Google Gemini ile yapılır; ç, ğ, ı, İ, ö, ş, ü harflerini tanır. Okunamayan kelimeler `[?]` ile işaretlenir.
- 🔍 **Düzeltme:** Sayfanın fotoğrafı ile okunan metin aynı ekranda görünür, metni elle düzeltebilirsiniz.
- 📄 **Dışa aktarma:** Word ve PDF dosyaları Times New Roman 14 punto olarak oluşturulur, İndirilenler klasörüne kaydedilir ya da paylaşılır.
- 🗂️ **Projeler:** Birden fazla projeyle çalışabilirsiniz. Projeler telefonda son değişiklikten itibaren 7 gün saklanır, istenirse bu süre 30 güne kadar uzatılır. Silinmeden bir gün önce bildirim gelir.
- 📊 **Araştırmacı modu:** Ayarlar'dan açılır. Kâğıt anket ve ölçek formlarını tarayıp SPSS ya da R'da açılabilen Excel ve CSV dosyasına çevirir. Şüpheli cevaplar kontrol için işaretlenir.
- 🎨 **Üç tema:** Açık, Koyu ve Akademik.
- 💸 **Ücretsiz:** Her kullanıcı kendi ücretsiz Gemini kotasını kullanır. Anahtar, Google ile giriş yapıldığında otomatik alınır.

## Daha fazla sayfa için

Ücretsiz kota tahminen günde yaklaşık 500 sayfa kadardır. Bu rakam resmî değil, tahmindir; güncel limiti [AI Studio](https://aistudio.google.com/rate-limit) sayfasından görebilirsiniz. Günlük kota tahminen yaklaşık 11:00'de (kış saati; yaz saatinde 10:00) yenilenir.

Daha fazlası gerekirse:

1. [Google Cloud konsolunda](https://console.cloud.google.com/) "El Yazisi Okuyucu" projesine bir ödeme hesabı bağlayın.
2. Ya da ücretli bir anahtarı uygulamada Ayarlar → **Anahtarı değiştir** ile yapıştırın.

Maliyet kabaca 1000 sayfa için 1 $ civarıdır. Bu da ölçülmüş bir değer değil, tahmindir.

## Gizlilik

Sayfa görüntüleri okunmak için Google Gemini'ye gönderilir. Ücretsiz kullanımda Google bu verileri ürünlerini geliştirmek için kullanabilir. Kişisel bilgi içeren belgeleri taramadan önce bunu göz önünde bulundurun.

## Kurulum

Uygulama yalnızca Android'de çalışır ve şu an Play Store'da değildir. Uygulama dosyasını **[buradan indirin (elyazisi.apk)](https://github.com/emresaglamci0/el-yazisi-word/releases/latest/download/elyazisi.apk)**.

**Samsung telefonunuz varsa önce:** Ayarlar → Güvenlik ve gizlilik → **Otomatik Engelleyici**'yi kapatın. Açıksa telefon kurulumu engelleyebilir. Kurulum bitince tekrar açabilirsiniz.

1. `elyazisi.apk` dosyasına dokunun (WhatsApp'ta ya da İndirilenler'de).
2. Telefon "Bu kaynaktan yüklemeye izin ver" diye sorarsa **İzin ver**'e dokunup geri dönün.
3. **Yükle**'ye dokunun. Play Protect uyarı verirse **Yine de yükle**'ye dokunun. Bitince **Aç**'a dokunun.
4. **Google ile giriş yap**'a dokunun ve Google hesabınızı seçin.
5. "Google bu uygulamayı doğrulamadı" uyarısı çıkarsa sol alttaki **Gelişmiş**'e (Advanced), sonra en alttaki **El Yazısı'na git (güvenli değil)** bağlantısına dokunun. Uygulama Google'ın doğrulamasından geçmediği için bu uyarı çıkar; güvenlik sorunu değildir.
6. İstenen izinlere **İzin ver** deyin.
7. Yaklaşık 20 saniye bekleyin; uygulama kendini hazırlıyor.
8. **Sayfa tara**'ya dokunun. Hepsi bu.

**Sorun olursa**

- Giriş olmuyorsa: internet bağlantınızı kontrol edip tekrar deneyin.
- "Günlük limit doldu" gibi bir uyarı çıkarsa: ertesi gün tekrar deneyin.
- Başka bir hata olursa: **Başka yolla dene**'ye dokunup ekrandaki adımları izleyin.

## Teknik

Kotlin · Jetpack Compose · Google ML Kit Belge Tarayıcı · Gemini API · WorkManager

## Yol haritası

- İnternet olmadan çalışan, Türkçe el yazısı için eğitilmiş açık kaynak bir model
