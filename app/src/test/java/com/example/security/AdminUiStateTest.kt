package com.example.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminUiStateTest {

    private fun user(
        uid: String,
        status: AccountApprovalStatus = AccountApprovalStatus.APPROVED,
        role: AccountRole = AccountRole.USER,
        email: String = "$uid@example.org",
        name: String = uid,
        note: String = "",
        created: Long = 0L
    ) = UserAccountRecord(
        uid = uid,
        email = email,
        emailLower = email.lowercase(),
        displayName = name,
        status = status,
        role = role,
        statusNote = note,
        createdAtEpochMs = created
    )

    private val directory = listOf(
        user("p1", AccountApprovalStatus.PENDING),
        user("p2", AccountApprovalStatus.PENDING),
        user("a1", AccountApprovalStatus.APPROVED),
        user("s1", AccountApprovalStatus.SUSPENDED),
        user("b1", AccountApprovalStatus.BANNED),
        user("r1", AccountApprovalStatus.REJECTED)
    )

    private fun stateWith(filter: AdminUserFilter, query: String = "", users: List<UserAccountRecord> = directory) =
        AdminUiState(users = users, selectedFilter = filter, searchQuery = query)

    private fun AdminUiState.uids() = filteredUsers.map { it.uid }.toSet()

    @Test
    fun countsGroupBannedAndRejectedTogether() {
        val state = stateWith(AdminUserFilter.ALL)
        assertEquals(2, state.pendingCount)
        assertEquals(1, state.approvedCount)
        assertEquals(1, state.suspendedCount)
        assertEquals(2, state.bannedCount)
    }

    @Test
    fun emptyDirectoryHasZeroCountsAndNoUsers() {
        val state = AdminUiState()
        assertEquals(0, state.pendingCount + state.approvedCount + state.suspendedCount + state.bannedCount)
        assertTrue(state.filteredUsers.isEmpty())
    }

    @Test
    fun eachFilterKeepsOnlyItsStatuses() {
        assertEquals(setOf("p1", "p2", "a1", "s1", "b1", "r1"), stateWith(AdminUserFilter.ALL).uids())
        assertEquals(setOf("p1", "p2"), stateWith(AdminUserFilter.PENDING).uids())
        assertEquals(setOf("a1"), stateWith(AdminUserFilter.APPROVED).uids())
        assertEquals(setOf("s1"), stateWith(AdminUserFilter.SUSPENDED).uids())
        assertEquals(setOf("b1", "r1"), stateWith(AdminUserFilter.BANNED).uids())
    }

    @Test
    fun searchMatchesEmailNameAndNoteIgnoringCaseAndPadding() {
        val users = listOf(
            user("u1", email = "Alice@Corp.com", name = "Someone"),
            user("u2", name = "Bob Builder"),
            user("u3", note = "Spam reports"),
            user("u4")
        )
        assertEquals(setOf("u1"), stateWith(AdminUserFilter.ALL, "  ALICE@corp ", users).uids())
        assertEquals(setOf("u2"), stateWith(AdminUserFilter.ALL, "builder", users).uids())
        assertEquals(setOf("u3"), stateWith(AdminUserFilter.ALL, "SPAM", users).uids())
        assertTrue(stateWith(AdminUserFilter.ALL, "nobody", users).filteredUsers.isEmpty())
    }

    @Test
    fun blankSearchDoesNotFilter() {
        assertEquals(directory.size, stateWith(AdminUserFilter.ALL, "   ").filteredUsers.size)
    }

    @Test
    fun filterAndSearchAreCombined() {
        val users = listOf(
            user("pa", AccountApprovalStatus.PENDING, name = "Anna"),
            user("pb", AccountApprovalStatus.PENDING, name = "Ben"),
            user("aa", AccountApprovalStatus.APPROVED, name = "Anna")
        )
        assertEquals(setOf("pa"), stateWith(AdminUserFilter.PENDING, "anna", users).uids())
    }

    @Test
    fun pendingFirstThenNewestThenAdminsLast() {
        val users = listOf(
            user("admin", role = AccountRole.ADMIN, created = 500),
            user("approvedOld", created = 100),
            user("approvedNew", created = 300),
            user("pendingOld", AccountApprovalStatus.PENDING, created = 50),
            user("pendingNew", AccountApprovalStatus.PENDING, created = 400)
        )
        assertEquals(
            listOf("pendingNew", "pendingOld", "approvedNew", "approvedOld", "admin"),
            stateWith(AdminUserFilter.ALL, users = users).filteredUsers.map { it.uid }
        )
    }
}
