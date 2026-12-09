# El Yazısı v2 (Temalar + Çoklu Proje) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tek belgeli v1 uygulamasını, üç temalı, birden fazla projeli, süreli saklamalı ve silinme bildirimli v2'ye çevirmek.

**Architecture:** `WorkStore` yerine proje klasörleri tutan `ProjectStore`; süre kuralları saf fonksiyonlarda (`Retention.kt`) ve saati parametre olarak alır, böylece JVM testleriyle sınanır. `AppViewModel` proje listesi + açık proje + tek okuma kuyruğu tutar. Temalar Compose `ColorScheme`'leri; bildirim günlük WorkManager işi.

**Tech Stack:** Kotlin 2.4.21, AGP 9.5.3, Compose (BOM 2026.09.00), kotlinx-serialization, coroutines, `androidx.work:work-runtime-ktx` (yeni), Lora fontu (OFL), JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-09-tasarim-ve-projeler-design.md` (v1 spec'i de geçerli: `2026-12-08-el-yazisi-word-design.md`)

## Global Constraints

- Maliyet sıfır; kurulumlar yalnız D: (`JAVA_HOME=D:/Java/jdk-17.0.21+9`, `ANDROID_HOME=D:/Dev/Android/Sdk`, `GRADLE_USER_HOME=D:/Dev/.gradle`); C:'ye bir şey kurulmaz.
- Paket `app.elyazisi`, minSdk 26, compileSdk/targetSdk 37. Kullanıcıya görünen tüm metinler Türkçe ve `res/values/strings.xml` içinde.
- Gemini okuyucu, anahtar zinciri, Google girişi, Word/PDF yazıcıları ve `Exporter` değişmez; yalnız proje bazlı çağrılır.
- Süre kuralları: değişiklikte `expiresAt = max(expiresAt, now + 7 gün)`; "Saklamaya devam et" `expiresAt = min(expiresAt + 7 gün, now + 30 gün)`; açıp bakmak ve dışa aktarmak süreyi uzatmaz.
- İndirilenler'deki Word/PDF dosyalarına hiçbir kod dokunmaz.
- Kayıt güvenliği v1 gibi: atomik yazma (tmp + fsync + move), okunamayan kayıt yedeklenir, okunamayan şey üzerine yazılmaz.
- Palet (birebir): Açık zemin `#FAF8F2`, yüzey `#FFFFFF`, ana `#2F6B4F`, ana-üstü `#FAF8F2`, vurgu `#F2C14E`, yazı `#1E2A24`, kenar `#E7E3D6`; Koyu `#121A16`/`#1C2620`/`#7FC8A0`/`#0E1612`/`#F5CE62`/`#ECEADF`/`#2A362F`; Akademik `#F3EEE3`/`#FBF8F1`/`#1F4A3A`/`#F3EEE3`/`#C9A227`/`#22302A`/`#D9CFBA`. Sarı yalnız vurgu (gün etiketi, uyarı, seçim), düğme rengi değil.

## Review Focus

1. **Tam sınırda süre:** `expiresAt == now` olan proje silinir; 24 saatten az kalan proje "Yarın silinecek" gösterir, 0 gün göstermez. Test: Task 1 `purgeAtExactBoundary`, `daysLeftUnderOneDay`.
2. **v1 verisi olan kullanıcı güncelliyor:** `current/` içindeki sayfalar "Önceki çalışma" projesine taşınır; taşıma yarıda kalırsa ikinci açılışta tamamlanır, sayfa kaybolmaz. Test: Task 1 `migrateV1MovesPagesOnce`, `migrateV1ResumesAfterPartialCopy`.
3. **Okunan proje siliniyor:** okuma o proje için durur, sonuç başka projeye yazılmaz, uygulama çökmez. Test: Task 2 `deleteProjectDuringReadCancelsIt`.
4. **30 güne ulaşmış proje:** "Saklamaya devam et" pasif; basılırsa süre değişmez. Test: Task 1 `extendCapsAt30Days`.
5. **Silinmiş projenin bildirimi:** bildirimden gelen proje yoksa liste açılır, mesaj gösterilir. Test: Task 2 `openMissingProjectShowsDeletedMessage`.

---

### Task 1: ProjectStore ve süre kuralları

**Files:**
- Create: `app/src/main/java/app/elyazisi/work/Project.kt`, `app/src/main/java/app/elyazisi/work/Retention.kt`, `app/src/main/java/app/elyazisi/work/ProjectStore.kt`
- Modify: `app/src/main/java/app/elyazisi/work/WorkStore.kt` — yalnız `Page`/`PageStatus` tanımları buradan `Project.kt`'ye taşınır (alanlar aynı, aynı paket; `WorkStore` derlenmeye devam eder). `WorkStore`'un kendisi Task 2'de silinir.
- Test: `app/src/test/java/app/elyazisi/work/RetentionTest.kt`, `app/src/test/java/app/elyazisi/work/ProjectStoreTest.kt`

**Interfaces:**
- Produces:
  - `@Serializable data class Project(val id: String, val name: String, val pages: List<Page> = emptyList(), val createdAt: Long, val lastModifiedAt: Long, val expiresAt: Long, val notifiedAt: Long? = null)` (zamanlar epoch milisaniye)
  - `Retention.kt`: `const val DAY_MS = 86_400_000L`; `fun Project.touched(now: Long): Project` (lastModifiedAt=now, expiresAt=max(expiresAt, now+7·DAY), expiresAt değiştiyse notifiedAt=null); `fun Project.extended(now: Long): Project` (expiresAt=min(expiresAt+7·DAY, now+30·DAY), notifiedAt=null); `fun Project.canExtend(now: Long): Boolean` (expiresAt < now+30·DAY); `fun Project.clampedToClock(now: Long): Project` (expiresAt > now+30·DAY ise now+30·DAY); `fun Project.daysLeft(now: Long): Int` (ceil, en az 0); `fun Project.expiresWithinDay(now: Long): Boolean` (0 < expiresAt−now ≤ DAY); `fun Project.isExpired(now: Long): Boolean` (expiresAt ≤ now); `fun autoName(date: java.time.LocalDate, existing: Collection<String>): String`
  - `class ProjectStore(dir: File)`: `fun list(): List<Project>` (lastModifiedAt azalan; okunamayan project.json → `project.json.corrupt`'a taşınır, listede yok); `fun load(id: String): Project?`; `fun save(p: Project)` (atomik); `fun create(name: String, now: Long): Project` (kaydeder); `fun addImage(projectId: String, jpeg: ByteArray): Page` (kaydetmez); `fun imageBytes(projectId: String, page: Page): ByteArray`; `fun deleteImage(projectId: String, page: Page)`; `fun delete(projectId: String)`; `fun purgeExpired(now: Long): List<String>` (silinen id'ler); `fun migrateV1(now: Long): Project?`
- Klasör düzeni: `dir/projects/<id>/project.json`, `dir/projects/<id>/<pageId>.jpg`. v1: `dir/current/work.json` + jpg'ler.
- `autoName`: Türkçe ay adları `Ocak Şubat Mart Nisan Mayıs Haziran Temmuz Ağustos Eylül Ekim Kasım Aralık`; biçim `"9 Aralık"`, çakışırsa `"9 Aralık (2)"`, `"(3)"`…
- `migrateV1`: `current/work.json`'da sayfa varsa yeni proje (`name = "Önceki çalışma"`, `createdAt = lastModifiedAt = now`, `expiresAt = now + 7·DAY`) oluşturur, jpg'leri **kopyalar**, project.json'u yazar, **sonra** `current/` siler. `current/` yoksa veya boşsa null. Proje klasörü yazılmış ama `current/` silinmemişse (yarıda kalmış) aynı proje tekrar oluşturulmaz: `project.json` içinde `migratedFromV1 = true` işaretli proje varsa yalnız `current/` silinir. (Bunun için `Project`'e `val migratedFromV1: Boolean = false` alanı eklenir.)
- id ve imageFile yol doğrulaması v1'deki gibi (düz dosya adı, `/`, `\`, `..` yok); proje id'si de aynı kurala tabi.

- [ ] **Step 1: Başarısız testleri yaz** — `RetentionTest`: `touchedExtendsToSevenDays`, `touchedKeepsLongerExpiry` (25 gün kalmış → değişmez), `extendAddsSevenDays`, `extendCapsAt30Days` (now+28 gün → now+30; now+30 → değişmez ve `canExtend` false), `clampWhenClockMovedBack`, `daysLeftUnderOneDay` (12 saat → `daysLeft`=1, `expiresWithinDay` true), `autoNameAddsCounter` (`autoName(9 Aralık 2026, ["9 Aralık"]) == "9 Aralık (2)"`, `["9 Aralık","9 Aralık (2)"]` → `"(3)"`, boş → `"9 Aralık"`, 1 Şubat → `"1 Şubat"`). `ProjectStoreTest` (TemporaryFolder): `createSaveLoadRoundTrip`, `listSortedByLastModifiedDesc`, `corruptProjectIsSkippedAndBackedUp`, `deleteRemovesFolder`, `deleteImageRemovesOnlyThatFile`, `rejectsTraversalIds` (`"../x"` id ve imageFile → IllegalArgumentException), `purgeAtExactBoundary` (expiresAt == now silinir, now+1 kalır), `migrateV1MovesPagesOnce` (iki sayfalı v1 → bir proje, metinler ve jpg'ler aynı, `current/` yok; ikinci çağrı null), `migrateV1ResumesAfterPartialCopy` (proje klasörü var + `current/` duruyor → yeni proje oluşmaz, `current/` silinir).
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest --tests "*Retention*" --tests "*ProjectStore*"` → FAIL (derleme).
- [ ] **Step 3:** Üç dosyayı yaz ve `Page`/`PageStatus`'u taşı. Bu görevde yalnız `work` paketi değişir; `AppViewModel` ve `MainActivity` dokunulmadan derlenmeye devam eder.
- [ ] **Step 4:** Testler PASS; tam `testDebugUnitTest` PASS.
- [ ] **Step 5:** Commit `feat: proje deposu ve saklama kurallari`.

### Task 2: AppViewModel — proje listesi, açık proje, okuma kuyruğu

**Files:**
- Modify: `app/src/main/java/app/elyazisi/ui/AppViewModel.kt`, `app/src/main/java/app/elyazisi/MainActivity.kt` (yalnız derlenecek kadar: yeni API'lere bağlama; görsel değişiklik Task 4'te)
- Delete: `work/WorkStore.kt`, `WorkStoreTest.kt`
- Test: `app/src/test/java/app/elyazisi/ui/AppViewModelTest.kt` (v1 testleri yeni API'ye taşınır)

**Interfaces:**
- Consumes: Task 1'in tamamı.
- Produces:
  - `enum class Screen { SETUP, FALLBACK, PROJECTS, PROJECT, EDIT, SETTINGS }`
  - `Msg`'e eklenenler: `PROJECT_DELETED`, `PAGES_ADDED`, `EXTEND_MAXED`
  - `data class UiState(val screen: Screen, val projects: List<Project> = emptyList(), val open: Project? = null, val editingPageId: String? = null, val readingProjectId: String? = null, val queued: List<String> = emptyList(), val progress: Pair<Int,Int>? = null, val settingUp: Boolean = false, val highlightFallback: Boolean = false, val message: Msg? = null, val addedCount: Int = 0)`
  - `class AppViewModel(store: ProjectStore, reader: PageReader, keys: KeySource, provision: …, ping: …, io: CoroutineDispatcher = Dispatchers.IO, now: () -> Long = System::currentTimeMillis, today: () -> java.time.LocalDate = java.time.LocalDate::now)`
  - Metotlar: `setup(getToken)`, `submitManualKey(key)` (v1'deki gibi, başarıda `PROJECTS`), `show(screen)`, `openProject(id: String)` (yoksa `PROJECTS` + `Msg.PROJECT_DELETED`), `closeProject()`, `newProjectFromScan(jpegs: List<ByteArray>)` (boşsa hiçbir şey yapmaz; `autoName(today(), mevcut adlar)` ile oluşturur, sayfaları ekler, projeyi açar, `addedCount` ayarlar), `addPages(jpegs)` (açık projeye), `movePage(from,to)`, `deletePage(pageId)`, `editText(pageId, text)`, `rename(name)`, `deleteProject(id)`, `extend()` (açık proje; `canExtend` false ise `Msg.EXTEND_MAXED`), `readAll()` (açık projenin okunmamış sayfaları), `retry(pageId)`, `editPage(pageId)` (→ `EDIT`), `imageBytes(projectId, page)`.
- Kurallar:
  - Açılışta io'da sırayla: `migrateV1(now())`, `purgeExpired(now())`, `list()` ve her projeye `clampedToClock` (değişen kaydedilir). IO hatası → `Msg.LOAD_FAILED`, hiçbir şey yazılmaz (v1 `loaded` kapısı korunur).
  - Değişiklik yapan her metot `touched(now())` uygular ve kaydeder (v1'deki `saveLock` + son yazan kazanır). `openProject`, dışa aktarma ve `imageBytes` `touched` çağırmaz.
  - Okuma kuyruğu: aynı anda tek okuma (`readingProjectId`); başka projede `readAll` → `queued`'a eklenir, sıra gelince okunur. Sonuçlar `projectId` ile doğru projeye yazılır (açık proje olmasa da). Silinen projenin okuması iptal edilir ve kuyruktan çıkar. `QuotaExceeded` → bütün kuyruk temizlenir + `Msg.QUOTA`; `NoInternet` → aynı + `Msg.NO_INTERNET`; `InvalidKey` → `keys.clear()`, kuyruk temizlenir, `SETUP`; diğer hata → yalnız o sayfa `FAILED`.
  - Okuma bitince v1'deki gibi: açık proje buysa ve en az bir sayfa `DONE` ise ekran `PROJECT` kalır (v2'de ayrı inceleme ekranı yok; proje ekranı düğmeleri duruma göre değişir).

- [ ] **Step 1: Başarısız testleri yaz** (sahte `PageReader`, bellekte `KeySource`, TemporaryFolder'da `ProjectStore`, sabit `now`): v1 testlerinin karşılıkları (`quotaMidBatchKeepsDonePages`, `readAllSkipsDonePages`, `editTextPersistsImmediately`, `invalidKeyClearsVaultAndGoesToSetup`, `manualKey…`, `authCancelledVsFailed…`, `corrupt…RecoveredMessage` proje bazında) +
  `newProjectFromScanCreatesNamedProject` (`today`=9 Aralık → ad "9 Aralık", 2 sayfa, `open` dolu), `emptyScanCreatesNothing`, `addPagesAppendsToOpenProjectAndTouches` (expiresAt = now+7 gün), `openingDoesNotTouch` (lastModifiedAt değişmez), `extendAddsSevenDaysUpTo30`, `deleteProjectDuringReadCancelsIt` (okuyucu ilk sayfada bekletilir, proje silinir, okuyucu sonuç döner → hiçbir projeye yazılmaz, `readingProjectId` null), `readQueueRunsSecondProjectAfterFirst`, `openMissingProjectShowsDeletedMessage`, `startupPurgesExpiredAndMigratesV1`, `loadFailureBlocksWrites`.
- [ ] **Step 2:** testler FAIL.
- [ ] **Step 3:** `AppViewModel`'i yaz; `WorkStore` ve testini sil; `MainActivity`'yi yeni API'ye bağla (eski ekranlar `open?.pages` ile çalışsın, `Screen.PROJECTS` için geçici olarak eski `PagesScreen` gösterilebilir — Task 4 değiştirecek). `move` → `movePage`, `delete` → `deletePage` gibi adlar ekranlarda güncellenir.
- [ ] **Step 4:** `testDebugUnitTest assembleDebug` PASS.
- [ ] **Step 5:** Commit `feat: coklu proje viewmodel ve okuma kuyrugu`.

### Task 3: Temalar

**Files:**
- Create: `app/src/main/java/app/elyazisi/ui/theme/Palette.kt` (saf Kotlin), `app/src/main/java/app/elyazisi/ui/theme/AppTheme.kt` (Compose), `app/src/main/java/app/elyazisi/ui/theme/ThemePrefs.kt`, `app/src/main/res/font/lora_regular.ttf`, `app/src/main/res/font/lora_bold.ttf`, `app/src/main/res/font/OFL.txt` (lisans)
- Test: `app/src/test/java/app/elyazisi/ui/theme/PaletteTest.kt`

**Interfaces:**
- Produces: `enum class ThemeChoice { LIGHT, DARK, ACADEMIC }`; `data class Palette(val background: Long, val surface: Long, val primary: Long, val onPrimary: Long, val accent: Long, val text: Long, val border: Long, val cornerDp: Int, val serifHeadings: Boolean)`; `fun paletteOf(t: ThemeChoice): Palette`; `@Composable fun ElYaziTheme(choice: ThemeChoice, content: @Composable () -> Unit)` (Material3 `ColorScheme` + `Typography` + `Shapes` + `LocalPalette` ile `accent`/`border` erişimi); `class ThemePrefs(context)`: `fun get(): ThemeChoice` (varsayılan `LIGHT`, telefonun koyu modundan bağımsız), `fun set(t: ThemeChoice)`.
- Değerler Global Constraints'teki paletten birebir; köşe: Açık/Koyu 16, Akademik 6; `serifHeadings` yalnız Akademik `true` (başlıklar Lora, gövde sistem sans).
- Lora: Google Fonts'un resmi GitHub deposundan (`github.com/google/fonts/tree/main/ofl/lora`) statik Regular ve Bold TTF + OFL.txt indirilir. İndirme başarısızsa `FontFamily.Serif` kullanılır ve raporda belirtilir.

- [ ] **Step 1:** `PaletteTest`: `lightMatchesSpec` (bütün alanlar spec hex'leri), `darkMatchesSpec`, `academicMatchesSpec`, `accentIsNotPrimary` (üç temada `accent != primary`).
- [ ] **Step 2:** FAIL.
- [ ] **Step 3:** Dosyaları yaz, fontları indir; `MainActivity` `MaterialTheme` yerine `ElYaziTheme(ThemePrefs.get())` kullansın (tema değişince yeniden çizilecek şekilde state'te tut).
- [ ] **Step 4:** `testDebugUnitTest assembleDebug` PASS.
- [ ] **Step 5:** Commit `feat: uc tema (acik, koyu, akademik)`.

### Task 4: Yeni ekranlar

**Files:**
- Create: `ui/ProjectsScreen.kt`, `ui/ProjectScreen.kt`, `ui/EditScreen.kt`, `ui/SettingsScreen.kt`
- Modify: `ui/SetupScreen.kt` (yeni görünüm, aynı davranış), `ui/Images.kt` (küçük resim), `MainActivity.kt` (yönlendirme, tarama hedefi), `res/values/strings.xml`
- Delete: `ui/PagesScreen.kt`, `ui/ReviewScreen.kt`

**Interfaces:**
- Consumes: Task 2 `AppViewModel`/`UiState`/`Screen`/`Msg`, Task 3 `ElYaziTheme`/`LocalPalette`/`ThemePrefs`, v1 `Exporter`/`DocxWriter`/`PdfWriter`.
- Ekranlar spec §6.1'deki taslağa uyar. Ayrıntılar:
  - **Projelerim:** başlık + sağ üst ⚙; 2 sütun `LazyVerticalGrid`; kart = ilk sayfanın küçük resmi (yoksa boş kâğıt çizgili kutu), ad, "N sayfa", vurgu renginde gün etiketi (`daysLeft`); `expiresWithinDay` ise etiket yerine "Yarın silinecek". Boşken ortada `ilk_sayfa_tara` metni. Altta tam genişlik ana renkte büyük düğme `sayfa_tara` → tarayıcı → `newProjectFromScan`.
  - **Proje:** üstte geri + ad (dokun → yeniden adlandır diyaloğu) + ⋮ (`saklamaya_devam`, `projeyi_sil`). Sayfa listesi (küçük resim, durum, ↑↓, sil — sil onaylı). `sayfa_ekle` düğmesi → tarayıcı → `addPages`. Ana düğme: okunmamış sayfa varsa `oku` (okurken `okunuyor` ilerlemesi; başka proje okunuyorsa `sirada`), hepsi `DONE` ise `word`, `pdf`, `paylas` yan yana. Altta kalan gün satırı + `saklamaya_devam` (canExtend false ise pasif ve `en_fazla_30`). Sayfaya dokun → `EDIT`.
  - **Düzelt:** üstte sayfa fotoğrafı (iki parmakla yakınlaştırma: `transformable`), altta çok satırlı metin alanı; `FAILED` ise `tekrar_oku`.
  - **Ayarlar:** üç tema kartı (küçük palet önizlemesi + ad), seçili olan vurgu çerçeveli; `cikis_yap` (onaylı: `keys.clear()` → `SETUP`).
  - **Giriş:** logo yerine büyük başlık `uygulama_adi` + `tanitim` + `gizlilik` + ana düğme `google_giris` + küçük metin düğmesi `baska_yol`.
  - Tarama dönüşünde `PAGES_ADDED` → "N sayfa eklendi" snackbar.
- Yeni/değişen metinler (`strings.xml`, birebir): `ilk_sayfa_tara`="İlk sayfanı tara, Word'e çevirelim.", `sayfa_tara`="＋ Sayfa tara", `sayfa_ekle`="＋ Sayfa ekle", `n_sayfa`="%1$d sayfa", `gun_kaldi`="%1$d gün", `yarin_silinecek`="Yarın silinecek", `saklamaya_devam`="Saklamaya devam et", `en_fazla_30`="En fazla 30 gün saklanabilir", `kalan_sure`="%1$d gün sonra silinecek", `projeyi_sil`="Projeyi sil", `proje_sil_onay`="Bu proje ve sayfaları silinecek. İndirdiğin Word/PDF dosyaları kalır.", `sayfa_sil_onay`="Bu sayfa silinsin mi?", `yeniden_adlandir`="Yeniden adlandır", `oku`="Oku", `okunuyor`="%1$d/%2$d okunuyor…", `sirada`="Sırada, birazdan okunacak", `tekrar_oku`="Tekrar oku", `word`="Word", `pdf`="PDF", `paylas`="Paylaş", `ayarlar`="Ayarlar", `tema`="Tema", `tema_acik`="Açık", `tema_koyu`="Koyu", `tema_akademik`="Akademik", `cikis_yap`="Google hesabından çık", `cikis_onay`="Anahtar telefondan silinecek, tekrar giriş yapman gerekecek.", `n_sayfa_eklendi`="%1$d sayfa eklendi", `msg_project_deleted`="Bu proje silinmiş.", `iptal`="İptal", `sil`="Sil", `tamam`="Tamam". v1 metinleri (tanıtım, gizlilik, hata mesajları) aynen kalır.

- [ ] **Step 1:** Ekranları ve yönlendirmeyi yaz; `PagesScreen`/`ReviewScreen` sil; `strings.xml`'i güncelle.
- [ ] **Step 2:** `testDebugUnitTest assembleDebug assembleRelease` PASS; Android lint'te yeni `MissingTranslation`/`HardcodedText` uyarısı yok (`./gradlew.bat lintDebug` raporundan kontrol).
- [ ] **Step 3:** Commit `feat: yeni ekranlar`.

### Task 5: Silinme bildirimi

**Files:**
- Create: `app/src/main/java/app/elyazisi/work/ExpiryWorker.kt`, `app/src/main/java/app/elyazisi/work/Notices.kt` (saf), `app/src/main/res/drawable/ic_notification.xml`
- Modify: `gradle/libs.versions.toml` + `app/build.gradle.kts` (`androidx.work:work-runtime-ktx`, güncel kararlı), `AndroidManifest.xml` (`POST_NOTIFICATIONS`), `MainActivity.kt` (işi planla, izin iste, bildirim intent'i), `strings.xml`
- Test: `app/src/test/java/app/elyazisi/work/NoticesTest.kt`

**Interfaces:**
- Consumes: Task 1 `ProjectStore`, `Retention`; Task 2 `openProject`.
- Produces: `fun dueForNotice(projects: List<Project>, now: Long): List<Project>` (`expiresWithinDay(now)` ve `notifiedAt == null`); `class ExpiryWorker : CoroutineWorker` — `purgeExpired(now)`, sonra `dueForNotice` için bildirim gönderir ve `notifiedAt = now` kaydeder (bunu `touched` ile yapmaz; süre uzamaz). Intent extra: `"projectId"`.
- Planlama: `MainActivity.onCreate`'te `WorkManager.enqueueUniquePeriodicWork("expiry", KEEP, PeriodicWorkRequest(1 gün))`.
- Kanal: id `"expiry"`, ad `kanal_adi`="Silinme uyarıları". Bildirim: başlık `bildirim_baslik`="‘%1$s’ yarın silinecek", metin `bildirim_metin`="Saklamak için dokun."
- İzin (API 33+): ilk `newProjectFromScan` başarısından sonra bir kez (`SharedPreferences` bayrağı), önce kısa diyalog `izin_aciklama`="Projen silinmeden önce haber verelim mi?" + `izin_evet`="Evet" / `izin_hayir`="Hayır"; "Evet" → sistem izni.
- Bildirime dokununca `MainActivity` `projectId` ile açılır → `vm.openProject(id)` (yoksa Task 2'deki mesaj).

- [ ] **Step 1:** `NoticesTest`: `dueWithinDayAndNotNotified`, `alreadyNotifiedSkipped`, `extendedClearsNotice` (`extended()` sonrası `notifiedAt` null ve artık due değil), `expiredNotDue`.
- [ ] **Step 2:** FAIL. **Step 3:** yaz. **Step 4:** `testDebugUnitTest assembleRelease` PASS.
- [ ] **Step 5:** Commit `feat: silinmeden once bildirim`.

### Task 6: Rehber ve sürüm

**Files:**
- Modify: `docs/ARKADAS-KURULUM.md` (Samsung'da "Otomatik Engelleyici" kurulum sırasında geçici kapatılır: Ayarlar → Güvenlik ve gizlilik → Otomatik Engelleyici; kurduktan sonra yeniden açılabilir), `app/build.gradle.kts` (`versionCode` +1, `versionName` "2.0")

- [ ] **Step 1:** Rehberi ve sürümü güncelle.
- [ ] **Step 2:** `clean testDebugUnitTest assembleRelease`; APK'yı `dist/elyazisi.apk`'ye kopyala.
- [ ] **Step 3:** Commit `docs: v2 surum ve otomatik engelleyici notu`; `git push`.
