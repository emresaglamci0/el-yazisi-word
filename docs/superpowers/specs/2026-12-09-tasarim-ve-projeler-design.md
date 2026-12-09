# El Yazısı v2 — Yeni Tasarım, Temalar ve Çoklu Proje

Tarih: 2026-12-09 · Durum: onay bekliyor · Önceki tasarım: `2026-12-08-el-yazisi-word-design.md` (v1, çalışıyor)

Bu belge v1'in **"tek belge"** kararını kaldırır; geri kalan v1 kararları (Gemini, otomatik anahtar, Word/PDF,
Google belge tarayıcısı, maliyet sıfır, Kotlin) aynen geçerlidir.

## 1. Amaç ve neden

v1 çalışıyor ama görünümü Android'in çıplak hazır bileşenleri; kullanıcı "çok kötü" buluyor. Hedef iki şey:

1. **İlk kez açan biri hiç uğraşmadan kullanabilsin.** Ekranda ne yapacağı tek bakışta belli olmalı.
2. **Birden fazla proje.** Kullanıcı aynı anda birkaç iş (ör. bir yazılı, ders notları) üzerinde çalışabilsin;
   projeler telefonda sınırlı süre kalsın ki telefon dolmasın ve unutulan taramalar birikmesin.

Kullanıcı tasarım kararlarını kendisi vermek istiyor: bu belgede "kullanıcının kararı" ile işaretli olanlar
konuşmada onun seçtikleridir; "inşa edenin kararı" işaretlileri sonra onaya sunulur.

## 2. Hedefler / hedef dışı / kaçınılacaklar

**Hedefler**
- Üç tema: Açık (varsayılan), Koyu, Akademik; kullanıcı ayardan seçer, seçim hatırlanır.
- Proje listesi (ana ekran), proje başına sayfa ekleme, okuma, düzeltme, Word/PDF/Paylaş.
- Proje saklama süresi, uzatma ve silinmeden önce bildirim.

**Hedef dışı (v2)**
- Kendi kamera ekranımız, sayfa çevirdikçe otomatik çekim (vFlat tarzı) — kullanıcı istemedi.
- Çizgili/kareli kâğıt çizgisi temizleme (Notebloc tarzı) — yalnız gerçek denemede okuma çizgiler yüzünden
  bozulursa ayrı iş olarak eklenir.
- Bulut yedekleme, projeleri cihazlar arası taşıma, klasör/etiket, arama.
- Kendi seçilebilir renk/yazı tipi; yalnız üç hazır tema.

**Kaçınılacaklar**
- Kullanıcının haberi olmadan projesinin silinmesi (uyarısız silme).
- Ana ekranda birden fazla eşit ağırlıkta ana düğme; ilk açan kişinin "ne yapacağım" diye düşünmesi.
- Reklam, puanlama isteği, abonelik ekranı gibi işi bölen ekranlar.
- Var olan v1 çalışmasının güncellemede kaybolması.

## 3. Kısıtlar
- v1'in tüm kısıtları: maliyet sıfır, Android/Kotlin/Compose, kurulumlar yalnız D:, OAuth test modu.
- minSdk 26. Android 13+ (API 33) bildirim için çalışma anında `POST_NOTIFICATIONS` izni ister.
- Kullanıcının telefonu Samsung; Otomatik Engelleyici APK kurulumunu engelleyebilir (arkadaş rehberine eklenecek).

## 4. Yaklaşımlar

**Kamera**
| Yol | Artı | Eksi | Karar |
|---|---|---|---|
| A. Google belge tarayıcısı (v1'deki) | Kenar bulma, eğiklik düzeltme, çok sayfa, galeri hazır ve cihazda denendi | Kamera ekranı Google görünümünde, temamız uygulanamaz | **Kullanıcının kararı: A** |
| B. Kendi kamera ekranımız (CameraX) | Tamamen bizim temamız | Kenar bulma/kırpma/düzeltme bize kalır; en büyük ve en riskli iş, okuma kalitesini düşürebilir | Elendi |
| C. Temalı kısa ekran + Google tarayıcısı | Tema hissi | Fazladan bir ekran; "hemen kullan" hedefine ters | Elendi |

**Projelerin saklanması:** tek mantıklı yol — her proje ayrı klasör, her projede son değişiklik ve silinme
zamanı kayıtlı; v1'in `WorkStore` yapısı genişletilir.

**Bildirim zamanlaması:** tek mantıklı yol — WorkManager ile günde bir çalışan arka plan işi (ek bağımlılık:
`androidx.work:work-runtime-ktx`, ücretsiz, resmi). Uygulama açılışındaki temizlik de korunur.

## 5. Kullanıcının verdiği kararlar
- Üç tema: Açık, Koyu, Akademik. Palet: beyaz (kâğıt), yeşil (mürekkep), sarı (fosforlu kalem). Onaylı tonlar §6.2.
- Tasarım dili Genius Scan'e yakın: düz, sade, büyük küçük resimli proje kartları.
- İlk açılışta **önce Google ile giriş**, sonra doğrudan proje listesi.
- Kamera: Google belge tarayıcısı (A).
- Eski projelere sayfa eklenebilir.
- Saklama: **son değişiklikten itibaren 7 gün**. Yalnız açıp bakmak süreyi uzatmaz.
- **"Saklamaya devam et"**: her basış kalan süreye 7 gün ekler; kalan süre en fazla 30 gün olur (kademeli).
- Silinmeden **24 saat önce bildirim** gönderilir.
- İndirilenler'e kaydedilen Word/PDF dosyaları hiçbir zaman silinmez.

## 6. Tasarım

### 6.1 Ekranlar ve akış
```
[Giriş]        (yalnız anahtar yoksa) Logo + "El yazını Word'e çevir" + [Google ile giriş yap]
                 + küçük "Başka yolla dene" bağlantısı (v1 yedek yolu)
      ↓
[Projelerim]   Üst: başlık "Projelerim", sağda ⚙
               2 sütun kart ızgarası, en son değişen üstte. Kart: ilk sayfanın küçük resmi, ad,
               "N sayfa", kalan gün etiketi (sarı). Son 24 saatte: sarı "Yarın silinecek".
               Altta tam genişlik büyük düğme: [＋ Sayfa tara] → tarayıcı → yeni proje
               Proje yokken: ortada kısa açıklama ("İlk sayfanı tara") + aynı büyük düğme
      ↓ karta dokun
[Proje]        Üst: geri, proje adı (dokununca yeniden adlandır), ⋮ menü (Sil, Saklamaya devam et)
               Sayfa şeridi/listesi (sırala ↑↓, sil), [＋ Sayfa ekle]
               Ana düğme duruma göre: okunmamış sayfa varsa [Oku], hepsi okunduysa [Word] [PDF] [Paylaş]
               Kalan gün bilgisi + [Saklamaya devam et]
      ↓ sayfaya dokun
[Düzelt]       Sayfanın fotoğrafı üstte (yakınlaştırılabilir), okunan metin altta düzenlenebilir
[Ayarlar ⚙]    Tema seçimi (3 küçük önizleme), anahtar/hesap (çıkış yap = anahtarı sil)
```
- Yeni projenin adı otomatik: `9 Aralık` (aynı gün ikinci proje: `9 Aralık (2)`). *(İnşa edenin kararı)*
- Silme onayı: proje silme ve sayfa silme onay ister. *(İnşa edenin kararı; v1'de sayfa silme onaysızdı)*
- Ana ekrandaki "＋ Sayfa tara" **her zaman yeni proje** açar; bir tarama oturumunda çekilen bütün sayfalar o yeni
  projeye girer. Tarama iptal edilir ya da 0 sayfa dönerse proje oluşmaz. Var olan projeye ekleme yalnız proje
  içindeki "＋ Sayfa ekle" ile olur. *(Kullanıcının kararı)*
- **Okuma sürerken projeden çıkmak:** okuma arka planda (uygulama açıkken) sürer ve sonuçlar doğru projeye yazılır;
  kullanıcı başka bir projeyi açabilir. Aynı anda tek okuma yürür; ikinci bir projede "Oku"ya basılırsa sıraya
  girer. Okunan proje silinirse o okuma iptal edilir. Kota dolunca (429) bütün sıra durur. *(İnşa edenin kararı)*
- "N sayfa" okunmamışlar dahil bütün sayfaları sayar. Proje silmek İndirilenler'deki dosyalara dokunmaz.
- "Çekildi ✓" geri bildirimi Google tarayıcısı içinde olduğundan bizde ek bir şey gerekmez; tarayıcıdan dönünce
  kısa bir "3 sayfa eklendi" mesajı gösterilir.

### 6.2 Temalar (onaylı tonlar)
| Rol | Açık | Koyu | Akademik |
|---|---|---|---|
| Zemin | `#FAF8F2` kâğıt | `#121A16` gece | `#F3EEE3` parşömen |
| Kart/yüzey | `#FFFFFF` | `#1C2620` | `#FBF8F1` |
| Ana renk (düğme) | `#2F6B4F` mürekkep | `#7FC8A0` nane | `#1F4A3A` kara tahta |
| Ana renk üstü yazı | `#FAF8F2` | `#0E1612` | `#F3EEE3` |
| Vurgu (yalnız uyarı/gün/seçim) | `#F2C14E` fosforlu | `#F5CE62` | `#C9A227` varak |
| Yazı | `#1E2A24` | `#ECEADF` | `#22302A` |
| Kenarlık | `#E7E3D6` | `#2A362F` | `#D9CFBA` |
| Yazı tipi | sistem (sans) | sistem (sans) | başlıklar serif, gövde sans |
| Köşe yuvarlaklığı | 16 | 16 | 4–6 |

- Sarı yalnız vurgu: kalan gün etiketi, "yarın silinecek", seçili öğe. Düğme rengi olarak kullanılmaz.
- Akademik serif yazı tipi: lisansı uygun, APK'ya gömülen ücretsiz bir font (ör. Lora veya Merriweather, OFL)
  *(inşa edenin kararı: Lora)*; gömülemezse sistemin serif ailesi.
- Varsayılan tema Açık; ilk açılışta telefonun koyu modu açıksa da Açık başlar *(inşa edenin kararı;
  kullanıcı Ayarlar'dan değiştirir)*.
- Görsel taslaklar: `.superpowers/brainstorm/*/content/temalar.html` (depoya girmez).

### 6.3 Projeler ve saklama
- Her proje: `projects/<id>/project.json` + sayfa görüntüleri. `project.json` içinde: ad, sayfalar (v1 `Page`
  yapısı), `createdAt`, `lastModifiedAt`, `expiresAt`, `notifiedAt`.
- **Değişiklik sayılanlar** (`lastModifiedAt` güncellenir, `expiresAt = max(expiresAt, şimdi + 7 gün)`):
  sayfa ekleme/silme/sıralama, okuma sonucu, metin düzeltme, yeniden adlandırma. Açıp bakmak ve dışa aktarmak sayılmaz.
- **Saklamaya devam et:** `expiresAt = min(expiresAt + 7 gün, şimdi + 30 gün)`. Kalan süre zaten 30 güne
  ulaşmışsa düğme pasif ("En fazla 30 gün"). Süre azaldıkça tekrar basılabilir.
- **Silme:** `expiresAt` geçmiş projeler hem uygulama açılışında hem günlük arka plan işinde silinir.
- **Saat değişikliği koruması:** okunan `expiresAt − şimdi` 30 günü aşıyorsa (telefon saati geri alınmış)
  `şimdi + 30 gün`e çekilir. Saatin ileri alınması ayırt edilemez; bu durumda proje erken silinebilir (kabul edilen risk).
  *(İnşa edenin kararı)*
- Kalan gün gösterimi: `ceil((expiresAt − şimdi)/1 gün)`; 24 saatten az kaldıysa "Yarın silinecek".
- Kayıt güvenliği v1'deki gibi: atomik yazma (geçici dosya + taşıma, fsync), bozuk dosya yedeklenir.

### 6.4 Bildirim
- Günlük WorkManager işi: `expiresAt − şimdi ≤ 24 saat` ve `notifiedAt` boş olan her proje için bir bildirim:
  "**‘<ad>’ yarın silinecek.** Saklamak için dokun." Dokununca o proje açılır.
- Bildirim gönderilince `notifiedAt` yazılır; süre uzatılırsa `notifiedAt` temizlenir (tekrar uyarılabilir).
- Bildirime dokunulduğunda proje artık yoksa (bu arada silinmiş) proje listesi açılır ve kısa bir
  "Bu proje silinmiş" mesajı gösterilir. *(İnşa edenin kararı)*
- Bildirim izni (Android 13+): kullanıcı **ilk projesini oluşturduğunda** (tarayıcıdan döndükten sonra) bir kez istenir, kısa açıklamayla
  ("Projen silinmeden önce haber verelim mi?"). Reddedilirse uygulama çalışmaya devam eder; uyarı yalnız kartta görünür.
  *(İnşa edenin kararı)*
- Arka plan işi telefon tarafından geciktirilebilir; bu yüzden bildirim "24 saat önce" değil "son 24 saat içinde
  bir kez" garantilidir. *(Platform kısıtı)*

### 6.5 v1'den geçiş
- Güncellemede v1'in `current/` klasöründe sayfa varsa, bu çalışma "Önceki çalışma" adlı bir projeye taşınır
  (`createdAt = lastModifiedAt = şimdi`, `expiresAt = şimdi + 7 gün`). Taşıma bir kez yapılır: önce proje
  klasörü eksiksiz yazılır, sonra `current/` silinir; yarıda kalırsa bir sonraki açılışta yeniden denenir. Kayıp olmaz.
  *(İnşa edenin kararı)*
- Kayıtlı anahtar (KeyVault) aynen kullanılır; kullanıcı yeniden giriş yapmaz.

### 6.6 Dokunulmayanlar
Gemini okuyucu, anahtar zinciri, Google girişi, Word/PDF yazıcıları ve dışa aktarma v1'deki gibi kalır;
yalnız proje bazlı çağrılır.

## 7. Açık riskler
1. Samsung'un pil tasarrufu arka plan işini geciktirebilir; bildirim geç gelebilir (kart uyarısı yedektir).
2. Akademik temanın serif fontu APK boyutunu biraz büyütür (~200–400 KB).
3. Google tarayıcısının ekranı temamızla uyumsuz görünür (bilinçli seçim).

## 8. İnşa edene bırakılanlar
- Bileşenlerin tam ölçüleri, boşluklar, ikonlar (Material Symbols), animasyonlar.
- Kart ızgarasının küçük resim üretimi ve önbelleği.
- WorkManager iş adı, saat ve kısıtları.
