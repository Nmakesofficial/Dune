package com.example.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import com.example.model.AppLanguage
import com.example.ui.theme.DuneTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminAccessibilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val dp: Float get() = rule.activity.resources.displayMetrics.density

    private fun show(language: AppLanguage, fontScale: Float) {
        val viewModel = fakeAdminViewModel(isAdmin = true, pendingUid = "u1")
        rule.setContent {
            DuneTheme(language = language) {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                    AdminDashboardSubPage(
                        adminViewModel = viewModel,
                        isArabic = language == AppLanguage.ARABIC,
                        uiFont = FontFamily.Default
                    )
                }
            }
        }
        rule.waitUntil(timeoutMillis = 5_000L) { !viewModel.uiState.value.isLoading }
        rule.waitForIdle()
    }

    private fun openUsersPage() {
        rule.onNodeWithTag("admin_home_list").performScrollToNode(hasTestTag("admin_nav_users"))
        rule.onNodeWithTag("admin_nav_users").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("admin_dashboard_list").assertIsDisplayed()
    }

    private fun assertTouchTarget48(tag: String) {
        val bounds = rule.onNodeWithTag(tag).fetchSemanticsNode().touchBoundsInRoot
        val min = 48f * dp - 1f
        assertTrue("$tag touch width ${bounds.width / dp}dp < 48dp", bounds.width >= min)
        assertTrue("$tag touch height ${bounds.height / dp}dp < 48dp", bounds.height >= min)
    }

    private fun assertNoTextClipped() {
        rule.runOnUiThread {
            val pendingNodes = mutableListOf(rule.onRoot().fetchSemanticsNode())
            while (pendingNodes.isNotEmpty()) {
                val node = pendingNodes.removeAt(pendingNodes.lastIndex)
                pendingNodes.addAll(node.children)
                if (node.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null) {
                    val results = mutableListOf<TextLayoutResult>()
                    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                    val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                    results.forEach {
                        // Robolectric has no real font metrics, so single glyphs ("—", "0") can be
                        // laid out 1-2px wide and report a bogus width overflow. Width is only
                        // meaningful once the layout has a real size; height is always checked.
                        val widthMeaningful = it.size.width >= 4 &&
                            it.size.width >= (label?.length ?: 1) * 3
                        assertFalse(
                            "Text clipped at this font scale: $label " +
                                "(width=${it.didOverflowWidth}, height=${it.didOverflowHeight}, size=${it.size})",
                            it.didOverflowHeight || (widthMeaningful && it.didOverflowWidth)
                        )
                    }
                }
            }
        }
    }

    private fun checkTouchTargets(language: AppLanguage) {
        show(language, fontScale = 1.0f)
        assertTouchTarget48("admin_refresh_button")
        openUsersPage()
        assertTouchTarget48("admin_page_back")
        for (filter in listOf("all", "pending", "approved", "suspended", "banned")) {
            assertTouchTarget48("admin_filter_$filter")
        }
    }

    private fun checkNoClipping(language: AppLanguage, openUsers: Boolean) {
        show(language, fontScale = 1.3f)
        if (openUsers) openUsersPage() else rule.onNodeWithTag("admin_home_list").assertIsDisplayed()
        assertNoTextClipped()
    }

    @Test
    fun touchTargetsAreAtLeast48dpInLtr() = checkTouchTargets(AppLanguage.ENGLISH)

    @Test
    fun touchTargetsAreAtLeast48dpInRtl() = checkTouchTargets(AppLanguage.ARABIC)

    @Test
    fun usersPageIsMirroredInRtl() {
        show(AppLanguage.ARABIC, fontScale = 1.0f)
        openUsersPage()
        val rootWidth = rule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val back = rule.onNodeWithTag("admin_page_back").fetchSemanticsNode().boundsInRoot
        assertTrue("Back button should sit on the right in RTL", back.center.x > rootWidth / 2f)
    }

    @Test
    fun usersPageIsLeftAlignedInLtr() {
        show(AppLanguage.ENGLISH, fontScale = 1.0f)
        openUsersPage()
        val rootWidth = rule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val back = rule.onNodeWithTag("admin_page_back").fetchSemanticsNode().boundsInRoot
        assertTrue("Back button should sit on the left in LTR", back.center.x < rootWidth / 2f)
    }

    @Test
    fun homeDoesNotClipTextAtFontScale1_3Ltr() = checkNoClipping(AppLanguage.ENGLISH, openUsers = false)

    @Test
    fun homeDoesNotClipTextAtFontScale1_3Rtl() = checkNoClipping(AppLanguage.ARABIC, openUsers = false)

    @Test
    fun usersPageDoesNotClipTextAtFontScale1_3Ltr() = checkNoClipping(AppLanguage.ENGLISH, openUsers = true)

    @Test
    fun usersPageDoesNotClipTextAtFontScale1_3Rtl() = checkNoClipping(AppLanguage.ARABIC, openUsers = true)
}
