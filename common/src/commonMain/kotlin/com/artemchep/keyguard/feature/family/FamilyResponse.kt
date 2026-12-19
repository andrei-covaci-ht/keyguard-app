package com.artemchep.keyguard.feature.family

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val serverId = Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")

private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

private fun JsonObject.id(name: String) = text(name).also { require(serverId.matches(it)) }

private fun JsonObject.flag(name: String) = get(name)?.jsonPrimitive?.booleanOrNull == true

private fun JsonObject.list(name: String) = getValue(name).jsonArray.map { it.jsonObject }

private fun JsonObject.grants(key: String) = list("data").map {
    FamilyGrant(it.id("id"), it.id(key), it.text("email"), it.text("status").toInt(), it.text("type").toInt())
}

internal suspend fun readFamilyState(read: suspend (String) -> JsonObject): FamilyState {
    val profile = read("accounts/profile")
    val matches = profile.list("organizations").filter { it.text("name") == "Family" }
    if (matches.isEmpty()) return FamilyState.Join
    val org = matches.singleOrNull() ?: return FamilyState.Unsupported
    if (!org.flag("enabled") || !org.flag("selfHost") || org.text("status").toInt() != CONFIRMED) {
        return FamilyState.Unsupported
    }
    val recovery = org.flag("useResetPassword") && org.flag("hasPublicAndPrivateKeys")
    if (org.text("type").toInt() == FAMILY_USER) {
        return FamilyState.Participant(
            recovery = recovery && org.flag("resetPasswordEnrolled"),
            contacts = read("emergency-access/trusted").grants("granteeId").filter { it.type == 0 },
        )
    }
    if (org.text("type").toInt() != FAMILY_OWNER) return FamilyState.Unsupported
    val id = org.id("id")
    val policy = read("organizations/$id/policies/8")
    val automatic = recovery && policy.flag("enabled") &&
        (policy["data"] as? JsonObject)?.flag("autoEnrollEnabled") == true
    val members = read("organizations/$id/users").list("data").map {
        FamilyMember(
            userId = it.id("userId"),
            email = it.text("email"),
            status = it.text("status").toInt(),
            type = it.text("type").toInt(),
            enrolled = it.flag("resetPasswordEnrolled"),
        )
    }
    return familyManagerState(
        orgId = id,
        ownerId = profile.id("id"),
        automatic = automatic,
        members = members,
        grants = read("emergency-access/granted").grants("grantorId"),
    )
}
