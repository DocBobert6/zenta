package app.zenta

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Robolectric startup gate (standing rule, 2026-11-11): MainActivity
 * must launch and compose its first frame with the panorama header and
 * wordmark. The CI dex register guard covers the ART verifier limit
 * Robolectric cannot see.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StartupGateTest {

    @Test
    fun mainActivityFirstFrameComposes() {
        // No live YouTube calls in CI: browse stays off and the
        // first frame composes on the honest empty quickplay.
        System.setProperty("zenta.disableNetwork", "true")
        val texts = composeFirstFrame()
        assertTrue("wordmark missing from first frame: $texts", texts.any { it == "zenta" })
        assertTrue(
            "quickplay header missing from first frame: $texts",
            texts.any { it == "quickplay" },
        )
        assertTrue(
            "empty-state missing from first frame: $texts",
            texts.any { it.contains("your music starts in discover") },
        )
    }

    private fun composeFirstFrame(): List<String> {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        controller.setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, 1080, 2400)
        shadowOf(Looper.getMainLooper()).idle()
        val composeView = findComposeView(decor)
        assertTrue("no AndroidComposeView in the first frame", composeView != null)
        val owner = composeView!!.javaClass
            .getMethod("getSemanticsOwner")
            .invoke(composeView) as androidx.compose.ui.semantics.SemanticsOwner
        val texts = mutableListOf<String>()
        collectTexts(owner.rootSemanticsNode, texts)
        controller.pause().stop().destroy()
        return texts
    }

    private fun findComposeView(view: View): View? {
        if (view.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") {
            return view
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findComposeView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun collectTexts(node: SemanticsNode, out: MutableList<String>) {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { out.add(it.text) }
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { out.add(it) }
        node.children.forEach { collectTexts(it, out) }
    }
}
