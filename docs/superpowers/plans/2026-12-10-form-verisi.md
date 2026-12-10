# Form Verisi (Araştırmacı modu) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Kâğıt anket/ölçek formlarını tarayıp şablona göre okuyarak SPSS/R'a hazır Excel + CSV veri tablosu üretmek; ayrıca bütün uygulamada Gemini kotasında dakikalık/günlük ayrımı ve ücretli anahtarla hızlı okuma.

**Architecture:** Form alanı saf Kotlin bir `form` paketinde (model, doğrulama, değişken adları, sayfa bölme) — JVM testleriyle sınanır. Gemini'ye yapılandırılmış JSON istenir (`read/GeminiFormReader`). Okuma kuyruğu `AppViewModel`'den `ui/ReadQueue.kt`'ye ayrılır ve hem metin hem form projelerini okur. Form verisi v2 `Project` içinde isteğe bağlı `form` alanında durur; metin projeleri değişmez.

**Tech Stack:** Kotlin 2.4.21, Compose, kotlinx-serialization, coroutines, mevcut `Http`/`FakeHttp`, minimal OOXML (ek kütüphane yok), JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-10-form-verisi-design.md` (v1/v2 belgeleri de geçerli)

## Global Constraints

- Maliyet sıfır; yeni bağımlılık yok; kurulumlar yalnız D: (`JAVA_HOME=D:/Java/jdk-17.0.21+9`).
- Kullanıcıya görünen bütün metinler Türkçe ve `res/values/strings.xml` içinde.
- Doğruluk önce: emin olunmayan değer **asla uydurulmaz**; şüpheli → boş hücre (aralık dışı sayı hariç: değer korunur, şüpheli listelenir).
- **Boş = eksik veri:** Gemini `bos` dediği alan şüpheli değildir, Excel'e boş yazılır, kontrol ekranında gri görünür.
- Şüpheli durumlar: `COKLU`, `OKUNAMADI`, `SUPHELI`. Kullanıcının elle verdiği değer (`KULLANICI`) okuma ile ezilmez.
- Değişken adları: küçük harf ASCII, `[a-z][a-z0-9_]*`, benzersiz; Türkçe harfler `ç→c ğ→g ı→i İ→i ö→o ş→s ü→u`.
- Katılımcı kimliği `K001`, `K002`…; sayfa→katılımcı ataması çekim bitince sabittir; numaralar yeniden verilmez.
- CSV: UTF-8 BOM, ayırıcı `;`, satır sonu `\r\n`, `;` `"` veya satır sonu içeren değer çift tırnaklı (`"` → `""`).
- Dosya adları: `elyazisi-veri-YYYYAAGG-SSDD.xlsx` / `.csv` / `.docx`.
- Form projeleri v2 saklama kurallarına tabi (7/30 gün); dışa aktarılan dosyalar silinmez.
- Model `gemini-3.5-flash-lite`; `thinkingBudget` gönderilmez.

## Review Focus

1. **Gemini şablon dışı/eksik/aralık dışı/tamsayı olmayan değer döner** (`"4.0"`, `"IV"`, `"6"` 1–5'te, eksik `m7`): uygulama şablona göre `OKUNAMADI` yapar, uydurmaz. Test: Task 2 `rejectsOutOfTemplateValues`.
2. **Dakikalık 429 büyük taramanın ortasında:** kuyruk durmaz, bekleyip aynı formu yeniden dener; "yarın" mesajı çıkmaz. Test: Task 1 `minuteLimitWaitsAndRetries`.
3. **Sayfa sayısı form sayfasının katı değil** (2 sayfalık formda 7 sayfa): son katılımcı `eksikSayfa=true`. Test: Task 2 `oddPageCountMarksLastIncomplete`.
4. **Metin alanında `;`, `"`, satır sonu, Türkçe harf:** CSV ve xlsx bozulmaz. Test: Task 4 `csvQuotesSpecialChars`, `xlsxEscapesAndKeepsTurkish`.
5. **"yaş" ve "yas" gibi çakışan adlar / `m1` grubu ile `m1` alanı:** adlar benzersizleştirilir. Test: Task 2 `varNamesAreUniqueAscii`.

---

### Task 1: Kota ayrımı ve okuma kuyruğunun ayrılması

**Files:**
- Modify: `read/PageReader.kt` (ReadError'a ekle), `read/GeminiPageReader.kt`, `ui/AppViewModel.kt`
- Create: `read/RateLimit.kt`, `ui/ReadQueue.kt`
- Test: `test/.../read/RateLimitTest.kt`, `test/.../ui/ReadQueueTest.kt` (+ mevcut `AppViewModelTest` geçmeye devam eder)

**Interfaces:**
- Produces:
  - `ReadError.RateLimited(val retryAfterMs: Long) : ReadError` (dakikalık); `ReadError.QuotaExceeded` artık yalnız **günlük**.
  - `fun classify429(body: String): ReadError` (`read/RateLimit.kt`): gövdede `PerDay` → `QuotaExceeded`; `PerMinute` → `RateLimited(retryDelay ms; "retryDelay": "17s" / "1.5s" ayrıştırılır; yoksa 30_000)`; ikisi de yoksa `QuotaExceeded`. `GeminiPageReader.read` ve Task 3'ün okuyucusu 429'da bunu fırlatır.
  - `class ReadQueue(scope: CoroutineScope, io: CoroutineDispatcher, now: () -> Long, sleep: suspend (Long) -> Unit = { delay(it) })`: iş birimi `ReadJob(projectId: String, itemIds: List<String>, read: suspend (itemId: String) -> Unit)`. Davranış: projeler sırayla; bir proje içindeki item'lar "hızlı modda" en fazla **4** eşzamanlı, değilse 1. Hızlı mod: son dakikalık 429'dan beri **10 dakika** geçtiyse (başlangıçta açık). `RateLimited` → hızlı mod kapanır, `sleep(retryAfterMs, en az 1 sn, en fazla 120 sn)` sonra aynı item yeniden; `QuotaExceeded`/`NoInternet`/`InvalidKey` → bütün kuyruk durur ve hata `onStop(ReadError)` ile bildirilir; diğer hatalar `read` içinde ele alınır. Durum: `readingProjectId`, `queued`, `progress (done,total)`, `waiting: Boolean` (dakikalık beklemede) `StateFlow` ile.
  - `AppViewModel` mevcut metin okumayı `ReadQueue` üzerinden yapar; `UiState`'e `waiting: Boolean` eklenir.
- `strings.xml`: `kisa_bekleme`="Kısa bir bekleme… (ücretsiz dakikalık sınır)", `msg_quota` metni = "Bugünkü ücretsiz hakkın doldu. Yaklaşık 11:00'de yenilenir. Okunanlar kaydedildi."

- [ ] **Step 1: Başarısız testleri yaz** — `RateLimitTest`: `perDayIsQuota`, `perMinuteWithRetryDelay` (`"retryDelay": "17s"` → 17_000), `perMinuteWithoutDelayDefaults30s`, `unknownIsQuota`. `ReadQueueTest` (sahte sleep ile): `minuteLimitWaitsAndRetries` (ilk çağrı RateLimited(5000), ikincisi başarılı → `sleep(5000)` bir kez, item bir kez daha denendi, kuyruk durmadı), `dailyLimitStopsQueue`, `fastModeRunsUpTo4Concurrently` (eşzamanlı en fazla 4 gözlenir), `afterMinuteLimitRunsSerially`, `fastModeReturnsAfter10Minutes`.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest` → yeni testler FAIL.
- [ ] **Step 3:** Yaz; `AppViewModel` okuma kodunu `ReadQueue`'ya taşı (davranış aynı; v2 testleri geçmeli).
- [ ] **Step 4:** Bütün testler PASS.
- [ ] **Step 5:** Commit `feat: dakikalik/gunluk kota ayrimi ve hizli okuma kuyrugu`.

### Task 2: Form alan modeli, doğrulama, değişken adları, sayfa bölme

**Files:**
- Create: `form/FormModel.kt`, `form/FormRules.kt`, `form/VarNames.kt`
- Modify: `work/Project.kt` (`val form: FormData? = null` eklenir)
- Test: `test/.../form/FormRulesTest.kt`, `test/.../form/VarNamesTest.kt`

**Interfaces:**
- Produces (hepsi `@Serializable`, paket `app.elyazisi.form`):
  - `enum class FieldType { LIKERT, NUMBER, CHOICE, TEXT }`
  - `data class FormField(val name: String, val label: String = "", val type: FieldType, val min: Int? = null, val max: Int? = null, val options: List<String> = emptyList())`
  - `data class ItemGroup(val prefix: String, val from: Int, val to: Int, val min: Int, val max: Int, val labels: List<String> = emptyList())` → `fun fields(): List<FormField>` (`prefix+n`, LIKERT, min/max, label = labels[i] ya da "")
  - `data class FormTemplate(val fields: List<FormField> = emptyList(), val groups: List<ItemGroup> = emptyList())` → `fun allFields(): List<FormField>` (önce `fields`, sonra grupların alanları sırayla)
  - `enum class CellStatus { OK, BOS, COKLU, OKUNAMADI, SUPHELI, KULLANICI, OKUNMADI }`; `val CellStatus.suspicious get() = this in setOf(COKLU, OKUNAMADI, SUPHELI)`
  - `data class Cell(val value: String? = null, val status: CellStatus = CellStatus.OKUNMADI, val alternatives: List<String> = emptyList())`
  - `data class Participant(val id: String, val pageIds: List<String>, val cells: Map<String, Cell> = emptyMap(), val approved: Boolean = false, val read: Boolean = false, val incompletePages: Boolean = false)`
  - `data class FormData(val pagesPerForm: Int, val template: FormTemplate? = null, val participants: List<Participant> = emptyList(), val nextNumber: Int = 1, val privacyNoted: Boolean = false)`
  - `data class RawCell(val name: String, val value: String?, val status: String, val values: List<String> = emptyList())` (Gemini'den gelen ham hücre; `status ∈ ok|bos|coklu|okunamadi`)
- `FormRules.kt`:
  - `fun splitIntoParticipants(pageIds: List<String>, pagesPerForm: Int, startNumber: Int): List<Participant>` (sabit sırayla; son grup eksikse `incompletePages = true`; id `"K%03d"`)
  - `fun validate(template: FormTemplate, raw: List<RawCell>): Map<String, Cell>` — kurallar: şablonda olmayan ad yok sayılır; eksik ad → `OKUNAMADI`; `bos` → `BOS` (değer null); `coklu` → `COKLU` (değer null, `alternatives = values`); `okunamadi` → `OKUNAMADI`; `ok` ise türe göre: LIKERT tamsayı ve [min,max] içinde → `OK`, değilse `OKUNAMADI`; NUMBER tamsayı değilse `OKUNAMADI`, min/max dışıysa `SUPHELI` (değer korunur); CHOICE seçenek etiketiyle büyük/küçük harf ve baştaki/sondaki boşluk duyarsız eşleşirse değer = etiket `OK`, değilse `OKUNAMADI`; TEXT boş değilse `OK` (tek satıra indirgenir).
  - `fun revalidate(template: FormTemplate, cells: Map<String, Cell>): Map<String, Cell>` — telefonda yeniden doğrulama (API yok): `OK`/`KULLANICI`/`SUPHELI` değerleri yeni şablona göre kontrol edilir, geçersizse `SUPHELI` (KULLANICI) ya da `OKUNAMADI`; şablonda yeni alan varsa `OKUNMADI`; artık olmayan alan silinir.
  - `fun exportValue(field: FormField, cell: Cell?): String?` — `OK`/`KULLANICI`/`SUPHELI` → değer (CHOICE için kod `options.indexOf(label)+1`), diğerleri → null.
  - `fun duplicatePaperNumbers(participants: List<Participant>, fieldName: String = "kagit_no"): Set<String>` (aynı değer birden fazla katılımcıda)
- `VarNames.kt`: `fun toVarName(raw: String): String` (Global Constraints kuralı; boşsa `"v"`; rakamla başlarsa `"v_"` öneki); `fun uniqueNames(names: List<String>): List<String>` (çakışanlara `_2`, `_3`…; sıra korunur).

- [ ] **Step 1: Başarısız testleri yaz** — `FormRulesTest`: `splitsByPagesPerForm` (6 sayfa, 2'li → K001..K003), `oddPageCountMarksLastIncomplete` (7 sayfa, 2'li → K004 `incompletePages`), `numberingContinuesFromStart` (start 31 → K031), `validLikertIsOk`, `blankIsBosNotSuspicious` (`BOS.suspicious == false`), `cokluKeepsAlternatives`, `rejectsOutOfTemplateValues` ("4.0", "IV", 1–5'te "6", eksik alan → `OKUNAMADI`; şablon dışı ad yok sayılır), `numberOutOfRangeIsSupheliAndKeepsValue`, `choiceMatchesLabelCaseInsensitive`, `revalidateNarrowedRangeFlags` (1–7 → 1–5: değer 6 `OK` → `OKUNAMADI`, `KULLANICI` 6 → `SUPHELI`), `revalidateNewFieldIsOkunmadi`, `exportValueCodesChoice` (`["Kadın","Erkek"]`, "Erkek" → "2"), `exportValueBlankForSuspicious`, `duplicatePaperNumbersFound`. `VarNamesTest`: `varNamesAreUniqueAscii` (`toVarName("Yaşınız") == "yasiniz"`, `"İl/İlçe" → "il_ilce"`, `"1. soru" → "v_1_soru"`, `uniqueNames(["yas","yas","m1","m1"]) == ["yas","yas_2","m1","m1_2"]`).
- [ ] **Step 2:** FAIL. **Step 3:** yaz; `Project`'e `form` alanı ekle (eski project.json dosyaları `form` olmadan okunabilmeli: `ProjectStoreTest` geçmeli). **Step 4:** PASS.
- [ ] **Step 5:** Commit `feat: form veri modeli ve dogrulama kurallari`.

### Task 3: Gemini form okuyucu

**Files:**
- Create: `read/GeminiFormReader.kt`
- Test: `test/.../read/GeminiFormReaderTest.kt`

**Interfaces:**
- Consumes: `Http`, `FakeHttp`, Task 1 `classify429`, Task 2 modelleri, `VarNames`.
- Produces: `class GeminiFormReader(http: Http, apiKey: () -> String, model: String = GEMINI_MODEL)`:
  - `suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate` — değişken adları `toVarName` + `uniqueNames` ile temizlenir; katılımcı/form numarası görülürse `kagit_no` TEXT alanı ilk sıraya eklenir.
  - `suspend fun readForm(pages: List<ByteArray>, template: FormTemplate): List<RawCell>`
  - Hatalar `ReadError` ile (v1 eşlemesi + 429'da `classify429`); bozuk JSON → `ReadError.Failed`.
- İstek: `generationConfig = { temperature: 0, responseMimeType: "application/json", responseSchema: <şema> }`; görseller `inline_data` (image/jpeg), sonra metin komutu.
- Şablon şeması: `{ "alanlar": [{ "ad": string, "soru": string, "tur": "sayi"|"secenek"|"metin", "min"?: int, "max"?: int, "secenekler"?: [string] }], "gruplar": [{ "onek": string, "bas": int, "bit": int, "min": int, "max": int, "maddeler"?: [string] }], "kagit_no_var": boolean }`
- Okuma şeması: `{ "alanlar": [{ "ad": string, "deger"?: string, "durum": "ok"|"bos"|"coklu"|"okunamadi", "degerler"?: [string] }] }`
- `TEMPLATE_PROMPT` (birebir): "Bu görüntüler doldurulmuş bir anket/ölçek formunun sayfalarıdır. Formun yapısını çıkar: işaretlemeli madde gruplarını (numara aralığı ve seçenek aralığı, ör. 1–5) ve demografik soruları (yaş gibi sayı, cinsiyet gibi seçenek, kısa metin). Seçenek etiketlerini kâğıtta basılı olduğu gibi yaz. Katılımcıya ait cevapları değil, formun yapısını döndür. Emin olmadığın şeyi uydurma."
- `READ_PROMPT` (birebir, şablon JSON'u sonuna eklenir): "Bu görüntüler tek bir katılımcının doldurduğu formun sayfalarıdır. Aşağıdaki şablondaki her alan için katılımcının cevabını oku. İşaret yoksa durum \"bos\"; birden fazla seçenek işaretliyse durum \"coklu\" ve işaretli değerleri \"degerler\" listesine yaz; emin değilsen durum \"okunamadi\". Asla tahmin etme. Madde cevaplarında yalnızca işaretlenen seçeneğin sayısını, seçenek alanlarında işaretlenen etiketi yaz. Şablon:"

- [ ] **Step 1: Başarısız testleri yaz** (`FakeHttp`): `proposeBuildsSchemaRequest` (gövdede `responseMimeType` ve `responseSchema` var, `thinkingBudget` yok, iki görsel), `proposeCleansNames` (`"Yaşınız"` → `yasiniz`, çakışma `_2`), `proposeAddsPaperNo` (`kagit_no_var: true` → ilk alan `kagit_no` TEXT), `readParsesCells` (coklu `degerler` → `values`), `read429MinuteIsRateLimited`, `read429DayIsQuota`, `malformedJsonIsFailed`.
- [ ] **Step 2:** FAIL. **Step 3:** yaz. **Step 4:** PASS.
- [ ] **Step 5:** Commit `feat: gemini form okuyucu`.

### Task 4: Excel, CSV ve Word tablo çıktısı

**Files:**
- Create: `export/XlsxWriter.kt`, `export/CsvWriter.kt`, `export/FormExport.kt`
- Modify: `export/DocxWriter.kt` (`fun writeTable(rows: List<List<String>>, out: OutputStream)` eklenir; mevcut `write` değişmez; aynı Times New Roman 14 varsayılan stil)
- Test: `test/.../export/XlsxWriterTest.kt`, `CsvWriterTest.kt`, `FormExportTest.kt`, `DocxWriterTest.kt`'ye tablo testi

**Interfaces:**
- Consumes: Task 2 `FormData`, `FormTemplate`, `exportValue`, `CellStatus.suspicious`.
- Produces:
  - `object XlsxWriter { fun write(sheets: List<Pair<String, List<List<Any?>>>>, out: OutputStream) }` — `Int`/`Long` → sayı hücresi, `String` → satır içi metin (`inlineStr`), `null` → boş hücre; ilk satır kalın değil (stil yok, yalnız gerekli parçalar: `[Content_Types].xml`, `_rels/.rels`, `xl/workbook.xml`, `xl/_rels/workbook.xml.rels`, `xl/worksheets/sheetN.xml`); XML'de geçersiz karakterler DocxWriter'daki gibi atılır; sayfa adları en fazla 31 karakter.
  - `object CsvWriter { fun write(rows: List<List<String?>>, out: OutputStream) }` — Global Constraints'teki CSV kuralları.
  - `object FormExport { fun tables(form: FormData): Map<String, List<List<Any?>>> }` — anahtarlar `"Veri"`, `"Sözlük"`, `"Şüpheliler"`:
    - Veri başlığı: `katilimci`, şablon alan adları (`allFields` sırası), `kontrol`; satırlar katılımcı sırasıyla; değerler `exportValue` (sayı alanları `Int`'e çevrilir); `kontrol` = "onaylı" | "şüpheli var" | "bakılmadı" | "eksik sayfa" (eksik sayfa öncelikli).
    - Sözlük: `degisken`, `soru_metni`, `tur` ("madde"|"sayı"|"seçenek"|"metin"), `aralik_veya_kodlar` ("1–5" | "1=Kadın; 2=Erkek" | "18–99" | "").
    - Şüpheliler: `katilimci`, `degisken`, `durum` ("çoklu işaret" | "okunamadı" | "aralık dışı"); yalnız `suspicious` hücreler.
  - CSV = Veri tablosu (değerler metne çevrilir); Word = Veri tablosu (`writeTable`).

- [ ] **Step 1: Başarısız testleri yaz** — `XlsxWriterTest`: `requiredPartsAndSheets` (zip parçaları, 3 sayfa adı workbook'ta), `numbersAreNumericCells` (`<c ... t=` yok ve `<v>4</v>`), `xlsxEscapesAndKeepsTurkish` (`"Ş & <ı>"` + `\u0000` → ayrıştırılabilir XML, `Ş &amp; &lt;ı&gt;`). `CsvWriterTest`: `bomAndSemicolon`, `csvQuotesSpecialChars` (`a;b`, `"x"`, `a\nb` → `"a;b"`, `"""x"""`, `"a\nb"`), `nullIsEmpty`. `FormExportTest`: `veriHeaderAndOrder`, `choiceCodedAndDictionaryHasLabels`, `blankAndSuspiciousAreEmpty`, `numberSupheliKeepsValueAndListed`, `kontrolColumnStates`. `DocxWriterTest`: `tableHasRowsAndCells` (`<w:tbl>`, `<w:tr>` sayısı).
- [ ] **Step 2:** FAIL. **Step 3:** yaz. **Step 4:** PASS.
- [ ] **Step 5:** Commit `feat: excel, csv ve word tablo ciktisi`.

### Task 5: Form akışı (ViewModel)

**Files:**
- Create: `ui/FormOps.kt` (saf fonksiyonlar, `FormData` dönüşümleri)
- Modify: `ui/AppViewModel.kt` (ince sarmalayıcılar + ReadQueue'ya form işi)
- Test: `test/.../ui/FormFlowTest.kt`

**Interfaces:**
- Consumes: Task 1 `ReadQueue`, Task 2 model/kurallar, Task 3 okuyucu (constructor'a `formReader: FormReaderApi` arayüzüyle; testte sahte), v2 `ProjectStore`, `touched`.
- Produces:
  - `interface FormReaderApi { suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate; suspend fun readForm(pages: List<ByteArray>, template: FormTemplate): List<RawCell> }` (`GeminiFormReader` bunu uygular)
  - `Screen`'e `TEMPLATE`, `FORM_REVIEW`, `PARTICIPANT` eklenir; `UiState`'e `editingParticipantId: String?`, `proposing: Boolean`.
  - `AppViewModel`: `newFormFromScan(jpegs: List<ByteArray>, pagesPerForm: Int)` (proje adı `autoName`, `form = FormData(pagesPerForm)`, katılımcılara böl, ilk katılımcının sayfalarıyla `proposeTemplate` → `TEMPLATE` ekranı), `addForms(jpegs)` (numaralar `nextNumber`'dan), `confirmTemplate(t: FormTemplate)` (adlar `uniqueNames` ile; şablon değiştiyse `revalidate`; sonra okunmamış katılımcılar kuyruğa), `readMissingFields()` (`OKUNMADI` hücresi olan katılımcılar kuyruğa), `setCell(participantId, field, value: String?)` (→ `KULLANICI`; null = bilerek boş → `KULLANICI` değer null), `approve(participantId)`, `deleteParticipant(participantId)` (sayfa görüntüleri de silinir), `openParticipant(id)`, `notePrivacy()`.
  - Okuma: bir katılımcının bütün sayfaları + şablon tek `readForm` çağrısı; sonuç `validate` → hücreler; `KULLANICI` hücreler korunur; `read = true`; her katılımcı sonucu geldiği anda kaydedilir (`change`, `touched`).
  - Hepsi değişiklik sayılır (`touched`); açıp bakmak sayılmaz (v2 kuralı).

- [ ] **Step 1: Başarısız testleri yaz** (sahte `FormReaderApi`, TemporaryFolder `ProjectStore`): `newFormSplitsAndProposes` (4 sayfa, 2'li → 2 katılımcı, `proposeTemplate` ilk 2 sayfayla, ekran `TEMPLATE`), `confirmQueuesAndReadsAll` (her katılımcı bir `readForm`), `userCellNotOverwrittenByRead`, `blankCountsAsMissingNotSuspicious`, `addFormsContinuesNumbering` (K003'ten), `deleteParticipantKeepsOtherNumbers`, `templateEditRevalidatesWithoutApi` (`readForm` çağrılmaz), `readMissingFieldsQueuesOnlyAffected`, `resultSavedPerParticipant` (2. katılımcıda iptal → 1. kayıtlı).
- [ ] **Step 2:** FAIL. **Step 3:** yaz. **Step 4:** bütün testler PASS.
- [ ] **Step 5:** Commit `feat: form akisi viewmodel`.

### Task 6: Ekranlar ve Ayarlar

**Files:**
- Create: `ui/form/TemplateScreen.kt`, `ui/form/FormReviewScreen.kt`, `ui/form/ParticipantScreen.kt`, `ui/ResearchPrefs.kt`
- Modify: `ui/SettingsScreen.kt`, `ui/ProjectsScreen.kt`, `ui/ProjectScreen.kt` (form projesinde form ekranına yönlendir), `MainActivity.kt` (tarama hedefi `NEW_FORM`/`ADD_FORMS`, form dışa aktarma), `res/values/strings.xml`

**Interfaces:**
- Consumes: Task 5 API, v2 bileşenleri (`PrimaryButton`, `TopBar`, `DayBadge`, `ConfirmDialog`, `Thumbnail`), `Exporter`, Task 4 yazıcılar.
- `ResearchPrefs(context)`: `fun enabled(): Boolean` (varsayılan false), `fun set(b: Boolean)`.
- Ekranlar spec §6.1–6.4 taslaklarına uyar. Ayrıntılar:
  - Ayarlar: `arastirmaci_modu` anahtarı (Switch) + açıklama `arastirmaci_aciklama`; `anahtari_degistir` (FALLBACK ekranını açar, dönüşte Ayarlar).
  - Projelerim: mod açıksa iki düğme yan yana (`sayfa_tara`, `form_verisi`); form projesi kartında `form_etiketi` rozeti.
  - `＋ Form verisi`: önce (ilk kez) gizlilik notu `form_gizlilik` + `anladim`; sonra `kac_sayfa` diyaloğu (− / sayı / +, 1–10, varsayılan 1) → tarayıcı.
  - Şablon ekranı: başlık `formu_tanidim`; demografik alanlar ve madde grupları düzenlenebilir satırlar (ad, soru, tür, min/max, seçenekler virgülle); `alan_ekle`, `grup_ekle`, sil; `onayla` (geçersiz ad/aralıkta pasif + açıklama). Öneri gelirken `sablon_hazirlaniyor`.
  - Form kontrol ekranı: üstte özet `n_supheli` ("%1$d formda %2$d şüpheli"), liste (şüpheliler önce, sonra bakılmadı, sonra onaylı; `eksik_sayfa` rozeti; `kagit_no` tekrarı varsa `ayni_kagit_no` uyarısı), okuma ilerlemesi/`kisa_bekleme`; altta `excel`, `csv`, `word`, `paylas` (Paylaş = xlsx); `form_ekle`; `eksik_alanlari_oku` (yalnız OKUNMADI varsa); ⋮ `formu_duzenle`.
  - Katılımcı ekranı: sayfa fotoğrafları alt alta (yakınlaştırılabilir), alan ızgarası; şüpheli hücre vurgu rengi, BOS gri; hücreye dokun → aralık değerleri / seçenek etiketleri / `bos_birak`; metin/sayı alanında klavye; `onceki`, `bu_form_dogru` (onaylar ve sonrakine geçer); ⋮ `katilimciyi_sil` (onaylı).
  - Dışa aktarmada onaysız ya da şüpheli varsa `aktarma_uyarisi` diyaloğu (`yine_de_aktar` / `iptal`).
- Metinler (birebir): `arastirmaci_modu`="Araştırmacı modu", `arastirmaci_aciklama`="Kâğıt anket ve ölçek formlarını tarayıp Excel veri tablosuna çevirir.", `anahtari_degistir`="Anahtarı değiştir", `form_verisi`="＋ Form verisi", `form_etiketi`="Form", `form_gizlilik`="Formlardaki kişisel bilgiler okunmak için Google'a gönderilir. Mümkünse ad ve numara gibi bilgileri taramadan önce kapat.", `kac_sayfa`="Bir katılımcının formu kaç sayfa?", `formu_tanidim`="Formu tanıdım — doğru mu?", `sablon_hazirlaniyor`="Form inceleniyor…", `alan_ekle`="Alan ekle", `grup_ekle`="Madde grubu ekle", `onayla`="Onayla", `n_supheli`="%1$d formda %2$d şüpheli", `eksik_sayfa`="Eksik sayfa", `ayni_kagit_no`="Aynı kâğıt numarası birden fazla formda", `excel`="Excel", `csv`="CSV", `form_ekle`="＋ Form ekle", `eksik_alanlari_oku`="Eksik alanları oku", `formu_duzenle`="Formu düzenle", `bos_birak`="Boş", `onceki`="‹ Önceki", `bu_form_dogru`="Bu form doğru →", `katilimciyi_sil`="Katılımcıyı sil", `aktarma_uyarisi`="Kontrol edilmemiş ya da şüpheli formlar var. Şüpheli cevaplar boş aktarılacak.", `yine_de_aktar`="Yine de aktar".

- [ ] **Step 1:** Ekranları ve yönlendirmeyi yaz; strings ekle.
- [ ] **Step 2:** `testDebugUnitTest assembleDebug assembleRelease lintDebug` — derleme başarılı, yeni `HardcodedText` uyarısı yok.
- [ ] **Step 3:** Commit `feat: form verisi ekranlari ve arastirmaci modu`.

### Task 7: README, sürüm

**Files:**
- Modify: `README.md` (Özellikler'e "Araştırmacı modu" maddesi; yeni bölüm "Daha fazla sayfa için": ücretsiz kota ~500 sayfa/gün tahmini ve resmî olmadığı, AI Studio'dan bakılacağı; "El Yazisi Okuyucu" projesine ödeme hesabı bağlama adımları; Ayarlar → Anahtarı değiştir; ~1000 sayfa ≈ 1 $ tahmini, ölçülmedi), `docs/gizlilik.md` (form verisi notu), `app/build.gradle.kts` (versionCode 5, versionName "2.3")

- [ ] **Step 1:** Yaz. **Step 2:** `testDebugUnitTest assembleRelease`; APK'yı `dist/elyazisi.apk`'ye kopyala.
- [ ] **Step 3:** Commit `docs: arastirmaci modu ve kota notlari; surum 2.3` (push ve release kontrolcüde).
