package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun readAppNameFromContext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Dune", appName)
    }

    @Test
    fun signedOutUserSeesEmailPasswordLogin() {
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("login_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("login_signin_choice_button", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("login_email_input", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithTag("login_email_input", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("login_password_input", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("login_forgot_password", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("login_email_button", useUnmergedTree = true).assertExists()
    }

    @Test
    fun emptyEmailShowsValidationWithoutCallingFirebase() {
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("login_signin_choice_button", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithTag("login_signin_choice_button", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("login_email_button", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        // Invoke the semantics action instead of injecting a touch: the button can sit below the
        // visible area of the small Robolectric window, where a touch at its centre hits nothing.
        composeTestRule.onNodeWithTag("login_email_button", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("login_email_error", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithTag("login_email_error", useUnmergedTree = true).assertExists()
    }

    // The chat UI is now reachable only through a real Firebase session AND administrator approval
    // (Firestore). The previous tests faked a local session, which no longer exists. Re-enable them
    // once AdminViewModel/FirestoreAdminRepository can be faked (e.g. with an injectable repository).
    @Ignore("Needs a faked Firebase user and approved account; the local fake session was removed.")
    @Test
    fun mainActivityLaunchesAndDisplaysHero() {
        composeTestRule.onNodeWithTag("hero_title", useUnmergedTree = true).assertExists()
    }

    @Ignore("Needs a faked Firebase user and approved account; the local fake session was removed.")
    @Test
    fun composerMoreMenuAndConnectorsToggle() {
        composeTestRule.onNodeWithTag("composer_container").performClick()
    }
}
