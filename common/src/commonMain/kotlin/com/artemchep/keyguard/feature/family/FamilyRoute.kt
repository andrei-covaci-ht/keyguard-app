package com.artemchep.keyguard.feature.family

import androidx.compose.runtime.Composable
import com.artemchep.keyguard.common.model.AccountId
import com.artemchep.keyguard.feature.navigation.Route

internal data class FamilyRoute(
    val accountId: AccountId,
    val webVault: String,
) : Route {
    @Composable
    override fun Content() {
        FamilyScreen(this)
    }
}
