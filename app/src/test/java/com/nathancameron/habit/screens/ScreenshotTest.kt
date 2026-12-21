package com.nathancameron.habit.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.nathancameron.habit.HabitApp
import com.nathancameron.habit.MainActivity
import com.nathancameron.habit.domain.game.Goal
import com.nathancameron.habit.domain.game.Onboarding
import com.nathancameron.habit.domain.game.Profile
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import android.os.Looper
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** App with no background scheduling, so the activity can run under Robolectric. */
class ScreenshotApp : HabitApp() {
    override fun startBackground() {}
}

/**
 * Renders the real app to PNGs (build/screens) for design review. Never fails on looks; it only
 * fails if a screen crashes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = ScreenshotApp::class, qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {

    @get:Rule val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    private val outDir = File(System.getProperty("screens.dir") ?: "build/screens").apply { mkdirs() }

    /**
     * The app has looping animations, so Compose never goes idle on its own. Freeze the clock and
     * step it by hand, letting Room's background threads and the main looper catch up between steps.
     */
    private fun settle(ms: Long = 1500) {
        compose.mainClock.autoAdvance = false
        repeat((ms / 100).toInt()) {
            Thread.sleep(60)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun shot(name: String) {
        println("SHOT start $name")
        settle()
        // Draw the window ourselves: captureToImage waits on PixelCopy, which never answers here.
        var drawn: Bitmap? = null
        scenario.onActivity { act ->
            val v = act.window.decorView
            drawn = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        val bmp = drawn!!
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun clickText(text: String) {
        compose.onAllNodes(hasText(text)).onFirst().performClick()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.onFirst() = this[0]

    private fun seed() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<HabitApp>()
        val g = app.container.gameService
        val profile = Profile(name = "Nathan", heightCm = 180, weightKg = 82.0, goal = Goal.STRENGTH)
        g.completeOnboarding(profile, Onboarding.suggestedFor(Goal.STRENGTH).take(4))
        val habits = g.habits()
        habits.take(2).forEach { g.checkHabit(it.id) }
    }

    private fun tour(suffix: String) {
        seed()
        ActivityScenario.launch(MainActivity::class.java).use { scenario = it
            settle(3000)
            shot("today-$suffix")
            for (tab in listOf("Play", "Progress", "Shop", "Me")) {
                runCatching { clickText(tab); shot("${tab.lowercase()}-$suffix") }
            }
            runCatching { clickText("Today"); settle(3000); shot("today2-$suffix") }

            File(outDir, "log-$suffix.txt").writeText(
                ShadowLog.getLogs().filter { it.type >= android.util.Log.WARN }
                    .joinToString("\n") { "${it.tag}: ${it.msg} ${it.throwable?.stackTraceToString()?.take(1500) ?: ""}" },
            )
        }
    }

    @Test fun onboardingLight() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario = it
            settle(3000)
            shot("setup-light")
            clickText("Next"); shot("setup2-light")
        }
    }

    @Test @Config(qualifiers = "+night") fun onboardingDark() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario = it
            settle(3000)
            shot("setup-dark")
            clickText("Next"); shot("setup2-dark")
        }
    }

    @Test fun tabsLight() = tour("light")

    /** A workout in progress, and Settings, in both themes. */
    private fun inner(suffix: String) {
        seed()
        ActivityScenario.launch(MainActivity::class.java).use { scenario = it
            settle(3000)
            // Today's first load doesn't finish under Robolectric; a tab round trip refreshes it.
            clickText("Play"); settle(); clickText("Today"); settle(3000)
            println("STEP click start session")
            compose.onAllNodes(hasText("Start session", substring = true))[0].performClick()
            println("STEP clicked")
            shot("session-$suffix")
            println("STEP scroll")
            compose.onAllNodes(hasScrollAction())[0].performScrollToIndex(3)
            shot("session2-$suffix")
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario = it
            settle(3000)
            runCatching {
                clickText("Play"); settle(); clickText("Me"); settle(3000)
                compose.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Settings"))
                clickText("Settings")
                shot("settings-$suffix")
            }.onFailure { println("settings screenshot skipped: ${it.message?.lineSequence()?.firstOrNull()}") }
        }
    }

    @Test fun innerLight() = inner("light")

    @Test @Config(qualifiers = "+night") fun innerDark() = inner("dark")

    @Test @Config(qualifiers = "+night") fun tabsDark() = tour("dark")

    @Test @Config(qualifiers = "w412dp-h2400dp-xxhdpi") fun tabsTall() = tour("tall")
}
