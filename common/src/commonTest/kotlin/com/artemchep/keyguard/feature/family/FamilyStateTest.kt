package com.artemchep.keyguard.feature.family

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FamilyStateTest {
    private val owner = FamilyMember("owner", "owner@example.com", 2, 0, false)
    private val user = FamilyMember("member", "member@example.com", 2, 2, true)
    private val view = FamilyGrant("view", user.userId, user.email, 4, 0)

    private fun row(
        person: FamilyMember = user,
        grants: List<FamilyGrant> = listOf(view),
        automatic: Boolean = true,
    ) = assertIs<FamilyState.Manager>(
        familyManagerState("org", owner.userId, automatic, listOf(owner, person), grants),
    ).rows.single()

    @Test
    fun requiresBothPermissions() {
        assertTrue(row().ready)
        assertFalse(row(automatic = false).ready)
        assertFalse(row(user.copy(enrolled = false)).ready)
        assertFalse(row(grants = emptyList()).ready)
    }

    @Test
    fun rejectsOtherUsersAndTakeover() {
        assertNull(row(grants = listOf(view.copy(userId = "other"))).viewId)
        assertNull(row(grants = listOf(view.copy(email = "other@example.com"))).viewId)
        assertNull(row(grants = listOf(view.copy(type = 1))).viewId)
        assertNull(row(grants = listOf(view, view)).viewId)
    }

    @Test
    fun pendingAndRevokedMembershipDisableBothActions() {
        listOf(-1, 0, 1).forEach {
            val row = row(user.copy(status = it))
            assertNull(row.viewId)
            assertFalse(row.recovery)
        }
    }

    @Test
    fun onlyApprovedViewOpensVault() {
        for (status in 0..3) {
            assertNull(row(grants = listOf(view.copy(status = status))).viewId)
        }
        assertEquals(view.id, row().viewId)
    }

    @Test
    fun additionalAdministratorsBlockManagerMode() {
        for (role in listOf(0, 1, 4)) {
            val members = listOf(owner, user.copy(type = role))
            assertEquals(
                FamilyState.Unsupported,
                familyManagerState("org", owner.userId, true, members, listOf(view)),
            )
        }
    }

    @Test
    fun memberReadsOnlyOwnProfileAndTrustedContacts() = runTest {
        val state = readFamilyState { path ->
            val response = when (path) {
                "accounts/profile" -> """{"organizations":[{"name":"Family","status":2,"type":2,
                    "enabled":true,"selfHost":true,"useResetPassword":true,
                    "hasPublicAndPrivateKeys":true,"resetPasswordEnrolled":true}]}"""
                "emergency-access/trusted" -> """{"data":[]}"""
                else -> error("Unexpected manager request")
            }
            Json.parseToJsonElement(response).jsonObject
        }
        assertTrue(assertIs<FamilyState.Participant>(state).recovery)
    }

    @Test
    fun ambiguousFamilyIsNeverSelectedByName() = runTest {
        val state = readFamilyState {
            Json.parseToJsonElement("""{"organizations":[{"name":"Family"},{"name":"Family"}]}""").jsonObject
        }
        assertEquals(FamilyState.Unsupported, state)
    }

    @Test
    fun ownerMatchesViewByServerUserId() = runTest {
        val ownerId = "00000000-0000-0000-0000-000000000001"
        val userId = "00000000-0000-0000-0000-000000000002"
        val org = "00000000-0000-0000-0000-000000000003"
        val grant = "00000000-0000-0000-0000-000000000004"
        val state = readFamilyState { path ->
            val response = when (path) {
                "accounts/profile" -> """{"id":"$ownerId","organizations":[{
                    "id":"$org","name":"Family","status":2,"type":0,"enabled":true,"selfHost":true,
                    "useResetPassword":true,"hasPublicAndPrivateKeys":true}]}"""
                "organizations/$org/policies/8" -> """{"enabled":true,"data":{"autoEnrollEnabled":true}}"""
                "organizations/$org/users" -> """{"data":[
                    {"userId":"$ownerId","email":"a@example.com","type":0,"status":2},
                    {"userId":"$userId","email":"b@example.com","type":2,"status":2,"resetPasswordEnrolled":true}
                ]}"""
                "emergency-access/granted" -> """{"data":[{"grantorId":"$userId","email":"b@example.com",
                    "id":"$grant","type":0,"status":4}]}"""
                else -> error("Unexpected request")
            }
            Json.parseToJsonElement(response).jsonObject
        }
        val row = assertIs<FamilyState.Manager>(state).rows.single()
        assertTrue(row.ready)
        assertEquals(grant, row.viewId)
    }
}
