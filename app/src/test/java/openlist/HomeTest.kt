package com.kaansavukduran.openlist

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="tr-rTR-w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private fun capture(name:String) {
        val dir=File("build/screens").apply { mkdirs() }
        val b=ui.runOnIdle {
            val view=ui.activity.window.decorView
            Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        File(dir,"$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }
    }
    @Before fun freshDatabase() {
        kotlinx.coroutines.runBlocking {
            val dao=AgendaDB.of(ui.activity).dao()
            dao.clearTasks()
            dao.clearHistory()
            ui.activity.save(Prefs())
        }
        ui.waitForIdle()
    }
    @Test fun weekAndWidget() {
        ui.waitUntil(20000) { ui.onAllNodesWithText("Yaklaşan").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Yaklaşan").performClick()
        ui.onNodeWithText("Haftamı düzenle").performClick()
        ui.onNodeWithText("Program tarihleri").assertIsDisplayed()
        ui.onNodeWithContentDescription("Görev ekle").performClick()
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("Kitap oku")
        ui.onNodeWithText("Şu tarihe kadar").performScrollTo().assertIsDisplayed()
        capture("repeat")
        ui.onNodeWithText("Ekle").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("01  Kitap oku").fetchSemanticsNodes().isNotEmpty() }
        ui.mainClock.advanceTimeBy(5000)
        capture("week")
        ui.onNodeWithText("Günü kopyala").performClick()
        ui.onNodeWithText("Vazgeç").performClick()
        ui.onNodeWithText("01  Kitap oku").performClick()
        ui.onNodeWithText("Kaydet").performClick()
        ui.onNodeWithText("Tüm tekrarlar").assertIsDisplayed()
        ui.onNodeWithText("Vazgeç").performClick()
        ui.onNodeWithContentDescription("Kapat").performClick()
        ui.runOnUiThread { androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(ui.activity,android.content.Intent("openlist.WIDGET").putExtra("widget",1)) }
        ui.onNodeWithText("Widget").assertIsDisplayed()
        capture("widget")
        ui.onNodeWithText("Koyu").performClick()
        ui.onNodeWithText("Kaydet").performClick()
        ui.waitForIdle()
        Assert.assertEquals(2,ui.activity.widgetOptions(1).theme)
        Assert.assertEquals(0,ui.activity.widgetOptions(2).theme)
    }
    @Test fun addEditAndComplete() {
        ui.waitUntil(15000) { ui.onAllNodesWithContentDescription("Görev ekle").fetchSemanticsNodes().isNotEmpty() }
        capture("empty")
        ui.onNodeWithContentDescription("Görev ekle").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("Spor yap bugün 19:00")
        capture("edit")
        ui.onNodeWithText("Ekle").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("Spor yap").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Spor yap").assertIsDisplayed()
        capture("today")
        ui.onNodeWithContentDescription("Tamamla").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("Hepsi tamam").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Yaklaşan").performClick()
        ui.onNodeWithText("Ay sonuna kadar").assertIsDisplayed()
        capture("calendar")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[34],qualifiers="tr-rTR-w320dp-h640dp-xhdpi")
class SmallTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    @Test fun weeklyTaskAndBrowse() {
        ui.waitUntil(20000) { ui.onAllNodesWithContentDescription("Görev ekle").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription("Görev ekle").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("Her çarşamba saat 19.00'da spor yap, 30 Haziran'a kadar")
        ui.onNodeWithText("Uygula").performClick()
        ui.onNodeWithText("Tekrar").performClick()
        ui.onNodeWithText("Bitiş tarihi").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Ekle").performClick()
        ui.onNodeWithText("Göz at").performClick()
        ui.onNodeWithText("Tüm görevler").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("spor yap").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("spor yap").performClick()
        ui.onNodeWithText("Görevi düzenle").assertIsDisplayed()
        ui.onNodeWithContentDescription("Kapat").performClick()
        ui.onNodeWithContentDescription("Geri").performClick()
        ui.onNodeWithText("Ayarlar").performScrollTo().performClick()
        ui.onNodeWithText("Tabloya aktar").performScrollTo().assertIsDisplayed()
    }
}
