package com.nathancameron.habit.screens

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import org.robolectric.RobolectricTestRunner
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

    private val outDir = File(System.getProperty("screens.dir") ?: "build/screens").apply { mkdirs() }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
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
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("Today")).fetchSemanticsNodes().isNotEmpty() }
            shot("today-$suffix")
            for (tab in listOf("Play", "Progress", "Shop", "Me")) {
                runCatching { clickText(tab); shot("${tab.lowercase()}-$suffix") }
            }
        }
    }

    @Test fun onboardingLight() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle(); Thread.sleep(300); compose.waitForIdle()
            shot("setup-light")
        }
    }

    @Test @Config(qualifiers = "+night") fun onboardingDark() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle(); Thread.sleep(300); compose.waitForIdle()
            shot("setup-dark")
        }
    }

    @Test fun tabsLight() = tour("light")

    @Test @Config(qualifiers = "+night") fun tabsDark() = tour("dark")

    @Test @Config(qualifiers = "w412dp-h2400dp-xxhdpi") fun tabsTall() = tour("tall")
}
