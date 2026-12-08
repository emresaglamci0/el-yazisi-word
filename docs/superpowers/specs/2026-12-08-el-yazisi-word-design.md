# El Yazısı → Word/PDF Android Uygulaması — Tasarım

Tarih: 2026-12-08 · Durum: onay bekliyor · Proje klasörü: `D:\auto_word`

## 1. Amaç ve neden

Kâğıda yazılmış el yazısının (sınav kâğıdı, ders notu, herhangi bir metin) fotoğrafını çekip
düzenlenebilir bir **Word (.docx)** dosyasına dönüştüren bir Android uygulaması. Aynı içerik
tek dokunuşla **PDF** olarak da kaydedilebilmeli veya paylaşılabilmeli. Tek seferde birden fazla
sayfa işlenebilir ve sayfalar tek bir belgede sırayla birleştirilir.

Uygulamayı kendim ve birkaç arkadaşım kullanacak. Arkadaşlarımın bazıları teknik bilgiye sahip
değil ("PDF ne bilmeyen" kişiler). Kurulum ve kullanım, bir yüksek lisans öğrencisinin
kimseye sormadan yapabileceği kadar basit olmalı.

## 2. Hedefler, hedef dışı olanlar, kaçınılacaklar

**Hedefler**
- Bir veya birden fazla sayfayı kamerayla tarayabilmek ya da galeriden seçebilmek.
- Türkçe el yazısını (ç, ğ, ı, İ, ö, ş, ü dahil) mümkün olduğunca doğru okumak.
- Okunan metni kontrol edip düzeltebilmek, sonra Word veya PDF olarak kaydedip paylaşabilmek.
- Gemini anahtarını edinmenin kullanıcıya düşen kısmı tek bir "Google ile giriş" akışından ibaret olmalı.

**Hedef dışı (v1)**
- iPhone sürümü (Apple geliştirici hesabı yıllık 99 dolar tutuyor, maliyet sıfır kuralına aykırı).
- Play Store'da yayınlama (25 dolar). Uygulama APK dosyası olarak dağıtılacak.
- Sunucu, ortak anahtar veya ortak kota. Her kullanıcı kendi ücretsiz kotasını kullanır.
- Bulut senkronizasyonu, hesap sistemi, belge geçmişinin cihazlar arasında taşınması.
- Kâğıttaki biçimi (tablo, çizim, renk, kenar boşluğu) birebir kopyalamak. Hedef metin ve paragraflar.
- İnternetsiz çalışan model. Bu ayrı bir iş; bkz. §8.

**Kaçınılacaklar** (teknik olarak çalışsa bile başarısızlık sayılır)
- Herhangi bir kullanıcıdan, herhangi bir koşulda ücret alınması.
- Teknik bilgisi olmayan bir arkadaşın kurulumda takılıp vazgeçmesi.
- Okutulan sayfaların ya da düzeltilen metnin, hata veya uygulamanın kapanması yüzünden kaybolması.
- Hata mesajlarında teknik İngilizce. Tüm mesajlar sade Türkçe olmalı.

## 3. Kısıtlar

- Maliyet sıfır: kredi kartı yok, ücretli servis yok, Google Cloud ücretsiz denemesi (300 $) açılmaz.
- Yalnızca Android. Dil Kotlin.
- Geliştirme araçları yalnızca D: sürücüsünde olmalı, C:'ye hiçbir şey kurulmaz. Gerekenlerin hepsi
  zaten kurulu: JDK 17 (`D:\Java\jdk-17.0.21+9`), Android SDK (`D:\Dev\Android\Sdk`, platform 37,
  build-tools 36/37), Android Studio (`D:\Dev\AndroidStudio`). Gradle önbelleği de D:'de tutulmalı
  (`GRADLE_USER_HOME` D:'yi göstermeli).
- Google OAuth uygulaması "Testing" modunda kalır: en fazla 100 kullanıcı, her birinin e-postası
  Google Cloud konsolunda elle eklenir. Girişte "Google bu uygulamayı doğrulamadı" uyarısı çıkar,
  kullanıcı "Devam"a basar.
- Gemini ücretsiz katmanının günlük istek sınırı düşük ve Google tarafından değiştirilebiliyor.
  Uygulama her sayfa için bir istek gönderir. Ücretsiz katmanda gönderilen veriler Google'ın ürün
  geliştirmesinde kullanılabilir. Bu, uygulamada bir kez açıkça söylenir.

## 4. Yaklaşımlar

| Yaklaşım | Artı | Eksi | Karar |
|---|---|---|---|
| **A. Kotlin, Android'e özel** | Belge tarayıcı (ML Kit), Google girişi ve PDF araçları yerleşik; ileride cihaz içi modele geçiş en kolay bu yolla | Yalnızca Android | **Seçildi** |
| B. Flutter | iPhone desteği | iPhone dağıtımı ücretli, bu yüzden avantajı kullanılamıyor; tarayıcı ve OAuth için ek eklenti gerekir | Elendi |
| C. Web uygulaması (PWA) | Kurulum yok, link ile paylaşılır | Kamera ve dosya kaydetme deneyimi zayıf; "Android uygulaması" isteğine uymuyor | Elendi |

**Okuma motoru seçenekleri**
- **Gemini API ücretsiz katman, her kullanıcı kendi anahtarıyla: seçildi.** Ücretsiz seçenekler arasında
  Türkçe el yazısını en iyi okuyan bu.
- Cihaz içi modeller (ML Kit metin tanıma, Tesseract): Türkçe el yazısında zayıflar. Gemma 4/AICore
  yalnızca bazı cihazlarda var ve önizleme aşamasında.
- Azure Read: Türkçe el yazısını desteklemiyor. Google Cloud Vision: kredi kartı istiyor.
- Ortak anahtar ve Firebase vekil: kota herkes arasında paylaşılır ve çabuk dolar. Elendi.

**Anahtar edinme seçenekleri**
- **Otomatik: Google ile giriş yapılır; uygulama kullanıcının hesabında proje açar, Gemini'yi etkinleştirir
  ve anahtar oluşturur. Seçildi.** Masaüstünde denendi ve çalıştı (§6.2).
- Yönlendirmeli elle alma: AI Studio sayfası açılır, kullanıcı anahtarı kopyalar, uygulama panodan alır.
  Bu yol yedek olarak kalır.

## 5. Kullanıcı akışı

```
İlk açılış
  ├─ Tanıtım: "El yazını Word'e çevirir. Ücretsiz. Bir kez Google ile giriş yapman gerekiyor."
  ├─ [Google ile giriş yap] → hesap seç → "doğrulanmadı" uyarısında Devam → izin ver
  ├─ "Hazırlanıyor… (yaklaşık 20 sn)"  → proje, API ve anahtar oluşturulur, anahtar test edilir
  └─ Hazır → Ana ekran
       (otomatik akış başarısız olursa: "Başka yolla dene" → yönlendirmeli elle anahtar alma)

Ana ekran
  ├─ [Sayfa tara]  → belge tarayıcı: çok sayfa, kenar bulma, eğiklik düzeltme, galeriden seçme
  ├─ Taranan sayfalar küçük resimler halinde (sıra değiştir, sil, sayfa ekle)
  └─ [Oku] → her sayfa sırayla okunur, "2/5 okunuyor…"

Kontrol ekranı
  ├─ Her sayfanın metni düzenlenebilir bir kutuda; yanında o sayfanın küçük resmi
  ├─ Okunamayan kelimeler [?] ile işaretlenir
  └─ [Word olarak kaydet]  [PDF olarak kaydet]  [Paylaş]
```

## 6. Tasarım

### 6.1 Bileşenler
- **Arayüz:** Jetpack Compose. Üç ekran var: giriş ve kurulum, sayfalar, kontrol ve dışa aktarma.
- **Tarama:** ML Kit Document Scanner (`play-services-mlkit-document-scanner`). Kamera izni gerekmez;
  çok sayfa ve galeriden seçme desteklenir; çıktı JPEG sayfalardır.
- **Okuma:** `PageReader` adında tek bir arayüz: `suspend fun read(image): String`. v1'de bunun tek
  uygulaması Gemini olacak. İleride cihaz içi model aynı arayüzü uygular, uygulamanın geri kalanı değişmez.
- **Gemini çağrısı:** `generateContent` REST çağrısı, istek başına bir sayfa görseli. Model, inşa
  zamanında ücretsiz katmanda kotası en yüksek olan Flash modeli seçilir. Komut (Türkçe): metni
  olduğu gibi yaz, düzeltme veya yorum ekleme, satır ve paragraf yapısını koru, Türkçe karakterleri
  doğru kullan, okunamayan kelimeye `[?]` koy, yalnızca metni döndür.
- **Word:** Ek kütüphane kullanılmaz. Minimal OOXML (`[Content_Types].xml`, `_rels/.rels`,
  `word/document.xml`) `java.util.zip` ile yazılır. Her satır ya da paragraf bir `<w:p>` olur ve
  sayfalar arasına sayfa sonu konur.
- **PDF:** Android'in `PdfDocument` sınıfı ile A4 sayfa; metin `StaticLayout` ile yerleştirilir.
  Sistem fontu Türkçe karakterleri destekler. PDF, .docx dosyasından dönüştürülmez; aynı metinden
  ayrıca üretilir.
- **Kaydetme ve paylaşma:** Dosya `MediaStore` ile İndirilenler klasörüne kaydedilir, Android'in
  paylaşma menüsü açılır. Dosya adı: `elyazisi-YYYYAAGG-SSDD.docx/.pdf`.
- **Kalıcılık:** Taranan sayfalar ve düzenlenen metin, uygulamanın kendi klasörüne anında yazılır.
  Uygulama kapansa da son çalışma kaybolmaz.
- **Tek belge (kullanıcının kararı):** Belge listesi ya da geçmiş yok. Uygulamada aynı anda tek bir
  çalışma bulunur. Bu çalışma dışa aktarıldıktan sonra da durur. "Yeni belge"ye basılınca "Şu anki
  çalışma silinecek, emin misin?" onayı istenir ve onaydan sonra silinir. Dışa aktarılan Word ve PDF
  dosyaları İndirilenler klasöründe kalıcıdır.

### 6.2 Otomatik anahtar edinme

Masaüstü betiği (`spike/auto_key_spike.py`) 2026-12-08'de bu zinciri gerçek bir hesapta 26 saniyede
çalıştırdı. Android'de aynı HTTP çağrıları yapılır:

1. Google Identity Services `AuthorizationClient.authorize` ile kapsam
   `https://www.googleapis.com/auth/cloud-platform` için erişim jetonu alınır. Uygulamaya istemci
   sırrı gömülmez. Google Cloud projesinde **Android türü** bir OAuth istemcisi gerekir (paket adı
   ve imza SHA-1'i ile).
2. **Önce var olanı ara:** Kullanıcının projeleri listelenir. Görünen adı "El Yazisi Okuyucu" olan
   bir proje varsa, içindeki aynı adlı anahtar okunur (`keys/{id}/keyString`). Böylece uygulama
   yeniden kurulduğunda yeni proje açılmaz; kullanıcının proje kotası sınırlıdır.
3. Proje yoksa: `cloudresourcemanager v3 projects.create` (kimlik: `elyazisi-<rastgele 8 hex>`),
   ardından `serviceusage services.enable generativelanguage.googleapis.com`, ardından
   `apikeys v2 keys.create` çağrılır. Anahtar yalnızca `generativelanguage.googleapis.com` ile
   sınırlanır. Her uzun süren işlem bitene kadar beklenir.
4. **Test:** Gerçek bir `generateContent` çağrısı yapılır (küçük bir metin isteği). Yeni anahtar
   birkaç saniye geçersiz görünebilir; bu yüzden çağrı kısa aralıklarla birkaç kez yeniden denenir.
5. Anahtar, Android Keystore ile şifrelenerek cihazda saklanır.

Uygulamanın OAuth projesi: `elyazisi-uygulama` (External, Testing). Cloud Resource Manager, Service
Usage ve API Keys API'leri bu projede açıktır. Test kullanıcısı olarak şimdilik yalnızca benim
hesabım ekli. Masaüstü istemcisi yalnızca deneme içindi.

**Yedek akış:** "Başka yolla dene" düğmesi AI Studio anahtar sayfasını tarayıcıda açar. Kullanıcı
uygulamaya geri döndüğünde panoda `AIza` ile başlayan bir metin varsa uygulama onu alır ve test
eder. Elle yapıştırma kutusu da bulunur. Her adım ekran görüntüsüyle anlatılır.

### 6.3 Hata durumları (hepsi sade Türkçe)
- **İnternet yok:** "İnternet bağlantısı yok. Sayfaların kaydedildi, bağlanınca tekrar dene."
- **Kota doldu (429):** "Bugünkü ücretsiz hakkın doldu. Yarın sıfırlanır. Okunan sayfalar kaydedildi."
  O ana kadar okunan sayfalar korunur, kalan sayfalar daha sonra okunabilir.
- **Anahtar geçersiz veya silinmiş:** Kullanıcıya bilgi verilir ve kurulum akışına geri dönülür.
- **Test kullanıcısı değil (OAuth `access_denied`):** "Bu hesap henüz eklenmemiş. Uygulamayı
  gönderen kişiden e-postanı eklemesini iste."
- **Tek sayfa başarısız olursa:** Yalnızca o sayfa için "Tekrar oku" gösterilir.

### 6.4 Dağıtım
- Debug imzasıyla değil, D:'de saklanan sabit bir release anahtarıyla imzalı APK üretilir. Bu
  imzanın SHA-1'i Android OAuth istemcisine kaydedilir. İmza değişirse giriş çalışmaz.
- *(İnşa edenin kararı)* Paket adı `app.elyazisi`. Release keystore `D:\auto_word\keystore\release.jks`
  konumunda tutulur, şifresi aynı klasördeki `keystore.properties` dosyasındadır; bu iki dosya
  hiçbir yere yüklenmez. Keystore kaybolursa kurulu tüm kopyalarda giriş bozulur; bu yüzden ilk
  oluşturulduğunda kullanıcıdan ikinci bir yere yedeklemesi istenir.
- *(İnşa edenin kararı)* Android OAuth istemcisini konsolda Claude oluşturur (tarayıcı paneliyle,
  kullanıcının onayıyla). Bu, planın ilk adımlarından biridir; giriş akışı bundan önce test edilemez.
- Arkadaş eklemek için iki adım: (1) e-postasını `elyazisi-uygulama` → Audience → Test users
  listesine ekle, (2) APK'yı gönder. Bilinmeyen kaynaktan kurulum için bir sayfalık Türkçe rehber
  hazırlanır.

## 7. Açık riskler
1. **Daha önce Gemini kullanmamış bir hesap**, proje açma veya anahtar oluşturma sırasında bir
   kullanım şartı onayı isteyebilir. Bu henüz denenmedi. İlk iş, bir arkadaşın hesabıyla denemek.
   Sorun çıkarsa yedek akışa yönlendirilir.
2. **Ücretsiz kota gerçekte ne kadar** belirsiz. Gerçek kotayı ölçmeden "günde X sayfa" sözü verilmez.
3. **Okuma kalitesi** bitişik ve dağınık yazıda düşebilir. Kontrol ekranı bu yüzden zorunlu bir adım.

*(İnşa edenin kararı)* Masaüstü denemesi Android girişini ve "var olan projeyi bulup anahtarını okuma"
adımını test etmedi. Bu yüzden planın ilk işi, yalnızca anahtar zincirini çalıştıran küçük bir Android
denemesidir. Bu deneme hem benim hesabımda hem bir arkadaş hesabında çalıştırılır. Yedek akış her
durumda yapılır, ama ilk sürümü basittir: AI Studio'yu açma, panodan anahtarı alma ve yapıştırma kutusu.
Ekran görüntülü adım adım rehber yalnızca otomatik akış arkadaş hesabında başarısız olursa yapılır.

## 8. İkinci hat: internetsiz model (bu tasarımın kapsamı dışında)
Hedef, Gemini'ye bağımlı olmayan, ücretsiz ve internetsiz bir okuyucu. Aday temel model PaddleOCR'ın
mobil Latin tanıyıcısı. Eğitim sırası genelden özele: sentetik Türkçe el yazısı → genel gerçek veri
(Sabancı tezinin 73 kişilik seti; erişim için yazara yazılacak) → kendi ve arkadaşların yazıları.
Bu ayrı bir tasarım konusu. Bu tasarımla tek bağlantısı `PageReader` arayüzü. Kullanıcı verisi
toplama v1'de yok; ihtiyaç olursa sonradan izinli olarak eklenir.

## 9. İnşa edene bırakılanlar
- Paket adı, minSdk (öneri 26), ikon ve tema.
- Gemini modelinin tam adı ve komutun ince ayarı (birkaç gerçek sayfayla denenerek).
- Uzun işlemlerin bekleme ve yeniden deneme süreleri.
- Ekran düzenlerinin ayrıntısı (§5'teki akışa bağlı kalınarak).
