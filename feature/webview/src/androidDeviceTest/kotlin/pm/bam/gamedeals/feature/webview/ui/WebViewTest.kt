package pm.bam.gamedeals.feature.webview.ui

import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.testing.SkipOnCi

class WebViewTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    // Strings used in content-description assertions. Mirror the values declared in
    // commonMain composeResources (`feature/webview/src/commonMain/composeResources/
    // values/strings.xml`); kept hardcoded here to avoid the suspending `getString(
    // Res.string.X)` API in test setup.
    private val backDescription = "Back"
    private val openInBrowserDescription = "Open in browser"

    @Test
    fun webView_displaysTitleAndHandlesBack() {
        val gameTitle = "Test Game"
        var backClicked = false

        composeTestRule.setContent {
            WebView(
                gameTitle = gameTitle,
                url = "https://example.com",
                onBack = { backClicked = true }
            )
        }

        // Verify title is displayed
        composeTestRule.onNodeWithText(gameTitle).assertIsDisplayed()

        // Verify back button works
        composeTestRule.onNodeWithContentDescription(backDescription).performClick()
        assert(backClicked)
    }

    @Test
    fun webView_handlesOpenInBrowser() {
        val url = "https://example.com"
        val uriHandler = mockk<UriHandler>(relaxed = true)

        composeTestRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalUriHandler provides uriHandler
            ) {
                WebView(
                    gameTitle = "Test Game",
                    url = url,
                    onBack = {}
                )
            }
        }

        // Click "Open in Browser" button
        composeTestRule.onNodeWithContentDescription(openInBrowserDescription).performClick()

        // Verify URI handler was called
        verify { uriHandler.openUri(url) }
    }

    @Test
    @SkipOnCi
    fun webView_clearsLoadingOnMainFrameReceivedError() {
        composeTestRule.setContent {
            WebView(
                gameTitle = "Test Game",
                url = "https://example.com",
                onBack = {}
            )
        }

        waitForRealLoadToSettle()

        // Pin `loading = true` so the precondition is deterministic. The real WebView is
        // loading https://example.com on the emulator and may have already fired
        // onPageFinished — or, if the emulator can't reach example.com, onReceivedError
        // for the main frame — by the time we assert. Either path would clear loading
        // before the spinner check and the test would fail intermittently with
        // "ProgressBarRangeInfo is defined is not displayed!".
        invokeOnWebViewClient { client, view ->
            client.onPageStarted(view, "https://example.com", null)
        }

        composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assertIsDisplayed()

        val mainFrameRequest = mockk<WebResourceRequest>(relaxed = true) {
            every { isForMainFrame } returns true
        }
        val error = mockk<WebResourceError>(relaxed = true)

        invokeOnWebViewClient { client, view ->
            client.onReceivedError(view, mainFrameRequest, error)
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assertDoesNotExist()
    }

    @Test
    @SkipOnCi
    fun webView_clearsLoadingOnMainFrameReceivedHttpError() {
        composeTestRule.setContent {
            WebView(
                gameTitle = "Test Game",
                url = "https://example.com",
                onBack = {}
            )
        }

        waitForRealLoadToSettle()

        // Pin `loading = true` so the precondition is deterministic — see the comment
        // on webView_clearsLoadingOnMainFrameReceivedError for the timing rationale.
        invokeOnWebViewClient { client, view ->
            client.onPageStarted(view, "https://example.com", null)
        }

        composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assertIsDisplayed()

        val mainFrameRequest = mockk<WebResourceRequest>(relaxed = true) {
            every { isForMainFrame } returns true
        }
        val errorResponse = mockk<WebResourceResponse>(relaxed = true)

        invokeOnWebViewClient { client, view ->
            client.onReceivedHttpError(view, mainFrameRequest, errorResponse)
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assertDoesNotExist()
    }

    @Test
    @SkipOnCi
    fun webView_keepsLoadingOnSubFrameReceivedError() {
        composeTestRule.setContent {
            WebView(
                gameTitle = "Test Game",
                url = "https://example.com",
                onBack = {}
            )
        }

        waitForRealLoadToSettle()

        val subFrameRequest = mockk<WebResourceRequest>(relaxed = true) {
            every { isForMainFrame } returns false
        }
        val error = mockk<WebResourceError>(relaxed = true)
        val errorResponse = mockk<WebResourceResponse>(relaxed = true)

        // This test uniquely needs `loading` to STAY true, which conflicts with the real
        // https://example.com load: its onPageFinished (and any error the halt itself induces)
        // clears loading at an unpredictable moment, racing the final assert with an intermittent
        // "ProgressBarRangeInfo is not displayed". Halt the real load first and let invokeOnWebViewClient's
        // trailing waitForIdle flush any main-frame error the stop induces...
        invokeOnWebViewClient { _, view -> view.stopLoading() }

        // ...then, with no clearing callback left pending, pin loading=true and drive the sub-frame
        // failures — which must NOT clear it. Kept in one block so it stays atomic w.r.t. the looper.
        invokeOnWebViewClient { client, view ->
            client.onPageStarted(view, "https://example.com", null)
            client.onReceivedError(view, subFrameRequest, error)
            client.onReceivedHttpError(view, subFrameRequest, errorResponse)
        }

        // Sub-frame failures must not kill the spinner.
        composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assertIsDisplayed()
    }

    /**
     * Locates the [WebView] inside the activity's view tree and invokes the supplied
     * action against its [WebViewClient] on the main thread.
     *
     * Walks the view hierarchy directly rather than going through Espresso's `onView`,
     * which races the AndroidView attachment + window-focus gates and fails with
     * `RootViewWithoutFocusException` against `createComposeRule()` on the Pixel 3 API 35
     * emulator. `composeTestRule.waitForIdle()` settles the Compose tree first; the WebView
     * is then guaranteed to be attached as a child of the AndroidView's host view.
     */
    private fun invokeOnWebViewClient(action: (WebViewClient, WebView) -> Unit) {
        composeTestRule.waitForIdle()
        val activity = composeTestRule.activity
        val webView = activity.window.decorView.findFirstWebView()
            ?: error("WebView not found in the composed activity")
        composeTestRule.runOnUiThread {
            action(webView.webViewClient, webView)
        }
        composeTestRule.waitForIdle()
    }

    private fun View.findFirstWebView(): WebView? {
        if (this is WebView) return this
        if (this is ViewGroup) {
            for (i in 0 until childCount) {
                getChildAt(i).findFirstWebView()?.let { return it }
            }
        }
        return null
    }

    /**
     * The WebView really loads its URL in the background. On a fast phone with a network the real load's callbacks can land
     * after the test's simulated ones and turn the spinner back on (seen on a Xiaomi 14 in Test Lab), so let the real load
     * finish, or fail, before simulating anything.
     */
    private fun waitForRealLoadToSettle() {
        composeTestRule.waitUntil(20_000) {
            composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
                .fetchSemanticsNodes().isEmpty()
        }
    }

}
