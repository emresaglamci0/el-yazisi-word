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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.elyazisi.export.DocxWriter
import app.elyazisi.export.Exporter
import app.elyazisi.export.MIME_DOCX
import app.elyazisi.export.MIME_PDF
import app.elyazisi.export.PdfWriter
import app.elyazisi.key.GoogleAuth
import app.elyazisi.key.KeyProvisioner
import app.elyazisi.key.KeyVault
import app.elyazisi.net.UrlConnectionHttp
import app.elyazisi.read.GeminiPageReader
import app.elyazisi.read.ReadError
import app.elyazisi.ui.AppViewModel
import app.elyazisi.ui.ExportKind
import app.elyazisi.ui.FallbackScreen
import app.elyazisi.ui.PagesScreen
import app.elyazisi.ui.ReviewScreen
import app.elyazisi.ui.Screen
import app.elyazisi.ui.SetupScreen
import app.elyazisi.ui.scannedJpeg
import app.elyazisi.ui.theme.ElYaziTheme
import app.elyazisi.ui.theme.ThemeChoice
import app.elyazisi.ui.theme.ThemePrefs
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
                if (vm.state.value.open != null) vm.addPages(jpegs) else vm.newProjectFromScan(jpegs)
            } catch (e: Exception) {
                toast(R.string.msg_page_read_failed)
            }
        }
    }

    private val themePrefs by lazy { ThemePrefs(this) }
    // Settings screen calls setTheme(); the state drives recomposition and the choice is persisted.
    private var themeChoice by mutableStateOf(ThemeChoice.LIGHT)
    fun setTheme(t: ThemeChoice) { themeChoice = t; themePrefs.set(t) }

    private var pendingExport: ExportKind? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val kind = pendingExport.also { pendingExport = null } ?: return@registerForActivityResult
        if (granted) export(kind) else toast(R.string.msg_permission_needed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        themeChoice = themePrefs.get()
        setContent {
            ElYaziTheme(themeChoice) {
                Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                    val state by vm.state.collectAsState()
                    when (state.screen) {
                        Screen.SETUP -> SetupScreen(state, onGoogle = { vm.setup(auth::accessToken) }, onFallback = { vm.show(Screen.FALLBACK) })
                        Screen.FALLBACK -> {
                            BackHandler { vm.show(Screen.SETUP) }
                            FallbackScreen(state, vm::submitManualKey, ::openStudio, ::clipboardText) { vm.show(Screen.SETUP) }
                        }
                        // Temporary wiring; Task 4 brings the real screens.
                        Screen.PROJECTS, Screen.SETTINGS -> PagesScreen(state, vm, onScan = ::scan)
                        Screen.PROJECT -> {
                            BackHandler(onBack = vm::closeProject)
                            PagesScreen(state, vm, onScan = ::scan)
                        }
                        Screen.EDIT -> ReviewScreen(state, vm, onExport = ::export)
                    }
                }
            }
        }
    }

    private fun openStudio() = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))

    private fun clipboardText(): String? =
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

    private fun scan() {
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

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
}
