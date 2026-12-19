package com.artemchep.keyguard.feature.family

import androidx.compose.runtime.Composable
import com.artemchep.keyguard.common.io.runCatchingNonFatal
import com.artemchep.keyguard.feature.confirmation.elevatedaccess.createElevatedAccessDialogIntent
import com.artemchep.keyguard.feature.navigation.NavigationIntent
import com.artemchep.keyguard.feature.navigation.state.produceScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.koin.compose.currentKoinScope

internal data class FamilyScreenState(
    val status: FamilyState = FamilyState.Loading,
    val refresh: () -> Unit = {},
    val open: (String) -> Unit = {},
    val recover: () -> Unit = {},
)

@Composable
internal fun familyScreenState(route: FamilyRoute): FamilyScreenState {
    val client = currentKoinScope().get<FamilyClient>()
    return produceScreenState(
        key = "family",
        initial = FamilyScreenState(),
        args = arrayOf(route, client),
    ) {
        val revision = MutableStateFlow(0)
        fun open(path: String) {
            val url = route.webVault.trimEnd('/') + "/#/" + path
            navigate(NavigationIntent.NavigateToBrowser(url))
        }
        revision.map {
            val status = runCatchingNonFatal { client.load(route.accountId) }
                .getOrElse { FamilyState.Failed }
            FamilyScreenState(
                status = status,
                refresh = { revision.value++ },
                open = ::open,
                recover = {
                    if (status is FamilyState.Manager) {
                        navigate(
                            createElevatedAccessDialogIntent {
                                open("organizations/${status.orgId}/members")
                            },
                        )
                    }
                },
            )
        }
    }
}
