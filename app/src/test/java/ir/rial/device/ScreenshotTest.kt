package ir.rial.device

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import ir.rial.device.ui.DashActions
import ir.rial.device.ui.DashboardScreen
import ir.rial.device.ui.PairScreen
import ir.rial.device.ui.RialTheme
import ir.rial.device.ui.UiState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Renders each screen to PNGs under app/build/outputs/roborazzi for visual review (gradlew recordRoborazziDebug).
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h1600dp-xxhdpi")
class ScreenshotTest {

    private val noop = DashActions({}, {}, {}, {}, {}, {})
    private val now = System.currentTimeMillis()

    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) { RialTheme { content() } }
        }

    @Test
    fun pair() = shot("pair") {
        PairScreen(initialApi = "", loading = false, error = null, onScan = {}, onPair = { _, _ -> })
    }

    @Test
    fun pairError() = shot("pair_error") {
        PairScreen(initialApi = "https://api.example.com", loading = false, error = "کد اتصال اشتباه یا منقضی شده است. از پنل یک کد جدید بگیرید.", onScan = {}, onPair = { _, _ -> })
    }

    private val base = UiState(
        paired = true, deviceName = "گوشی صندوق ۱", deviceId = "9f1c2a7be04d4c8e9d0f11aa22bb33cc",
        apiUrl = "https://api.example.com", running = true, lastHeartbeat = now - 20_000, heartbeatInterval = 60,
        lastSms = now - 180_000, queue = 0, smsPerm = true, notifPerm = true, batteryExempt = true,
        battery = 82, charging = true, todayCount = 37, todayMatched = 31,
        senders = setOf("700717", "blubank"), catalogReady = true,
        recent = listOf(
            SmsQueue.Recent("700717", 1_250_000, now - 180_000, "matched"),
            SmsQueue.Recent("blubank", 2_500_000, now - 900_000, "unmatched"),
            SmsQueue.Recent("700717", 3_420_000, now - 5_000, null),
        ),
    )

    @Test
    fun dashboard() = shot("dashboard") { DashboardScreen(base, noop) }

    @Test
    fun dashboardNeedsSender() = shot("dashboard_needs_sender") {
        DashboardScreen(base.copy(senders = emptySet(), lastHeartbeat = 0, recent = emptyList()), noop)
    }

    @Test
    fun dashboardOffline() = shot("dashboard_offline") {
        DashboardScreen(
            base.copy(running = true, lastHeartbeat = now - 900_000, queue = 3, lastError = "network: Unable to resolve host \"api.example.com\"", batteryExempt = false, recent = emptyList()),
            noop
        )
    }

    @Test
    fun dashboardRevoked() = shot("dashboard_revoked") { DashboardScreen(base.copy(revoked = true), noop) }
}
