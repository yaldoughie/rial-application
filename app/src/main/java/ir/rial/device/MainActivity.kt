package ir.rial.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import ir.rial.device.ui.ConfirmDialog
import ir.rial.device.ui.DashActions
import ir.rial.device.ui.DashboardScreen
import ir.rial.device.ui.PairScreen
import ir.rial.device.ui.RialTheme
import ir.rial.device.ui.ScannerScreen
import ir.rial.device.ui.SendersScreen
import ir.rial.device.ui.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private lateinit var prefs: Prefs
    private var ui by mutableStateOf(UiState())
    private var scanning by mutableStateOf(false)
    private var choosingSenders by mutableStateOf(false)
    private var pairing by mutableStateOf(false)
    private var pairError by mutableStateOf<String?>(null)
    private var smsDisclosureAfterPair by mutableStateOf<Boolean?>(null)
    private val smsPermissions = listOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.keys.any(smsPermissions::contains) && missingSmsPermissions().isEmpty() && prefs.allowedSenders.isEmpty()) {
            choosingSenders = true
        }
        refresh()
        ensureRunning()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        ForwarderService.ensureChannels(this)

        setContent {
            RialTheme {
                val screen = when {
                    scanning -> "scan"
                    ui.paired && choosingSenders -> "senders"
                    ui.paired -> "dash"
                    else -> "pair"
                }
                AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { s ->
                    when (s) {
                        "scan" -> ScannerScreen(
                            onResult = { scanning = false; handleQr(it) },
                            onClose = { scanning = false },
                        )
                        "dash" -> DashboardScreen(ui, actions)
                        "senders" -> SendersScreen(
                            onClose = { choosingSenders = false },
                            onSaved = {
                                choosingSenders = false
                                toast("فرستنده‌های واریز ذخیره شدند")
                                ensureRunning()
                                refresh()
                            },
                        )
                        else -> PairScreen(
                            initialApi = prefs.apiUrl,
                            loading = pairing,
                            error = pairError,
                            onScan = { pairError = null; scanning = true },
                            onPair = { api, code -> doPair(api, code) },
                        )
                    }
                }
                smsDisclosureAfterPair?.let { afterPair ->
                    ConfirmDialog(
                        title = "دسترسی به پیامک‌ها",
                        text = "ریال برای تطبیق خودکار واریزها، پیامک‌های جدید و صندوق پیامک را روی گوشی بررسی می‌کند. " +
                            "بررسی پیامک‌های واریز در پس‌زمینه هم ادامه دارد. برای واریزهای معتبر از فرستنده‌های انتخاب‌شده، " +
                            "شناسه فرستنده، مبلغ، زمان پیامک و شناسه‌های تطبیق به سرور ریال متصل ارسال می‌شوند. " +
                            "متن پیامک، رمز یک‌بارمصرف، موجودی و شماره کارت یا حساب روی گوشی می‌مانند.",
                        confirm = "ادامه",
                        onConfirm = {
                            smsDisclosureAfterPair = null
                            requestSmsPermissions(afterPair)
                        },
                        onDismiss = { smsDisclosureAfterPair = null },
                        danger = false,
                    )
                }
                LaunchedEffect(Unit) { refresh() }
            }
        }

        // Live refresh while visible: every 2 s plus whenever the service finishes a round.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                StatusBus.listener = { refresh() }
                ensureRunning()
                try {
                    while (true) {
                        refresh()
                        delay(2000)
                    }
                } finally {
                    StatusBus.listener = null
                }
            }
        }
    }

    private val actions by lazy {
        DashActions(
            requestSms = { smsDisclosureAfterPair = false },
            requestNotif = {
                if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            },
            requestBattery = { askBatteryExemption() },
            openAppSettings = {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            },
            sync = { ForwarderService.kick(this); toast("در حال همگام‌سازی…") },
            unpair = { unpair() },
            openSenders = { choosingSenders = true },
        )
    }

    private fun missingSmsPermissions() = smsPermissions.filter {
        ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
    }

    private fun requestSmsPermissions(afterPair: Boolean) {
        val missingSms = missingSmsPermissions()
        val permissions = buildList {
            addAll(missingSms)
            if (afterPair && Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (afterPair && missingSms.isEmpty()) choosingSenders = true
        if (permissions.isNotEmpty()) permLauncher.launch(permissions.toTypedArray())
    }

    private fun refresh() {
        lifecycleScope.launch {
            ui = withContext(Dispatchers.IO) { UiState.load(this@MainActivity) }
        }
    }

    private fun ensureRunning() {
        val s = UiState.load(this)
        if (s.paired && !s.revoked) {
            FlushWorker.schedule(this)
            ForwarderService.kick(this)
        }
    }

    @SuppressLint("BatteryLife")
    private fun askBatteryExemption() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun handleQr(text: String) {
        try {
            val o = JSONObject(text.trim())
            doPair(o.getString("api"), o.getString("code"))
        } catch (_: Exception) {
            pairError = "این کد QR متعلق به ریال نیست. کد اتصال دستگاه را از پنل اسکن کنید."
        }
    }

    private fun doPair(api: String, code: String) {
        if (pairing) return
        pairing = true
        pairError = null
        lifecycleScope.launch {
            try {
                val r = withContext(Dispatchers.IO) {
                    val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                    ApiClient(prefs).pair(api, code, model, BuildConfig.VERSION_NAME)
                }
                prefs.clearPairing()
                prefs.apiUrl = r.apiUrl
                prefs.deviceId = r.deviceId
                prefs.secret = r.secret
                prefs.deviceName = r.name
                prefs.revoked = false
                prefs.lastInboxScan = System.currentTimeMillis() // forward only SMS from now on
                toast("دستگاه با موفقیت متصل شد")
                refresh()
                if (missingSmsPermissions().isEmpty()) {
                    requestSmsPermissions(afterPair = true)
                } else {
                    smsDisclosureAfterPair = true
                }
            } catch (e: ApiException) {
                pairError = when (e.code) {
                    "invalid_pair_code" -> "کد اتصال اشتباه یا منقضی شده است. از پنل یک کد جدید بگیرید."
                    "too_many_requests", "rate_limited" -> "تلاش‌های زیاد. چند دقیقه بعد دوباره امتحان کنید."
                    else -> e.message ?: "خطا در اتصال"
                }
            } catch (e: Exception) {
                pairError = "سرور در دسترس نیست. اینترنت و آدرس سرور را بررسی کنید."
            } finally {
                pairing = false
            }
        }
    }

    private fun unpair() {
        ForwarderService.stop(this)
        FlushWorker.cancel(this)
        val pairing = prefs.pairing
        prefs.clearPairing()
        lifecycleScope.launch(Dispatchers.IO) { SmsQueue.get(this@MainActivity).clearPairing(pairing) }
        choosingSenders = false
        refresh()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
