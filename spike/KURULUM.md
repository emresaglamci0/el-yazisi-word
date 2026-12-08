# Otomatik anahtar denemesi: tek seferlik Google Cloud kurulumu

Bu ayarları yalnız sen, bir kez yaparsın. Uygulamanın "Google ile giriş" kimliği bu ayarlardan oluşur.
Arkadaşların bu adımları hiç görmez.

1. https://console.cloud.google.com adresine git. Üstteki proje seçiciden **New Project** aç.
   Ad: `elyazisi-uygulama`. Kart istemez, ücretsiz.
2. Bu projede üç API'yi etkinleştir. **APIs & Services → Library** bölümünde her birini arat ve **Enable**'a bas:
   - Cloud Resource Manager API
   - Service Usage API
   - API Keys API
3. **Google Auth Platform → Branding** (eski adı OAuth consent screen) bölümüne git. **Get started**'a bas.
   - Uygulama adı: `El Yazisi Okuyucu`. Destek e-postası: kendi adresin.
   - Audience: **External**.
4. **Audience → Test users → Add users** yolundan kendi Gmail adresini ekle.
   Arkadaşlarını da sonra buraya eklersin (en fazla 100 kişi).
5. **Clients → Create client** yolunu izle. Tür: **Desktop app**, ad: `spike`.
   Oluşunca **Download JSON**'a bas. İndirilen dosyayı `D:\auto_word\spike\client_secret.json` adıyla kaydet.
   Bu dosya gizlidir, kimseyle paylaşma.
6. Denemeyi çalıştır:

   ```powershell
   py -3 D:\auto_word\spike\auto_key_spike.py D:\auto_word\spike\client_secret.json
   ```

   Tarayıcıda Google girişi açılır. "Google bu uygulamayı doğrulamadı" uyarısı çıkarsa **Continue**'ya bas.
   Sonra izin ver.

Başarılı olursa betik sırayla şunları yapar: hesabında `elyazisi-xxxx` adlı yeni bir proje açar,
Gemini API'yi o projede etkinleştirir, bir anahtar oluşturur ve anahtarı test eder.
Ekranda "TEST OK" yazar. Hata olursa çıktıyı olduğu gibi bana yapıştır.
