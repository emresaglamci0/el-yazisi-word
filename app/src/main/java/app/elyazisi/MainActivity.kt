package app.elyazisi

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelProvider
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.elyazisi.export.CsvWriter
import app.elyazisi.export.DocxWriter
import app.elyazisi.export.Exporter
import app.elyazisi.export.FormExport
import app.elyazisi.export.MIME_CSV
import app.elyazisi.export.MIME_DOCX
import app.elyazisi.export.MIME_PDF
import app.elyazisi.export.MIME_XLSX
import app.elyazisi.export.PdfWriter
import app.elyazisi.export.XlsxWriter
import app.elyazisi.key.GoogleAuth
import app.elyazisi.key.KeyProvisioner
import app.elyazisi.key.KeyVault
import app.elyazisi.net.UrlConnectionHttp
import app.elyazisi.read.GeminiFormReader
import app.elyazisi.read.GeminiPageReader
import app.elyazisi.read.ReadError
import app.elyazisi.ui.AppViewModel
import app.elyazisi.ui.ExportKind
import app.elyazisi.ui.FallbackScreen
import app.elyazisi.ui.EditScreen
import app.elyazisi.ui.Msg
import app.elyazisi.ui.ProjectScreen
import app.elyazisi.ui.ProjectsScreen
import app.elyazisi.ui.ResearchPrefs
import app.elyazisi.ui.form.FormReviewScreen
import app.elyazisi.ui.form.ParticipantScreen
import app.elyazisi.ui.form.TemplateScreen
import app.elyazisi.ui.Screen
import app.elyazisi.ui.SettingsScreen
import app.elyazisi.ui.SetupScreen
import app.elyazisi.ui.UiState
import app.elyazisi.ui.ConfirmDialog
import app.elyazisi.ui.StartupNotice
import app.elyazisi.ui.res
import app.elyazisi.ui.scannedJpeg
import app.elyazisi.ui.theme.ElYaziTheme
import app.elyazisi.ui.theme.ThemeChoice
import app.elyazisi.ui.theme.ThemePrefs
import app.elyazisi.work.EXTRA_PROJECT_ID
import app.elyazisi.work.ExpiryWorker
import app.elyazisi.work.ProjectStore
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    // Registers an ActivityResult launcher, so it must exist before STARTED.
    private val auth = GoogleAuth(this)
    private val factory = viewModelFactory {
        initializer {
            val http = UrlConnectionHttp()
            val keys = KeyVault(applicationContext)
            val provisioner = KeyProvisioner(http, ping = { GeminiPageReader(http, { "" }).ping(it) })
            AppViewModel(
                store = ProjectStore(filesDir),
                reader = GeminiPageReader(http, apiKey = { keys.load() ?: throw ReadError.InvalidKey }),
                keys = keys,
                provision = provisioner::provision,
                ping = { GeminiPageReader(http, { "" }).ping(it) },
                formReader = GeminiFormReader(http, apiKey = { keys.load() ?: throw ReadError.InvalidKey }),
            )
        }
    }
    private val vm: AppViewModel by lazy { ViewModelProvider(this, factory)[AppViewModel::class.java] }

    private val scanLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val uris = GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pages?.map { it.imageUri }.orEmpty()
        lifecycleScope.launch {
            try {
                val jpegs = withContext(Dispatchers.IO) { uris.map { scannedJpeg(contentResolver, it) } }
                // The open project may have closed meanwhile; then the scan still becomes a project.
                newScanPending = false
                val open = vm.state.value.open
                when {
                    scanTarget == ScanTarget.ADD_TO_OPEN && open != null -> vm.addPages(jpegs)
                    scanTarget == ScanTarget.ADD_FORMS && open?.form != null -> vm.addForms(jpegs)
                    scanTarget == ScanTarget.NEW_FORM || scanTarget == ScanTarget.ADD_FORMS -> { vm.newFormFromScan(jpegs, pagesPerForm); newScanPending = true }
                    else -> { vm.newProjectFromScan(jpegs); newScanPending = true }
                }
            } catch (e: Exception) {
                toast(R.string.msg_page_read_failed)
            }
        }
    }

    private enum class ScanTarget { NEW_PROJECT, ADD_TO_OPEN, NEW_FORM, ADD_FORMS }
    // Set before launching the scanner; saved so a rotation while scanning keeps it.
    private var scanTarget = ScanTarget.NEW_PROJECT
    private var pagesPerForm = 1

    private val researchPrefs by lazy { ResearchPrefs(this) }
    private var research by mutableStateOf(false)
    // The manual key screen opened from Settings goes back there, not to setup.
    private var fallbackFromSettings = false

    private val themePrefs by lazy { ThemePrefs(this) }
    // Settings screen calls setTheme(); the state drives recomposition and the choice is persisted.
    private var themeChoice by mutableStateOf(ThemeChoice.LIGHT)
    fun setTheme(t: ThemeChoice) { themeChoice = t; themePrefs.set(t) }

    // Notification permission: asked once (API 33+), after the first new project actually opens.
    private val notifPrefs by lazy { getSharedPreferences("notif", MODE_PRIVATE) }
    private var askPending by mutableStateOf(false)
    // True from a NEW_PROJECT scan until the VM reports its outcome; the ask comes only after PAGES_ADDED.
    private var newScanPending by mutableStateOf(false)
    private var showAsk by mutableStateOf(false)
    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private fun needsNotifAsk() = Build.VERSION.SDK_INT >= 33 && !notifPrefs.getBoolean("notif_asked", false) &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    // Without a key (SETUP/FALLBACK) a notification tap must not jump into a project.
    private fun openFromIntent(i: Intent?) = i?.getStringExtra(EXTRA_PROJECT_ID)?.let {
        if (vm.state.value.screen != Screen.SETUP && vm.state.value.screen != Screen.FALLBACK) vm.openProject(it)
        i.removeExtra(EXTRA_PROJECT_ID)
    }

    private var started = false
    override fun onStart() {
        super.onStart()
        if (started) vm.refresh() // the first start was already covered by the ViewModel's init
        started = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFromIntent(intent)
    }

    private var pendingExport: ExportKind? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val kind = pendingExport.also { pendingExport = null } ?: return@registerForActivityResult
        if (granted) export(kind) else toast(R.string.msg_permission_needed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        themeChoice = themePrefs.get()
        savedInstanceState?.getString(SCAN_TARGET)?.let { scanTarget = ScanTarget.valueOf(it) }
        savedInstanceState?.let { pagesPerForm = it.getInt(PAGES_PER_FORM, 1); fallbackFromSettings = it.getBoolean(FALLBACK_FROM_SETTINGS) }
        research = researchPrefs.enabled()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "expiry", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<ExpiryWorker>(1, TimeUnit.DAYS).build(),
        )
        if (savedInstanceState == null) openFromIntent(intent)
        setContent {
            ElYaziTheme(themeChoice) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        val state by vm.state.collectAsState()
                        val snackbar = remember { SnackbarHostState() }
                        Screens(state, snackbar)
                        LaunchedEffect(state.message) {
                            if (newScanPending && state.message != null) { newScanPending = false; if (state.message == Msg.PAGES_ADDED) askPending = needsNotifAsk() }
                        }
                        LaunchedEffect(askPending, state.open) {
                            if (askPending && state.open != null) { askPending = false; showAsk = true }
                        }
                        if (showAsk) {
                            val done = { showAsk = false; notifPrefs.edit().putBoolean("notif_asked", true).apply() }
                            ConfirmDialog(R.string.izin_aciklama, R.string.izin_evet, onConfirm = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, onDismiss = done, dismiss = R.string.izin_hayir)
                        }
                        if (state.screen != Screen.SETUP && state.screen != Screen.FALLBACK) Messages(state, snackbar)
                        // rememberSaveable: once per launch, not again on recreation.
                        var showNotice by rememberSaveable { mutableStateOf(!notifPrefs.getBoolean("notice_hidden", false)) }
                        if (showNotice) StartupNotice { hide ->
                            showNotice = false
                            if (hide) notifPrefs.edit().putBoolean("notice_hidden", true).apply()
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SCAN_TARGET, scanTarget.name)
        outState.putInt(PAGES_PER_FORM, pagesPerForm)
        outState.putBoolean(FALLBACK_FROM_SETTINGS, fallbackFromSettings)
    }

    @Composable
    private fun Screens(state: UiState, snackbar: SnackbarHostState) {
        when (state.screen) {
            Screen.SETUP -> SetupScreen(state, onGoogle = { vm.setup(auth::accessToken) }, onFallback = { vm.show(Screen.FALLBACK) })
            Screen.FALLBACK -> {
                val back = { vm.show(if (fallbackFromSettings) Screen.SETTINGS else Screen.SETUP); fallbackFromSettings = false }
                BackHandler(onBack = back)
                FallbackScreen(state, vm::submitManualKey, ::openStudio, ::clipboardText, back)
            }
            Screen.PROJECTS -> {
                LaunchedEffect(Unit) { fallbackFromSettings = false } // a key saved from Settings lands here
                ProjectsScreen(state, vm, snackbar, onScan = { scan(ScanTarget.NEW_PROJECT) }, research, researchPrefs) { pagesPerForm = it; scan(ScanTarget.NEW_FORM) }
            }
            Screen.PROJECT -> {
                BackHandler(onBack = vm::closeProject)
                ProjectScreen(state, vm, snackbar, onAddPages = { scan(ScanTarget.ADD_TO_OPEN) }, onExport = ::export)
            }
            Screen.EDIT -> {
                BackHandler { vm.show(Screen.PROJECT) }
                EditScreen(state, vm, snackbar)
            }
            Screen.SETTINGS -> {
                BackHandler { vm.show(Screen.PROJECTS) }
                SettingsScreen(
                    vm, snackbar, themeChoice, ::setTheme, research,
                    onResearch = { research = it; researchPrefs.set(it) },
                    onChangeKey = { fallbackFromSettings = true; vm.show(Screen.FALLBACK) },
                )
            }
            Screen.TEMPLATE -> {
                BackHandler { if (state.open?.form?.template != null) vm.show(Screen.FORM_REVIEW) else vm.closeProject() }
                TemplateScreen(state, vm, snackbar)
            }
            Screen.FORM_REVIEW -> {
                BackHandler(onBack = vm::closeProject)
                FormReviewScreen(state, vm, snackbar, onAddForms = {
                    pagesPerForm = state.open?.form?.pagesPerForm ?: 1
                    scan(ScanTarget.ADD_FORMS)
                }, onExport = ::export)
            }
            Screen.PARTICIPANT -> {
                BackHandler { vm.show(Screen.FORM_REVIEW) }
                ParticipantScreen(state, vm, snackbar)
            }
        }
    }

    /** Shows VM messages on the screens' own snackbar host (placed above their buttons); each is cleared once shown. */
    @Composable
    private fun Messages(state: UiState, host: SnackbarHostState) {
        val msg = state.message
        val text = msg?.let { stringResource(it.res, state.addedCount) }
        LaunchedEffect(msg, text) {
            if (msg == null || text == null) return@LaunchedEffect
            // Errors stay until dismissed; "N sayfa eklendi" is a short confirmation.
            val info = msg == Msg.PAGES_ADDED
            host.showSnackbar(text, withDismissAction = !info, duration = if (info) SnackbarDuration.Short else SnackbarDuration.Indefinite)
            vm.dismissMessage()
        }
    }

    private fun openStudio() = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))

    private fun clipboardText(): String? =
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

    private fun scan(target: ScanTarget) {
        scanTarget = target
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setResultFormats(RESULT_FORMAT_JPEG)
            .setScannerMode(SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(this)
            .addOnSuccessListener { scanLauncher.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { toast(R.string.msg_scan_failed) }
    }

    private fun export(kind: ExportKind) {
        if (Build.VERSION.SDK_INT < 29 &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingExport = kind
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        vm.state.value.open?.form?.let { return exportForm(it, kind) }
        val texts = vm.state.value.open?.pages.orEmpty().map { it.text }
        val word = kind == ExportKind.WORD
        val mime = if (word) MIME_DOCX else MIME_PDF
        lifecycleScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    Exporter.saveToDownloads(this@MainActivity, Exporter.fileName(LocalDateTime.now(), if (word) "docx" else "pdf"), mime) {
                        if (word) DocxWriter.write(texts, it) else PdfWriter.write(texts, it)
                    }
                }
                if (kind == ExportKind.SHARE) Exporter.share(this@MainActivity, uri, mime) else toast(R.string.msg_saved)
            } catch (e: Exception) {
                toast(R.string.msg_export_failed)
            }
        }
    }

    /** Excel = Veri, Sözlük, Şüpheliler sheets; CSV and Word carry the Veri table; Paylaş shares the Excel file. */
    private fun exportForm(form: app.elyazisi.form.FormData, kind: ExportKind) {
        val (ext, mime) = when (kind) {
            ExportKind.CSV -> "csv" to MIME_CSV
            ExportKind.WORD -> "docx" to MIME_DOCX
            else -> "xlsx" to MIME_XLSX
        }
        lifecycleScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    Exporter.saveToDownloads(this@MainActivity, Exporter.fileName(LocalDateTime.now(), ext, "elyazisi-veri"), mime) { out ->
                        when (kind) {
                            ExportKind.CSV -> CsvWriter.write(FormExport.veriText(form), out)
                            ExportKind.WORD -> DocxWriter.writeTable(FormExport.veriText(form).map { r -> r.map { it.orEmpty() } }, out)
                            else -> XlsxWriter.write(FormExport.tables(form).toList(), out)
                        }
                    }
                }
                if (kind == ExportKind.SHARE) Exporter.share(this@MainActivity, uri, mime) else toast(R.string.msg_saved)
            } catch (e: Exception) {
                toast(R.string.msg_export_failed)
            }
        }
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
}

private const val SCAN_TARGET = "scanTarget"
private const val PAGES_PER_FORM = "pagesPerForm"
private const val FALLBACK_FROM_SETTINGS = "fallbackFromSettings"
