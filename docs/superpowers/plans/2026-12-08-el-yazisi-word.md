# El Yazısı → Word/PDF Android Uygulaması: Uygulama Planı

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Hedef:** Kâğıttaki el yazısını tarayıp Gemini ile okuyan, sonucu Word ve PDF olarak kaydeden ya da paylaşan Android uygulaması. Gemini anahtarı kullanıcının Google hesabından otomatik olarak alınır.

**Mimari:** Tek modüllü bir Kotlin/Compose uygulaması. Ağ çağrıları ince bir `Http` arayüzünün arkasındadır. Böylece anahtar alma zinciri ve Gemini okuyucu, sahte HTTP yanıtlarıyla JVM birim testlerinden geçer. Word, PDF ve tek belge kaydı birbirinden bağımsız küçük sınıflardır. Arayüz bunları tek bir ViewModel üzerinden birbirine bağlar.

**Teknolojiler:** Kotlin 2.4.21, AGP 9.5.3 (Kotlin desteği AGP'nin içinde, ayrı `kotlin-android` eklentisi yok), Gradle 9.9.3, Jetpack Compose (BOM), kotlinx-coroutines, kotlinx-serialization-json, Google Identity Services `play-services-auth` (AuthorizationClient), ML Kit Document Scanner, JUnit4.

**Spesifikasyon:** `docs/superpowers/specs/2026-12-08-el-yazisi-word-design.md`

## Genel Kısıtlar

- Maliyet sıfır. Ücretli servis, kredi kartı ve Google Cloud ücretsiz denemesi yok.
- Her şey D:'de kalır. Ortam: `JAVA_HOME=D:\Java\jdk-17.0.21+9`, `ANDROID_HOME=D:\Dev\Android\Sdk`, `GRADLE_USER_HOME=D:\Dev\.gradle`. C:'ye hiçbir şey kurulmaz. Emülatör kurulmaz; testler kullanıcının telefonunda USB hata ayıklama ile yapılır.
- Paket adı `app.elyazisi`, minSdk 26, compileSdk ve targetSdk 37.
- Kullanıcının gördüğü tüm metinler sade Türkçedir ve `res/values/strings.xml` dosyasında durur.
- Hata mesajları spesifikasyon §6.3'teki metinlerle birebir aynı olur (Görev 5 ve Görev 9'da kopyalandı).
- Gizli dosyalar git'e girmez: `keystore/`, `spike/client_secret.json`, `local.properties`.
- Okuma işi yalnızca `PageReader` arayüzü üzerinden çağrılır (ileride internetsiz modele geçiş noktası).
- Tek belge: belge listesi ya da geçmiş tutulmaz. Silme işlemi yalnızca "Yeni belge" onayıyla yapılır.

## İnceleme Odağı

1. **Kota bir okuma grubunun ortasında dolar:** Okunmuş sayfalar korunur, kalanlar PENDING durumunda kalır ve daha sonra okunabilir. Test: Görev 9, `quotaMidBatchKeepsDonePages`.
2. **Uygulama okuma veya düzenleme sırasında kapanır:** Yeniden açıldığında son metin ve sayfalar yerinde olur. Test: Görev 7, `reloadAfterSaveReturnsSameWork`.
3. **Uygulama yeniden kurulur:** Yeni proje açılmaz, var olan projedeki anahtar okunur. Test: Görev 3, `reusesExistingProjectAndKey`.
4. **Metinde `&`, `<`, Türkçe karakter ya da A4 sayfasına sığmayan uzun metin var:** Word dosyası bozulmaz, PDF taşan metni yeni sayfaya geçirir. Testler: Görev 6, `escapesXmlAndKeepsTurkish`; Görev 8, `longTextSpansMultiplePdfPages`.
5. **Gemini boş ya da engellenmiş bir yanıt döndürür (aday yok, metin yok):** Uygulama çökmez, sayfa `[boş sayfa]` metniyle tamamlanır. Test: Görev 5, `emptyCandidateReturnsBlankMarker`.

---

### Görev 1: Proje iskeleti ve imzalı release derlemesi

**Dosyalar:**
- Oluştur: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/app/elyazisi/MainActivity.kt` (boş Compose ekranında "El Yazısı" yazar), `.gitignore`, `keystore/keystore.properties` (git dışı)
- Gradle wrapper: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`

**Arayüzler:**
- Üretir: `assembleRelease` komutuyla imzalı APK; `testDebugUnitTest` komutuyla çalışan JUnit4 altyapısı; `keystore/release.jks` (alias `elyazisi`).

- [ ] **Adım 1:** `D:\auto_word` içinde `git init` çalıştır ve `.gitignore` dosyasını yaz (`keystore/`, `spike/client_secret.json`, `local.properties`, `build/`, `.gradle/`, `*.iml`, `.idea/`).
- [ ] **Adım 2:** Wrapper'ı oluştur: `D:\Dev\gradle\gradle-9.9.3\bin\gradle.bat wrapper --gradle-version 9.9.3`
- [ ] **Adım 3:** Gradle dosyalarını yaz. Sürümler: AGP 9.5.3, Kotlin 2.4.21 (compose ve serialization eklentileri). Bağımlılıklar: compose-bom, material3, activity-compose, lifecycle-viewmodel-compose, kotlinx-coroutines-android, kotlinx-serialization-json, `com.google.android.gms:play-services-auth`, `com.google.android.gms:play-services-mlkit-document-scanner`; test için junit 4.13.2 ve kotlinx-coroutines-test. Bağımlılıkların güncel kararlı sürümlerini Google Maven'dan seç. `release` imza yapılandırması bilgileri `keystore/keystore.properties` dosyasından (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) okur.
- [ ] **Adım 4:** Keystore'u oluştur: `D:\Java\jdk-17.0.21+9\bin\keytool.exe -genkeypair -keystore D:\auto_word\keystore\release.jks -alias elyazisi -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=El Yazisi"`. Şifreyi rastgele üret ve `keystore.properties` dosyasına yaz. **Kullanıcıdan bu iki dosyanın bir yedeğini D: dışında bir yere almasını iste.**
- [ ] **Adım 5:** Doğrula: `.\gradlew.bat assembleRelease testDebugUnitTest`. Beklenen: BUILD SUCCESSFUL ve `app/build/outputs/apk/release/app-release.apk` oluşur.
- [ ] **Adım 6:** SHA-1'i al ve not et: `keytool -list -v -keystore keystore\release.jks -alias elyazisi`. Çıktıdaki `SHA1:` satırı Görev 2'de kullanılır.
- [ ] **Adım 7:** Commit: `chore: android proje iskeleti ve release imzası`

### Görev 2: Android OAuth istemcisi (konsol, elle yapılan adım)

**Arayüzler:**
- Tüketir: Görev 1'deki paket adı `app.elyazisi` ve release SHA-1.
- Üretir: `elyazisi-uygulama` projesinde **Android** türünde bir OAuth istemcisi. Uygulamaya istemci kimliği gömülmez; Google Identity Services istemciyi paket adı ve imzadan tanır.

- [ ] **Adım 1:** Kullanıcıdan onay al. Sonra tarayıcı panelinde `https://console.cloud.google.com/auth/clients/create?project=elyazisi-uygulama` sayfasını aç ve Application type: Android, Package name: `app.elyazisi`, SHA-1: Görev 1 Adım 6'daki değer ile istemciyi oluştur.
- [ ] **Adım 2:** Doğrula: Clients listesinde Android istemcisinin göründüğünü kontrol et. Ayarın etkinleşmesi birkaç dakika sürebilir.

### Görev 3: Anahtar alma zinciri (`KeyProvisioner`)

**Dosyalar:**
- Oluştur: `app/src/main/java/app/elyazisi/net/Http.kt`, `app/src/main/java/app/elyazisi/key/KeyProvisioner.kt`
- Test: `app/src/test/java/app/elyazisi/key/KeyProvisionerTest.kt`, `app/src/test/java/app/elyazisi/net/FakeHttp.kt`

**Arayüzler:**
- Üretir:
  - `data class HttpResponse(val code: Int, val body: String)`
  - `interface Http { suspend fun send(method: String, url: String, headers: Map<String, String> = emptyMap(), body: String? = null): HttpResponse }`
  - `class UrlConnectionHttp : Http` (HttpURLConnection, Dispatchers.IO; bağlantı hatasında `java.io.IOException` fırlatır)
  - `enum class ProvisionStep { SEARCHING, CREATING_PROJECT, ENABLING_API, CREATING_KEY, TESTING }`
  - `class ProvisionException(val kind: Kind, message: String) : Exception(message)` ve `enum Kind { NETWORK, TERMS_REQUIRED, FAILED }`
  - `class KeyProvisioner(http: Http, ping: suspend (String) -> Boolean, sleep: suspend (Long) -> Unit = { delay(it) })` içinde `suspend fun provision(accessToken: String, onStep: (ProvisionStep) -> Unit): String` (anahtarı döndürür)
- Sabitler: `DISPLAY_NAME = "El Yazisi Okuyucu"`, `GEMINI = "generativelanguage.googleapis.com"`, proje kimliği `"elyazisi-" + 8 rastgele hex karakter`.

Zincir (`spike/auto_key_spike.py` ile aynı uç noktalar):
1. `GET https://cloudresourcemanager.googleapis.com/v3/projects:search?query=displayName:"El Yazisi Okuyucu"` çağrılır. Bir proje dönerse ilk ACTIVE olan kullanılır.
2. Proje yoksa: `POST .../v3/projects` çağrılır ve işlem bitene kadar `GET .../v3/{op.name}` ile 2 saniye aralıklarla, en fazla 60 kez beklenir.
3. Her durumda `POST https://serviceusage.googleapis.com/v1/projects/{id}/services/generativelanguage.googleapis.com:enable` çağrılır (tekrar çağrılması zararsız). İşlem `serviceusage.../v1/{op.name}` ile beklenir.
4. `GET https://apikeys.googleapis.com/v2/projects/{id}/locations/global/keys` ile görünen adı `DISPLAY_NAME` olan anahtar aranır. Bulunursa `GET .../v2/{key.name}/keyString` çağrılır. Bulunmazsa `POST .../keys` ile `restrictions.apiTargets=[{service: GEMINI}]` kısıtlı yeni bir anahtar oluşturulur ve işlem beklenir; yanıttaki `response.keyString` kullanılır.
5. `ping(key)` 3 saniye aralıklarla en fazla 10 kez denenir. Hiçbiri başarılı olmazsa `FAILED` fırlatılır.
- Bir yanıtın gövdesinde (HTTP 400 ya da 403) `"terms"` ya da `"Terms of Service"` geçiyorsa `TERMS_REQUIRED` fırlatılır. Başka bir 4xx ya da 5xx yanıtta, mesajında HTTP kodu ve gövdenin ilk 300 karakteri bulunan `FAILED` fırlatılır. `IOException` alınırsa `NETWORK` fırlatılır.

- [ ] **Adım 1: Başarısız testleri yaz** (`FakeHttp`, URL önekine göre sırayla hazır yanıt döndürür ve yapılan çağrıları kaydeder):
  - `createsProjectEnablesApiAndCreatesKey`: Arama boş döner. Testte `provision` sonucunun `"AIzaTEST"` olduğu, çağrı sırasının search → create → op → enable → op → list keys → create key → op olduğu ve onStep'in sırasıyla SEARCHING, CREATING_PROJECT, ENABLING_API, CREATING_KEY, TESTING bildirdiği kontrol edilir.
  - `reusesExistingProjectAndKey`: Arama `elyazisi-abcd1234` projesini döndürür, anahtar listesinde "El Yazisi Okuyucu" vardır. Sonuç `keyString` uç noktasından gelen anahtardır ve hiç `POST .../v3/projects` çağrısı yapılmaz.
  - `termsErrorMapsToTermsRequired`: Proje oluşturma çağrısı 403 döner ve gövdede "Terms of Service" geçer. `ProvisionException.kind == TERMS_REQUIRED` olmalıdır.
  - `operationErrorFails`: Bir işlem `{"done":true,"error":{...}}` döndürür. Sonuç `kind == FAILED` olmalıdır.
  - `pingRetriesThenSucceeds`: `ping` iki kez false, sonra true döner. Sonuç başarılı olmalı ve `sleep` iki kez 3000 ile çağrılmalıdır.
- [ ] **Adım 2:** `.\gradlew.bat testDebugUnitTest --tests "*KeyProvisionerTest*"` komutunu çalıştır. Beklenen: derleme hatası ya da FAIL.
- [ ] **Adım 3:** `Http.kt` ve `KeyProvisioner.kt` dosyalarını yukarıdaki imzalarla yaz. JSON işlemleri `kotlinx.serialization.json` (`Json.parseToJsonElement`) ile yapılır.
- [ ] **Adım 4:** Testleri yeniden çalıştır. Beklenen: 5/5 PASS.
- [ ] **Adım 5:** Commit: `feat: anahtar alma zinciri`

### Görev 4: Google girişi, anahtar kasası ve telefonda anahtar denemesi (onay noktası)

**Dosyalar:**
- Oluştur: `app/src/main/java/app/elyazisi/key/GoogleAuth.kt`, `app/src/main/java/app/elyazisi/key/KeyVault.kt`
- Değiştir: `MainActivity.kt` (geçici deneme düğmesi: "Anahtar al" → aşamaları ve sonucu ekranda gösterir)

**Arayüzler:**
- Tüketir: Görev 3'teki `KeyProvisioner`, `UrlConnectionHttp`.
- Üretir:
  - `class GoogleAuth(activity: ComponentActivity)` içinde `suspend fun accessToken(): String`. `Identity.getAuthorizationClient(activity).authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/cloud-platform"))).build())` çağrılır. Sonuç `hasResolution()` ise PendingIntent bir `ActivityResultLauncher` ile başlatılır. Kullanıcı iptal ederse ya da `access_denied` dönerse `class AuthException(val notTestUser: Boolean)` fırlatılır.
  - `interface KeySource { fun load(): String?; fun save(key: String); fun clear() }`
  - `class KeyVault(context: Context) : KeySource`. Android Keystore'da `"elyazisi_key"` takma adıyla bir AES/GCM anahtarı tutulur. Şifreli metin ve IV Base64 olarak `SharedPreferences("vault")` içinde saklanır.
  - Geçici `ping` = `generateContent` çağrısının 200 dönmesi. Görev 5 bitince `GeminiPageReader.ping` ile değiştirilir.

- [ ] **Adım 1:** Üç dosyayı yaz. Deneme düğmesi şu sırayla çalışır: accessToken → provision (her aşama ekranda yazılır) → `KeyVault.save` → ekranda "Hazır: AIza…son4".
- [ ] **Adım 2:** Derle ve yükle: `.\gradlew.bat assembleRelease`, ardından `D:\Dev\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\release\app-release.apk`. Kullanıcının telefonunda USB hata ayıklamanın açık olması gerekir; değilse kullanıcıdan açmasını iste.
- [ ] **Adım 3: Kendi hesabınla doğrula.** Beklenen: yeni proje açılmaz, çünkü masaüstü denemesinin açtığı `elyazisi-243d81c7` bulunur (görünen adı "El Yazisi Okuyucu"). Ekranda "Hazır" yazar. Uygulamayı kapatıp açınca `KeyVault.load()` aynı anahtarı döndürür.
- [ ] **Adım 4: Bir arkadaş hesabıyla doğrula** (spesifikasyon §7 risk 1). Kullanıcıdan arkadaşının e-postasını iste, Audience → Test users listesine ekle (tarayıcı paneliyle, kullanıcının onayıyla), APK'yı arkadaşın telefonuna kurdur ya da arkadaşın hesabını kullanıcının telefonuna ekletip dene. Sonucu `docs/superpowers/specs` klasörüne ve ikinci beyne not et:
  - Başarılıysa: Görev 10'da yalnızca basit yedek yol yapılır.
  - `TERMS_REQUIRED` ya da başka bir hata çıkarsa: Görev 10'a ekran görüntülü adım adım rehber eklenir. **Devam etmeden önce bu sonucu kullanıcıyla konuş.**
- [ ] **Adım 5:** Commit: `feat: google girisi, anahtar kasasi, cihaz denemesi`

### Görev 5: Gemini sayfa okuyucu (`PageReader`)

**Dosyalar:**
- Oluştur: `app/src/main/java/app/elyazisi/read/PageReader.kt`, `app/src/main/java/app/elyazisi/read/GeminiPageReader.kt`
- Test: `app/src/test/java/app/elyazisi/read/GeminiPageReaderTest.kt`

**Arayüzler:**
- Tüketir: Görev 3'teki `Http` ve `FakeHttp`.
- Üretir:
  - `interface PageReader { suspend fun read(jpeg: ByteArray): String }`
  - `sealed class ReadError : Exception() { object NoInternet; object QuotaExceeded; object InvalidKey; data class Failed(val detail: String) }`
  - `class GeminiPageReader(http: Http, apiKey: () -> String, model: String = GEMINI_MODEL) : PageReader` ve `suspend fun ping(key: String): Boolean`
  - `const val BLANK_PAGE = "[boş sayfa]"`
- `GEMINI_MODEL`: Bu görevde AI Studio'nun hız sınırı sayfasına bakılarak, ücretsiz katmanda günlük istek sınırı en yüksek olan kararlı Flash modeli seçilir (örneğin `gemini-2.5-flash`). Seçimin gerekçesi bir satır yorumla yazılır.
- İstek: `POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`, başlıkta `x-goog-api-key`. Gövde: `contents[0].parts = [{inline_data:{mime_type:"image/jpeg", data:<base64>}}, {text: PROMPT}]`, `generationConfig.temperature = 0`.
- `PROMPT` (birebir):
  > Bu görüntüdeki el yazısını olduğu gibi yazıya dök. Düzeltme, özet veya yorum ekleme. Satır ve paragraf yapısını koru. Türkçe karakterleri (ç, ğ, ı, İ, ö, ş, ü) doğru kullan. Okuyamadığın kelimenin yerine [?] yaz. Yalnızca metni döndür.
- Yanıt: `candidates[0].content.parts[*].text` birleştirilir ve kırpılır. Aday ya da metin yoksa `BLANK_PAGE` döner.
- Hata eşleme: 429 → `QuotaExceeded`. 400 veya 403 ve gövdede `API_KEY_INVALID` ya da `PERMISSION_DENIED` → `InvalidKey`. `IOException` → `NoInternet`. Diğer durumlar → `Failed`.

- [ ] **Adım 1: Başarısız testleri yaz:**
  - `buildsRequestWithImageAndPrompt`: Gönderilen gövdede base64 görsel ve `PROMPT` metni bulunmalı, başlıkta `x-goog-api-key` olmalıdır.
  - `joinsCandidateText`: Yanıtta iki parça `"Merhaba "` ve `"dünya\nşiş"` var. Sonuç `"Merhaba dünya\nşiş"` olmalıdır.
  - `emptyCandidateReturnsBlankMarker`: Yanıt `{"candidates":[]}` ya da `promptFeedback.blockReason` içeriyor. Sonuç `BLANK_PAGE` olmalıdır.
  - `maps429ToQuota`, `mapsInvalidKey`, `mapsIOExceptionToNoInternet`
- [ ] **Adım 2:** Testleri çalıştır. Beklenen: FAIL.
- [ ] **Adım 3:** İki dosyayı yaz. Görev 4'teki geçici `ping` işlevini `GeminiPageReader.ping` ile değiştir.
- [ ] **Adım 4:** Testleri çalıştır. Beklenen: PASS.
- [ ] **Adım 5:** Commit: `feat: gemini sayfa okuyucu`

### Görev 6: Word yazıcı (`DocxWriter`)

**Dosyalar:**
- Oluştur: `app/src/main/java/app/elyazisi/export/DocxWriter.kt`
- Test: `app/src/test/java/app/elyazisi/export/DocxWriterTest.kt`

**Arayüzler:**
- Üretir: `object DocxWriter { fun write(pages: List<String>, out: OutputStream) }`
- ZIP içeriği: `[Content_Types].xml`, `_rels/.rels`, `word/document.xml`. Her metin satırı ayrı bir `<w:p><w:r><w:t xml:space="preserve">…</w:t></w:r></w:p>` olur. Boş satır boş bir `<w:p/>` olur. İki sayfa arasına `<w:p><w:r><w:br w:type="page"/></w:r></w:p>` eklenir. Kodlama UTF-8'dir.

- [ ] **Adım 1: Başarısız testleri yaz** (ZIP `ZipInputStream` ile açılır):
  - `containsRequiredParts`: Üç parça da bulunmalıdır.
  - `oneParagraphPerLineAndPageBreakBetweenPages`: `write(listOf("a\nb", "c"))` sonucunda 3 metinli `<w:p>` ve 1 adet `w:type="page"` olmalıdır.
  - `escapesXmlAndKeepsTurkish`: `"Ş & ğ <ı> \"İ\""` girdisi için `document.xml` içinde `Ş &amp; ğ &lt;ı&gt;` ve `İ` bulunmalı; ayrıca dosya `javax.xml.parsers.DocumentBuilderFactory` ile hatasız ayrıştırılmalıdır.
- [ ] **Adım 2:** Testleri çalıştır. Beklenen: FAIL.
- [ ] **Adım 3:** `DocxWriter.kt` dosyasını yaz.
- [ ] **Adım 4:** Testleri çalıştır. Beklenen: PASS. Ek olarak elle kontrol: üretilen örnek bir dosyayı Word ya da LibreOffice'te açınca hata vermemeli.
- [ ] **Adım 5:** Commit: `feat: docx yazici`

### Görev 7: Tek belge kaydı (`WorkStore`)

**Dosyalar:**
- Oluştur: `app/src/main/java/app/elyazisi/work/WorkStore.kt`
- Test: `app/src/test/java/app/elyazisi/work/WorkStoreTest.kt`

**Arayüzler:**
- Üretir:
  - `enum class PageStatus { PENDING, DONE, FAILED }`
  - `@Serializable data class Page(val id: String, val imageFile: String, val text: String = "", val status: PageStatus = PageStatus.PENDING)`
  - `@Serializable data class Work(val pages: List<Page> = emptyList())`
  - `class WorkStore(dir: File)` içinde `fun load(): Work`, `fun save(work: Work)`, `fun addImage(jpeg: ByteArray): Page`, `fun imageBytes(page: Page): ByteArray`, `fun clear()`
- Dosya düzeni: `dir/current/work.json` ve `dir/current/<id>.jpg`. `save` önce `work.json.tmp` dosyasına yazar, sonra yeniden adlandırır; yarım yazılmış dosya kalmaz. `clear` yalnızca `dir/current` klasörünü siler.

- [ ] **Adım 1: Başarısız testleri yaz** (`TemporaryFolder` ile):
  - `reloadAfterSaveReturnsSameWork`: Yeni bir `WorkStore` örneğiyle `load()` çağrıldığında aynı sayfalar, metinler ve durumlar gelmelidir.
  - `addImageStoresBytes`: `imageBytes(addImage(b))` sonucu `b` ile aynı olmalıdır.
  - `clearRemovesEverything`: `clear()` sonrasında `load().pages` boş olmalı ve jpg dosyaları silinmiş olmalıdır.
  - `missingOrCorruptJsonLoadsEmpty`: Bozuk bir `work.json` dosyası çökmeye yol açmamalı, boş `Work` dönmelidir.
- [ ] **Adım 2:** Testleri çalıştır. Beklenen: FAIL.
- [ ] **Adım 3:** `WorkStore.kt` dosyasını yaz.
- [ ] **Adım 4:** Testleri çalıştır. Beklenen: PASS.
- [ ] **Adım 5:** Commit: `feat: tek belge kaydi`

### Görev 8: PDF yazıcı ve dışa aktarma (`PdfWriter`, `Exporter`)

**Dosyalar:**
- Oluştur: `app/src/main/java/app/elyazisi/export/PdfWriter.kt`, `app/src/main/java/app/elyazisi/export/Exporter.kt`, `app/src/main/res/xml/file_paths.xml` (gerekirse)
- Test: `app/src/test/java/app/elyazisi/export/ExporterTest.kt`, `app/src/androidTest/java/app/elyazisi/export/PdfWriterTest.kt`

**Arayüzler:**
- Üretir:
  - `object PdfWriter { fun write(pages: List<String>, out: OutputStream): Int }` Dönen değer PDF sayfa sayısıdır. A4 boyutu 595×842 pt, kenar boşluğu 50 pt, yazı 12 sp karşılığı. Metin `StaticLayout` ile sarılır. Bir kâğıt sayfasının metni A4'e sığmazsa yeni PDF sayfasına geçilir. Her kâğıt sayfası yeni bir PDF sayfasından başlar.
  - `object Exporter` içinde `fun fileName(now: LocalDateTime, ext: String): String` (`elyazisi-YYYYMMDD-HHMM.ext`), `fun saveToDownloads(context: Context, name: String, mime: String, write: (OutputStream) -> Unit): Uri` (MediaStore.Downloads, API 29 ve üstü; API 26–28 için `Environment.DIRECTORY_DOWNLOADS` kullanılır ve manifest'e `maxSdkVersion="28"` ile `WRITE_EXTERNAL_STORAGE` izni eklenir) ve `fun share(context: Context, uri: Uri, mime: String)`.
  - MIME türleri: `application/vnd.openxmlformats-officedocument.wordprocessingml.document` ve `application/pdf`.

- [ ] **Adım 1: Başarısız testleri yaz:**
  - `fileNameFormat`: `fileName(LocalDateTime.of(2026,12,8,18,5), "docx")` sonucu `"elyazisi-20261208-1805.docx"` olmalıdır.
  - Cihaz testi `longTextSpansMultiplePdfPages`: 200 satırlık tek bir kâğıt sayfası en az 2 PDF sayfası üretmelidir; `write(listOf("a","b"))` sonucu 2 olmalıdır.
- [ ] **Adım 2:** Testleri çalıştır (`testDebugUnitTest` ve telefon bağlıyken `connectedDebugAndroidTest`). Beklenen: FAIL.
- [ ] **Adım 3:** İki dosyayı yaz.
- [ ] **Adım 4:** Testleri çalıştır. Beklenen: PASS.
- [ ] **Adım 5:** Commit: `feat: pdf yazici ve disa aktarma`

### Görev 9: Arayüz ve akış (ViewModel ve üç ekran)

**Dosyalar:**
- Oluştur: `app/src/main/java/app/elyazisi/ui/AppViewModel.kt`, `ui/SetupScreen.kt`, `ui/PagesScreen.kt`, `ui/ReviewScreen.kt`, `app/src/main/res/values/strings.xml`
- Değiştir: `MainActivity.kt` (deneme düğmesi kaldırılır, ekranlar arası geçiş eklenir)
- Test: `app/src/test/java/app/elyazisi/ui/AppViewModelTest.kt`

**Arayüzler:**
- Tüketir: `KeyProvisioner`, `GoogleAuth`, `KeyVault`, `PageReader`, `WorkStore`, `DocxWriter`, `PdfWriter`, `Exporter`.
- Üretir: `class AppViewModel(store: WorkStore, reader: PageReader, keys: KeySource)` içinde `fun addScanned(jpegs: List<ByteArray>)`, `fun move(from: Int, to: Int)`, `fun delete(id: String)`, `fun readAll()` (PENDING ve FAILED sayfaları sırayla okur, her sayfadan sonra `store.save`), `fun retry(id: String)`, `fun editText(id: String, text: String)` (her değişiklikte kaydeder), `fun newDocument()` (onaydan sonra `store.clear`), `val state: StateFlow<UiState>`. Testlerde `KeySource` için bellekte çalışan sahte bir sınıf kullanılır.
- Ekranlar spesifikasyon §5'teki akışa uyar. Tarama: `GmsDocumentScanning.getClient(GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setResultFormats(RESULT_FORMAT_JPEG).setScannerMode(SCANNER_MODE_FULL).build())`.
- Metinler (birebir, `strings.xml` içinde):
  - Tanıtım: "El yazını Word'e çevirir. Ücretsiz. Bir kez Google ile giriş yapman gerekiyor."
  - Gizlilik (tanıtımda bir kez gösterilir): "Sayfaların okunmak için Google Gemini'ye gönderilir. Ücretsiz kullanımda Google bu verileri ürünlerini geliştirmek için kullanabilir."
  - Kurulum: "Hazırlanıyor… (yaklaşık 20 sn)"
  - İlerleme: "%1$d/%2$d okunuyor…"
  - İnternet yok: "İnternet bağlantısı yok. Sayfaların kaydedildi, bağlanınca tekrar dene."
  - Kota: "Bugünkü ücretsiz hakkın doldu. Yarın sıfırlanır. Okunan sayfalar kaydedildi."
  - Test kullanıcısı değil: "Bu hesap henüz eklenmemiş. Uygulamayı gönderen kişiden e-postanı eklemesini iste."
  - Yeni belge onayı: "Şu anki çalışma silinecek, emin misin?"
  - Düğmeler: "Google ile giriş yap", "Başka yolla dene", "Sayfa tara", "Oku", "Tekrar oku", "Word olarak kaydet", "PDF olarak kaydet", "Paylaş", "Yeni belge"
- `InvalidKey` alınırsa `keys.clear()` çağrılır ve kurulum ekranına dönülür. `TERMS_REQUIRED` ya da `FAILED` alınırsa "Başka yolla dene" öne çıkarılır.

- [ ] **Adım 1: Başarısız testleri yaz** (sahte `PageReader` ve geçici klasördeki `WorkStore` ile):
  - `quotaMidBatchKeepsDonePages`: 3 sayfa var; okuyucu 1. sayfada metin döndürüyor, 2. sayfada `QuotaExceeded` fırlatıyor. Sonuçta 1. sayfa DONE ve diskte kayıtlı olmalı, 2. ve 3. sayfa PENDING kalmalı, durum mesajı kota metni olmalıdır.
  - `readAllSkipsDonePages`: DONE durumundaki sayfa yeniden okunmamalıdır.
  - `editTextPersistsImmediately`: `editText` sonrası yeni bir `WorkStore.load()` yeni metni döndürmelidir.
  - `newDocumentClearsStore`
  - `invalidKeyClearsVaultAndGoesToSetup`
- [ ] **Adım 2:** Testleri çalıştır. Beklenen: FAIL.
- [ ] **Adım 3:** ViewModel'i ve üç ekranı yaz.
- [ ] **Adım 4:** Testleri çalıştır. Beklenen: PASS.
- [ ] **Adım 5: Telefonda elle doğrula** (release APK'yı yükle): 3 sayfa tara → sırasını değiştir → oku → bir metni düzelt → uygulamayı kapatıp aç (düzeltme duruyor olmalı) → Word ve PDF olarak kaydet (İndirilenler klasöründe görünmeli, Word'de ve PDF okuyucuda açılmalı) → Paylaş → Yeni belge (onay sorulmalı, sonra liste boşalmalı). İnternet kapalıyken Oku'ya basınca doğru mesaj çıkmalı.
- [ ] **Adım 6:** Commit: `feat: arayuz ve akis`

### Görev 10: Yedek anahtar yolu

**Dosyalar:**
- Değiştir: `ui/SetupScreen.kt`, `AppViewModel.kt`
- Test: `app/src/test/java/app/elyazisi/ui/ManualKeyTest.kt`

**Arayüzler:**
- Üretir: `fun extractKey(clip: String?): String?` Kırpılmış metin `^AIza[0-9A-Za-z_-]{35}$` kalıbına uyuyorsa anahtarı, uymuyorsa null döndürür.
- Akış: "Başka yolla dene" → `https://aistudio.google.com/apikey` tarayıcıda açılır. Uygulama öne geldiğinde (`ON_RESUME`) pano okunur; `extractKey` bir anahtar döndürürse `ping` ile test edilir, sonra `keys.save` çağrılır ve ana ekrana geçilir. Elle yapıştırma kutusu ve "Kaydet" düğmesi de bulunur. Anahtar çalışmazsa mesaj: "Anahtar çalışmadı, tekrar kopyalamayı dene."
- Görev 4 Adım 4'te arkadaş hesabıyla deneme başarısız olduysa: her adımın yanına ekran görüntüsü eklenir (`res/drawable/rehber_1..3.png`; görüntüler tarayıcı panelinden alınır, kişisel bilgiler kırpılır).

- [ ] **Adım 1: Başarısız testleri yaz:** `extractKey("  AIza" + "a".repeat(35) + "\n")` anahtarı döndürmeli; `extractKey("merhaba")`, `extractKey(null)` ve `extractKey("AIza123")` null döndürmelidir.
- [ ] **Adım 2:** Testleri çalıştır. Beklenen: FAIL.
- [ ] **Adım 3:** Kodu yaz.
- [ ] **Adım 4:** Testleri çalıştır (PASS). Ardından telefonda elle kontrol: AI Studio'da anahtarı kopyala, uygulamaya dön; anahtar otomatik alınmalı.
- [ ] **Adım 5:** Commit: `feat: yedek anahtar yolu`

### Görev 11: Dağıtım ve arkadaş rehberi

**Dosyalar:**
- Oluştur: `docs/ARKADAS-KURULUM.md` (bir sayfa, Türkçe: APK'yı aç → "bilinmeyen kaynaklara izin ver" → kur → Google ile giriş yap → "doğrulanmadı" uyarısında Devam), `docs/ARKADAS-EKLEME.md` (benim için: konsolda Audience → Test users → e-posta ekle; kalan sınır 100 kişi)

- [ ] **Adım 1:** Belgeleri yaz.
- [ ] **Adım 2:** Son derlemeyi yap ve kontrol et: `.\gradlew.bat clean testDebugUnitTest assembleRelease`. Beklenen: tüm testler PASS. APK'yı `D:\auto_word\dist\elyazisi.apk` adıyla kopyala.
- [ ] **Adım 3:** Uçtan uca elle kontrol: Uygulamayı telefondan sil ve yeniden kur. Google ile giriş yapıldığında yeni proje açılmamalı, var olan anahtar bulunmalıdır (İnceleme Odağı 3).
- [ ] **Adım 4:** İkinci beyindeki proje notunu güncelle (durum: v1 hazır, APK yolu, açık riskler).
- [ ] **Adım 5:** Commit: `docs: dagitim ve arkadas rehberi`
