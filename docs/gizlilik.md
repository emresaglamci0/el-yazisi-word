# El Yazısı – Gizlilik Politikası

Son güncelleme: 10 Aralık 2026

**El Yazısı**, kâğıttaki el yazısını tarayıp Word veya PDF dosyasına çeviren ücretsiz bir Android uygulamasıdır. Bu sayfa, uygulamanın hangi veriyi nasıl kullandığını açıklar.

## Hangi veriler işlenir?

- **Taranan sayfa görüntüleri:** Yazıyı okumak için Google Gemini API'ye gönderilir. Gönderim, kullanıcının kendi Gemini API anahtarıyla yapılır. Google bu verileri [Gemini API kullanım koşullarına](https://ai.google.dev/gemini-api/terms) göre işler. Ücretsiz kullanımda Google bu verileri ürünlerini geliştirmek için kullanabilir.
- **Araştırmacı modunda form görüntüleri:** Anket ve ölçek formlarının görüntüleri (kişisel veri içerebilir) aynı şekilde Google Gemini API'ye gönderilir. Taramadan önce isim ve numaraların kapatılması önerilir.
- **Google hesabı izni:** "Google ile giriş" yapıldığında uygulama, kullanıcının kendi Google hesabında bir proje oluşturur ve buna bağlı bir Gemini API anahtarı üretir. Bu izin yalnızca bu iş için kullanılır.
- **API anahtarı:** Yalnızca kullanıcının telefonunda, şifreli olarak saklanır.
- **Projeler (görüntüler ve metinler):** Yalnızca telefonda saklanır. Son değişiklikten 7 gün sonra (uzatıldıysa en fazla 30 gün sonra) otomatik olarak silinir.
- **Word ve PDF dosyaları:** Telefonun İndirilenler klasörüne kaydedilir. Bu dosyaları uygulama silmez, yönetimi kullanıcıdadır.

## Neler yapılmaz?

- Geliştiricinin bir sunucusu yoktur. Veriler geliştiriciye gönderilmez.
- Reklam, analiz veya kullanıcı takibi yapılmaz.
- Veriler satılmaz ve üçüncü kişilerle paylaşılmaz (yalnızca okuma için Google Gemini'ye gönderilir).

## Verilerin silinmesi

- Projeler uygulama içinden istenildiği an silinebilir.
- Uygulama kaldırıldığında telefondaki bütün veriler silinir.
- Google hesabında oluşturulan "El Yazisi Okuyucu" projesi, [Google Cloud konsolundan](https://console.cloud.google.com/) silinebilir.

## İletişim

Sorular için: [GitHub sayfası](https://github.com/emresaglamci0/el-yazisi-word/issues)
