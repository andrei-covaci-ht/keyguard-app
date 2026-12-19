package com.artemchep.keyguard.feature.family

internal const val FAMILY_OWNER = 0
internal const val FAMILY_USER = 2
internal const val CONFIRMED = 2

internal data class FamilyMember(
    val userId: String,
    val email: String,
    val status: Int,
    val type: Int,
    val enrolled: Boolean,
)

internal data class FamilyGrant(
    val id: String,
    val userId: String,
    val email: String,
    val status: Int,
    val type: Int,
)

internal data class FamilyRow(
    val member: FamilyMember,
    val grant: FamilyGrant?,
    val recovery: Boolean,
) {
    val viewId: String?
        get() = grant?.takeIf { it.status == 4 }?.id

    val ready: Boolean
        get() = recovery && viewId != null
}

internal sealed interface FamilyState {
    data object Loading : FamilyState
    data object Failed : FamilyState
    data object Join : FamilyState
    data object Unsupported : FamilyState

    data class Participant(
        val recovery: Boolean,
        val contacts: List<FamilyGrant>,
    ) : FamilyState

    data class Manager(
        val orgId: String,
        val automatic: Boolean,
        val rows: List<FamilyRow>,
    ) : FamilyState
}

// Never infer a grant from an email match or from membership alone.
internal fun familyManagerState(
    orgId: String,
    ownerId: String,
    automatic: Boolean,
    members: List<FamilyMember>,
    grants: List<FamilyGrant>,
): FamilyState {
    val owner = members.singleOrNull { it.type == FAMILY_OWNER }
    if (owner == null || owner.userId != ownerId || owner.status != CONFIRMED ||
        members.any { it != owner && it.type != FAMILY_USER } ||
        members.distinctBy { it.userId }.size != members.size
    ) {
        return FamilyState.Unsupported
    }
    val rows = members.filter { it.type == FAMILY_USER }.sortedBy { it.email }.map { member ->
        val confirmed = member.status == CONFIRMED
        val grant = grants.singleOrNull { it.userId == member.userId }
            ?.takeIf { confirmed && it.type == 0 && it.email == member.email }
        FamilyRow(
            member = member,
            grant = grant,
            recovery = confirmed && automatic && member.enrolled,
        )
    }
    return FamilyState.Manager(orgId, automatic, rows)
}
