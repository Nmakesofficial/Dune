package com.example.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontFamily
import com.example.ui.theme.DuneTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminDashboardNavigationTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun showDashboard(isAdmin: Boolean) {
        val viewModel = fakeAdminViewModel(isAdmin)
        rule.setContent {
            DuneTheme {
                AdminDashboardSubPage(adminViewModel = viewModel, isArabic = false, uiFont = FontFamily.Default)
            }
        }
        rule.waitUntil(timeoutMillis = 5_000L) { !viewModel.uiState.value.isLoading }
        rule.waitForIdle()
    }

    @Test
    fun adminOpensUsersFromHomeAndSystemBackReturnsHome() {
        showDashboard(isAdmin = true)

        rule.onNodeWithTag("admin_home_list").assertIsDisplayed()
        rule.onNodeWithTag("admin_home_list").performScrollToNode(hasTestTag("admin_nav_users"))
        rule.onNodeWithTag("admin_nav_users").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("admin_dashboard_list").assertIsDisplayed()
        rule.onAllNodesWithTag("admin_home_list").assertCountEquals(0)
        rule.onNodeWithTag("admin_dashboard_list").performScrollToNode(hasTestTag("admin_user_card_user-1"))
        rule.onNodeWithTag("admin_user_card_user-1").assertIsDisplayed()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()

        rule.onNodeWithTag("admin_home_list").assertIsDisplayed()
        rule.onAllNodesWithTag("admin_dashboard_list").assertCountEquals(0)
    }

    @Test
    fun nonAdminSeesAccessDeniedAndNoAdminPages() {
        showDashboard(isAdmin = false)

        rule.onNodeWithText("Administrator access only").assertIsDisplayed()
        rule.onAllNodesWithTag("admin_home_list").assertCountEquals(0)
        rule.onAllNodesWithTag("admin_nav_users").assertCountEquals(0)
        rule.onAllNodesWithTag("admin_dashboard_list").assertCountEquals(0)
    }
}
