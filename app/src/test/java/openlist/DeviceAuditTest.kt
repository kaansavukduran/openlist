package com.kaansavukduran.openlist

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeviceAuditTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    fun capture(name:String) {
        File("build/screens").mkdirs()
        val b=ui.runOnIdle {
            val view=ui.activity.window.decorView
            Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        File("build/screens/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }
    }
    fun verify(name: String) {
        ui.waitUntil(20000) { ui.onAllNodesWithContentDescription("Görev ekle").fetchSemanticsNodes().isNotEmpty() }
        capture(name)
        ui.onNodeWithContentDescription("Görev ekle").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("Türkçe uzun bir görev başlığını ve ekranı kontrol et")
        ui.onNodeWithText("Ekle").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithContentDescription("Tamamla").fetchSemanticsNodes().isNotEmpty() }
        ui.mainClock.advanceTimeBy(5000)
        capture(name+"saved")
        ui.onNodeWithContentDescription("Tamamla").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Hepsi tamam").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test @Config(sdk=[34],qualifiers="tr-rTR-w320dp-h720dp-xhdpi")
    fun largeFont() { RuntimeEnvironment.setFontScale(2f);try {verify("large")} finally {RuntimeEnvironment.setFontScale(1f)} }
    @Test @Config(sdk=[28],qualifiers="tr-rTR-w360dp-h720dp-xhdpi")
    fun minimum() { verify("android9") }
}
