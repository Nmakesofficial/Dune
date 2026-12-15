package com.example.security

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountDeletionLogicTest {

    private class FakeAuthGateway(
        var uid: String? = "user_123",
        var recentSignIn: Boolean = true,
        var reauthResult: GoogleSignInController.GoogleReauthResult =
            GoogleSignInController.GoogleReauthResult.Success,
        var authDeleteQueue: ArrayDeque<AuthDeleteResult> =
            ArrayDeque(listOf(AuthDeleteResult.Deleted)),
        val events: MutableList<String> = mutableListOf()
    ) : AccountAuthGateway {

        var reauthCalls = 0
        var authDeleteCalls = 0
        var clearCredsCalls = 0

        override fun currentUid(): String? = uid

        override fun isSignInRecent(maxAgeMs: Long, nowMs: Long): Boolean = recentSignIn

        override suspend fun reauthenticate(): GoogleSignInController.GoogleReauthResult {
            reauthCalls++
            events.add("reauth")
            if (reauthResult is GoogleSignInController.GoogleReauthResult.Success) {
                recentSignIn = true
            }
            return reauthResult
        }

        override suspend fun deleteCurrentUser(): AuthDeleteResult {
            authDeleteCalls++
            events.add("auth_delete")
            return if (authDeleteQueue.isEmpty()) {
                AuthDeleteResult.Deleted
            } else {
                authDeleteQueue.removeFirst()
            }
        }

        override suspend fun clearSessionCredentials() {
            clearCredsCalls++
            events.add("clear_creds")
        }
    }

    private class FakeCloudGateway(
        var result: CloudAccountDeleteResult = CloudAccountDeleteResult.Deleted,
        val events: MutableList<String>
    ) : AccountCloudGateway {
        var deletedUids = mutableListOf<String>()

        override suspend fun deleteOwnUserAccount(uid: String): CloudAccountDeleteResult {
            deletedUids.add(uid)
            events.add("firestore_delete:$uid")
            return result
        }
    }

    private class FakeLocalWiper(
        val events: MutableList<String>
    ) : AccountLocalDataWiper {
        var wipeCount = 0

        override suspend fun wipeAllLocalUserData() {
            wipeCount++
            events.add("wipe_local")
        }
    }

    @Test
    fun `local guest session clears local data and resets UI without touching Firestore`() = runTest {
        val events = mutableListOf<String>()
        val auth = FakeAuthGateway(uid = null, events = events)
        val cloud = FakeCloudGateway(events = events)
        val wiper = FakeLocalWiper(events = events)
        val coordinator = AccountDeletionCoordinator(auth, cloud, wiper)

        var uiResetCount = 0
        var detachCount = 0
        val outcome = coordinator.deleteAccount(
            detachCloudListeners = {
                detachCount++
                events.add("detach_listeners")
            },
            onResetUiState = {
                uiResetCount++
                events.add("reset_ui")
            }
        )

        assertEquals(
            AccountDeletionOutcome.Deleted(
                cloudRecordDeleted = false,
                partialCloudCleanupNotice = false
            ),
            outcome
        )
        assertTrue(cloud.deletedUids.isEmpty())
        assertEquals(0, auth.authDeleteCalls)
        assertEquals(1, detachCount)
        assertEquals(1, wiper.wipeCount)
        assertEquals(1, auth.clearCredsCalls)
        assertEquals(1, uiResetCount)
    }

    @Test
    fun `stale session cancellation aborts before Firestore or Auth or local wipe`() = runTest {
        val events = mutableListOf<String>()
        val auth = FakeAuthGateway(
            uid = "uid_stale",
            recentSignIn = false,
            reauthResult = GoogleSignInController.GoogleReauthResult.Cancelled,
            events = events
        )
        val cloud = FakeCloudGateway(events = events)
        val wiper = FakeLocalWiper(events = events)
        val coordinator = AccountDeletionCoordinator(auth, cloud, wiper)

        var uiResetCount = 0
        var detachCount = 0
        val outcome = coordinator.deleteAccount(
            detachCloudListeners = { detachCount++ },
            onResetUiState = { uiResetCount++ }
        )

        assertEquals(AccountDeletionOutcome.Cancelled, outcome)
        assertEquals(1, auth.reauthCalls)
        assertTrue(cloud.deletedUids.isEmpty())
        assertEquals(0, detachCount)
        assertEquals(0, auth.authDeleteCalls)
        assertEquals(0, wiper.wipeCount)
        assertEquals(0, uiResetCount)
    }

    @Test
    fun `authenticated deletion deletes Firestore doc while signed in, detaches listeners, deletes Auth, then wipes local state`() = runTest {
        val events = mutableListOf<String>()
        val auth = FakeAuthGateway(uid = "uid_user_1", recentSignIn = true, events = events)
        val cloud = FakeCloudGateway(result = CloudAccountDeleteResult.Deleted, events = events)
        val wiper = FakeLocalWiper(events = events)
        val coordinator = AccountDeletionCoordinator(auth, cloud, wiper)

        val outcome = coordinator.deleteAccount(
            detachCloudListeners = { events.add("detach_listeners") },
            onResetUiState = { events.add("reset_ui") }
        )

        assertEquals(
            AccountDeletionOutcome.Deleted(
                cloudRecordDeleted = true,
                partialCloudCleanupNotice = true
            ),
            outcome
        )
        assertEquals(
            listOf(
                "firestore_delete:uid_user_1",
                "detach_listeners",
                "auth_delete",
                "wipe_local",
                "clear_creds",
                "reset_ui"
            ),
            events
        )
    }

    @Test
    fun `admin account cannot self-delete and leaves auth and local data intact`() = runTest {
        val events = mutableListOf<String>()
        val auth = FakeAuthGateway(uid = "uid_admin", recentSignIn = true, events = events)
        val cloud = FakeCloudGateway(
            result = CloudAccountDeleteResult.AdminProtected,
            events = events
        )
        val wiper = FakeLocalWiper(events = events)
        val coordinator = AccountDeletionCoordinator(auth, cloud, wiper)

        var uiResetCount = 0
        val outcome = coordinator.deleteAccount(
            detachCloudListeners = { events.add("detach_listeners") },
            onResetUiState = { uiResetCount++ }
        )

        assertEquals(AccountDeletionOutcome.AdminAccountProtected, outcome)
        assertEquals(0, auth.authDeleteCalls)
        assertEquals(0, wiper.wipeCount)
        assertEquals(0, uiResetCount)
    }

    @Test
    fun `recent login server error triggers interactive reauth and completes deletion on retry`() = runTest {
        val events = mutableListOf<String>()
        val auth = FakeAuthGateway(
            uid = "uid_retry",
            recentSignIn = true,
            authDeleteQueue = ArrayDeque(
                listOf(AuthDeleteResult.RecentLoginRequired, AuthDeleteResult.Deleted)
            ),
            events = events
        )
        val cloud = FakeCloudGateway(result = CloudAccountDeleteResult.NotFound, events = events)
        val wiper = FakeLocalWiper(events = events)
        val coordinator = AccountDeletionCoordinator(auth, cloud, wiper)

        val outcome = coordinator.deleteAccount(
            detachCloudListeners = { events.add("detach_listeners") },
            onResetUiState = { events.add("reset_ui") }
        )

        assertTrue(outcome is AccountDeletionOutcome.Deleted)
        assertFalse((outcome as AccountDeletionOutcome.Deleted).cloudRecordDeleted)
        assertEquals(1, auth.reauthCalls)
        assertEquals(2, auth.authDeleteCalls)
        assertEquals(1, wiper.wipeCount)
    }
}
