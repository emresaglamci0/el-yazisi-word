# El Yazısı — Form Verisi (Araştırmacı modu) Tasarımı

Tarih: 2026-12-10 · Durum: onay bekliyor · Bağlı belgeler: v1 (`2026-12-08-el-yazisi-word-design.md`), v2 (`2026-12-09-tasarim-ve-projeler-design.md`)

## 1. Amaç ve neden

Kâğıtla toplanmış anket/ölçek formlarını (Likert ve benzeri işaretlemeli maddeler + demografik sorular)
telefonla tarayıp **SPSS ve R'da doğrudan analiz edilebilecek** bir veri tablosuna (Excel + CSV) dönüştürmek.
Bugün bu veriler elle tek tek bilgisayara giriliyor; bu iş hem uzun sürüyor hem hata üretiyor.

Analiz için kullanılacağı için **doğruluk her şeyden önce gelir**: yanlış okunan tek bir işaret sonuçları
bozar ve fark edilmez. Tasarımın her yerinde "emin değilsen uydurma, işaretle ve kullanıcıya sor" ilkesi geçerli.

Özellik, uygulamanın "yazıyı Word'e çevir" akışını kullanan sıradan kullanıcının karşısına çıkmamalıdır.

## 2. Hedefler / hedef dışı / kaçınılacaklar

**Hedefler**
- Ayarlardan açılan **Araştırmacı modu**; kapalıyken uygulama bugünkü gibi görünür.
- Formun yapısı **ilk kâğıttan önerilir**, kullanıcı onaylar/düzeltir (madde grupları, aralıklar, demografik alanlar).
- Çok sayıda formu **tek seferde tarama**; her form (1 veya daha çok sayfa) bir katılımcı.
- **Şüpheli cevapları işaretleme** ve fotoğrafla yan yana hızlı kontrol/düzeltme.
- Çıktı: **Excel (.xlsx)** — "Veri" ve "Sözlük" sayfaları; ayrıca **CSV**. İstenirse Word tablo çıktısı.
- Gemini kotası: dakikalık sınırda bekleyip devam, günlük sınırda durup bildirme; ücretli anahtarla hızlı okuma.

**Hedef dışı (bu sürüm)**
- Uygulamanın yazdırılabilir form üretmesi (hizalama işaretli form) — sonraki sürüm.
- Ters puanlama, alt ölçek puanı, güvenirlik vb. hesaplar (analiz kullanıcıda).
- SPSS `.sav` / R `.rds` dosyası üretmek (CSV/xlsx yeterli).
- Bir formdaki tablo/ızgara dışı serbest yazı cevaplarını (açık uçlu sorular) okumak.

**Kaçınılacaklar**
- Okunamayan/çift işaretli bir maddeye tahmini değer yazılması.
- Sessizce kayan maddeler (ör. 12. madde 13. sütuna yazılır).
- Sıradan kullanıcının bu özellikle karşılaşıp kafasının karışması.
- Taranmış formların ya da okunan verinin kaybolması.

## 3. Kısıtlar
- v1/v2 kısıtları aynen: maliyet sıfır (ücretsiz katman), Android/Kotlin/Compose, Gemini `gemini-3.5-flash-lite`,
  kurulumlar yalnız D:, tüm metinler `strings.xml`'de ve Türkçe.
- Ücretsiz katman (resmî olmayan ölçümlere göre): ~500 istek/gün, ~10–15 istek/dakika, proje başına;
  günlük kota Türkiye saatiyle ~11:00'de sıfırlanır. Her sayfa bir istek.
- Excel dosyası ek kütüphane olmadan (DocxWriter gibi minimal OOXML) üretilir.

## 4. Yaklaşımlar

| Yol | Karar |
|---|---|
| **İlk kâğıttan şablon önerisi + şablona göre yapılandırılmış okuma (Gemini, JSON şema)** | **Seçildi** — tanım bir kez sabitlenir, her değer şablona göre doğrulanır, kurulum kolay |
| Telefonda klasik OMR | Elendi — önceden hizalama işaretli basılmış form ister; elde serbest formlar var |
| Her kâğıdı şablonsuz serbest okutmak | Elendi — eksik/kayan madde yakalanamaz, doğruluk ilkesine ters |
| Ayrı uygulama / her taramada "yazı mı form mu" sorusu | Elendi — kullanıcı karar verdi: Ayarlar'dan açılan Araştırmacı modu |

## 5. Kullanıcının kararları
- Çıktı SPSS/R analizi için; tablo yapısı "katılımcı = satır, madde = sütun".
- Formun yapısı tanımlı olacak (A), ama tanım **ilk kâğıttan otomatik önerilecek** (1).
- Araştırmacı modu Ayarlar'dan açılır; normal kullanıcı görmez.
- Tek seferde çoklu tarama (2) ve şüpheli cevap kontrolü (3); Excel'de sözlük + CSV (4).
- Demografik alanlar da alınır (B).
- Ölçek aralıkları 5 ile sınırlı değil ve bir formda farklı aralıklar olabilir.
- Kota: dakikalık/günlük ayrımı; Ayarlar'da "Anahtarı değiştir"; ücretli anahtarla paralel okuma;
  README'de otomatik projeye ödeme bağlama notu.
- Yazdırılabilir form (5) sonraki sürüm.

## 6. Tasarım

### 6.1 Akış
```
Ayarlar → [Araştırmacı modu ●]
Projelerim:  [＋ Sayfa tara]  [＋ Form verisi]        (ikinci düğme yalnız mod açıkken)

＋ Form verisi
  → "Bir katılımcının formu kaç sayfa?"  [1] (− +)
  → Google tarayıcısı: bütün formları arka arkaya çek → Bitti
  → İlk formun sayfa(lar)ı okunur → "Formu tanıdım" ekranı (6.2) → [Onayla]
  → Kalan formlar sırayla okunur ("12/30 okunuyor…"), katılımcılar K001, K002 … olur
  → Kontrol ekranı (6.4) → [Excel] [CSV] [Word] [Paylaş]
Form projesi içinde: [＋ Form ekle] (numaralar devam eder), "Formu düzenle" (şablon)
```
- Sayfalar çekim sırasıyla katılımcılara bölünür (k sayfalık formda 1..k → K001, k+1..2k → K002).
  Toplam sayfa k'nın katı değilse son katılımcı "eksik sayfa" uyarısıyla işaretlenir.
- Form projeleri v2 proje listesinde "Form" etiketiyle görünür ve aynı saklama kurallarına (7/30 gün) tabidir.

### 6.2 Şablon (form tanımı)
Önerilen şablon kullanıcıya düzenlenebilir bir liste olarak gösterilir:
```
Formu tanıdım — doğru mu?
 Demografik alanlar
  • yas      "Yaşınız"        Sayı
  • cinsiyet "Cinsiyetiniz"   Seçenek: Kadın / Erkek / Belirtmek istemiyorum
  • sinif    "Sınıfınız"      Seçenek: 9 / 10 / 11 / 12
 Madde grupları
  • m1–m20   aralık 1–5
  • m21–m30  aralık 1–7
 [ Alan ekle ] [ Grup ekle ]                    [ Onayla ]
```
- Şablon türleri: **sayı** (tam sayı, isteğe bağlı min/max), **seçenek** (etiket listesi; Excel'de 1..n kodu,
  sözlükte etiketler), **kısa metin** (en fazla 1 satır; ör. katılımcı no), **madde grubu** (ad öneki, başlangıç–bitiş
  numarası, aralık min–max, isteğe bağlı madde metinleri).
- Değişken adları kısa, ASCII, boşluksuz ve benzersiz (`m1`, `yas`, `cinsiyet`); kullanıcı değiştirebilir;
  geçersiz ad kabul edilmez. Türkçe karakterler otomatik dönüştürülür (`yaş` → `yas`).
- Şablon kâğıttaki **katılımcı/form numarasını** da bulursa ayrı bir "kagit_no" kısa metin alanı olarak önerir.
- Onaydan sonra şablon kilitlenir; değiştirilirse etkilenen alanlar bütün katılımcılarda "yeniden oku" durumuna
  düşer (otomatik yeniden okuma yalnız kullanıcı isterse).

### 6.3 Okuma ve doğrulama
- **Şablon önerisi:** ilk formun sayfaları tek istekte gönderilir; Gemini'den JSON şemaya uygun şablon istenir.
- **Form okuma:** bir katılımcının bütün sayfaları + şablon tek istekte gönderilir (k sayfa = 1 istek);
  Gemini her alan için `{ad, deger, durum}` döner. `durum ∈ {ok, bos, coklu, okunamadi}`.
  Yanıt Gemini'nin yapılandırılmış çıktı (response schema) özelliğiyle zorlanır.
- **Uygulamanın kendi doğrulaması** (yapay zekâya güvenmeden), her değer için:
  - şablonda olmayan alan → yok sayılır; şablondaki eksik alan → `okunamadi`;
  - madde değeri tamsayı değil ya da aralık dışı → `okunamadi`;
  - seçenek şablondaki etiketlerle eşleşmiyor → `okunamadi`;
  - sayı alanı min/max dışı → `supheli` (değer korunur ama sarı).
- **Boş = eksik veri (kullanıcının kararı):** Gemini'nin `bos` dediği (hiç işaret yok) alan şüpheli sayılmaz;
  Excel'e boş hücre yazılır ve kontrol ekranında gri görünür.
- `coklu`, `okunamadi` ve uygulamanın düşürdüğü geçersiz değerler **şüpheli** sayılır; Excel'e **boş** yazılır
  (supheli sayı hariç: değer yazılır, kontrol sayfasında listelenir).
- Okuma kuyruğu, v2'deki tek okuma kuyruğunu kullanır.

### 6.4 Kontrol ekranı
```
 Katılımcılar                      ⚠ 3 formda 5 şüpheli
  K001 ✓ onaylı
  K002 ⚠ 2 şüpheli                (şüpheliler en üstte)
  K003 · bakılmadı
 [ Excel ] [ CSV ] [ Paylaş ]

 K002:
  ┌ sayfa fotoğrafı(ları) — yakınlaştırılabilir, kaydırılabilir ┐
  yas 21  cinsiyet Kadın
  m1 4  m2 [ ] (gri, boş)  m3 [ ]⚠ 2 ve 4  m4 5 …
  hücreye dokun → aralıktaki değerler + "Boş" (seçenek alanında etiketler)
  [ ‹ Önceki ]                     [ Bu form doğru → ]
```
- Durumlar: **onaylı** (kullanıcı "doğru" dedi), **şüpheli var**, **bakılmadı**.
- Kullanıcının değiştirdiği değer bir daha okumayla ezilmez (v2'deki "elle yazılan okunmuş sayılır" ilkesi).
- Dışa aktarmada onaysız/şüpheli form varsa uyarı verilir ama engellenmez.

### 6.5 Çıktılar
- **Excel (.xlsx)**, minimal OOXML (ek kütüphane yok):
  - **Veri**: ilk sütun `katilimci` (K001…), sonra şablon sırasıyla alanlar; sayılar sayı hücresi, boş = boş hücre.
    Son sütun `kontrol` (onaylı / şüpheli var / bakılmadı).
  - **Sözlük**: `degisken`, `soru_metni`, `tur`, `aralik_veya_kodlar` (ör. `1=Kadın; 2=Erkek; 3=Belirtmek istemiyorum`).
  - **Şüpheliler**: `katilimci`, `degisken`, `durum` — analizden önce bakılacak liste.
- **CSV**: yalnız "Veri" sayfası; UTF-8 BOM'lu, ayırıcı **noktalı virgül** (Türkçe Excel'de doğru açılır),
  ondalık yok (tamsayı). Eksik = boş.
- **Word**: Veri tablosu, Times New Roman 14 (v2 kuralı); isteğe bağlı.
- Dosya adı: `elyazisi-veri-YYYYAAGG-SSDD.xlsx/.csv`.

### 6.6 Kota ve hız (bütün uygulama için)
- 429 yanıtındaki kota türüne bakılır (yanıt gövdesinde "PerDay" / "PerMinute" içeren kota kimliği ve
  varsa `retryDelay`):
  - **dakikalık:** kuyruk durmaz; `retryDelay` (yoksa 30 sn) beklenip aynı sayfa yeniden denenir; kullanıcıya
    "kısa bir bekleme…" gösterilir.
  - **günlük:** kuyruk durur; "Bugünkü ücretsiz hakkın doldu, yaklaşık 11:00'de yenilenir" mesajı.
  - tür anlaşılamazsa günlük gibi davranılır (güvenli taraf).
- **Hızlı okuma:** son 10 dakikada hiç dakikalık 429 alınmadıysa kuyruk aynı anda en fazla 4 istek gönderir;
  ilk dakikalık 429'da tek isteğe döner.
- **Ayarlar → "Anahtarı değiştir":** v1'in elle anahtar ekranını açar (ücretli anahtarı yapıştırmak için).
- **README:** "Daha fazla sayfa için" bölümü — otomatik oluşturulan "El Yazisi Okuyucu" projesine Google Cloud'dan
  ödeme hesabı bağlanınca sınırların kalkacağı, tahmini maliyet (~1000 sayfa ≈ 1 $, ölçülmedi).

### 6.7 İnşa edenin kararları (kontrolden gelen sorular)
- **Şablon sayfadan bağımsızdır:** ilk formun bütün k sayfası tek istekte gönderilir, şablon düz bir alan listesidir;
  kontrol ekranı bir katılımcının bütün sayfa fotoğraflarını alt alta gösterir.
- **Veri yapısı:** form projesi, v2 `Project` içinde ayrı bir `form` bölümü taşır: kilitli şablon, katılımcı listesi
  (sayfa kimlikleri, alan değerleri, alan durumları, kullanıcı düzeltmeleri, onay). Metin projeleri değişmez.
- **Sayfa → katılımcı ataması sabittir:** çekim bitince belirlenir; "Form ekle" yalnız sona ekler. Katılımcı (bütün
  sayfalarıyla) silinebilir; numaralar yeniden verilmez (boşluk kalır). `kagit_no` aynı değer iki katılımcıda varsa uyarılır.
- **Şablon değişikliği:** ad/sıra değişikliği yalnız üst bilgidir. Aralık/seçenek değişikliği mevcut değerleri
  telefonda yeniden doğrular (API çağrısı yok; artık geçersiz olan değer şüpheliye düşer, kullanıcı düzeltmesi
  geçersizse o da şüpheliye düşer). Yeni alan/grup eklenirse o alan herkeste "okunmadı" olur ve
  "Eksik alanları oku" düğmesiyle istenirse okunur.
- **Durumlar:** uygulamanın durum kümesi Gemini'ninkinin üst kümesidir (`ok, bos, coklu, okunamadi, supheli,
  kullanici`). `coklu` için Gemini işaretli değerleri liste olarak döner (kontrol ekranında "2 ve 4"). Kullanıcı bir
  hücreyi değiştirince ya da onaylayınca durum `kullanici` olur ve okuma onu ezmez.
- **Seçenek alanları:** etiketler kâğıtta basılı olandan önerilir; basılı değilse kullanıcı şablonda yazar. Gemini
  işaretlenen seçeneğin etiketini döner, kod uygulamada verilir. "Diğer: ____" yalnız "Diğer" seçeneği olarak
  kodlanır; yanına yazılan metin okunmaz (hedef dışı).
- **Kuyruk:** her katılımcının sonucu geldiği anda kaydedilir. Uygulama kapanırsa yarıda kalan okuma kaybolmaz;
  kullanıcı tekrar "Oku"ya basınca yalnız okunmamış katılımcılar sıraya girer. Hızlı okuma durumu yalnız bellekte tutulur.
- **429 ayrıştırma:** gövdedeki kota kimliği ("PerDay"/"PerMinute") ve `retryDelay` aranır; ikisi de toleranslı
  ayrıştırılır, örnek gövdelerle birim testi yazılır; anlaşılmazsa günlük sayılır.
- **Çıktı ayrıntıları:** CSV noktalı virgüllü + tırnaklı (R'da `read.csv2`, SPSS'te ayırıcı ";" seçilerek açılır);
  seçenek sütunu yalnız kod taşır, etiketler Sözlük'te; değişken adları kayıtta benzersizlik için doğrulanır.
- **Saklama ve gizlilik:** form projelerinin fotoğrafları ve verisi birlikte, v2 kurallarıyla silinir; dışa aktarılan
  dosyalar silinmez. "＋ Form verisi" ilk kullanımda bir kez kısa not: "Formlardaki kişisel bilgiler okunmak için
  Google'a gönderilir; mümkünse ad/numara gibi bilgileri kapat."

## 7. Açık riskler
1. Gemini'nin işaret okuma doğruluğu Likert ızgaralarında ölçülmedi (benzer form çalışmalarında %88–97).
   Kontrol ekranı bu yüzden zorunlu bir adım; ilk sürümden sonra gerçek formlarla örnek ölçüm yapılmalı.
2. Ücretsiz kota sayıları resmî değil; gerçek sınır AI Studio'da görülür.
3. Bir katılımcının çok sayfası tek istekte gönderildiğinde istek boyutu büyür (4 MB üstü sayfalar zaten küçültülüyor).
4. Çekim sırası karışırsa (sayfa atlama) katılımcı sayfaları kayar; "eksik sayfa" uyarısı ve kâğıt no alanı bunu yakalamaya yardımcı.

## 8. İnşa edene bırakılanlar
- JSON şemalarının tam biçimi ve komut metinleri (Türkçe, "emin değilsen okunamadi de" vurgulu).
- Ekran yerleşimlerinin ayrıntısı (v2 tasarım diliyle).
- xlsx üretiminin ayrıntısı (paylaşılan dizeler mi satır içi metin mi).
