package com.artemchep.keyguard.feature.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.artemchep.keyguard.feature.navigation.NavigationIcon
import com.artemchep.keyguard.res.*
import org.jetbrains.compose.resources.stringResource

private const val ACCESS = "settings/emergency-access"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FamilyScreen(route: FamilyRoute) {
    val state = familyScreenState(route)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.family_title)) },
                navigationIcon = { NavigationIcon() },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(route.webVault, style = MaterialTheme.typography.labelMedium)
            when (val status = state.status) {
                FamilyState.Loading -> CircularProgressIndicator()
                FamilyState.Failed -> Text(stringResource(Res.string.family_error))
                FamilyState.Unsupported -> Text(stringResource(Res.string.family_unsupported))
                FamilyState.Join -> {
                    Text(stringResource(Res.string.family_consent))
                    Text(stringResource(Res.string.family_join))
                    Button(onClick = { state.open("vault") }) {
                        Text(stringResource(Res.string.family_web))
                    }
                }
                is FamilyState.Participant -> Participant(status, state)
                is FamilyState.Manager -> Manager(status, state)
            }
            if (state.status != FamilyState.Loading) {
                TextButton(onClick = state.refresh) {
                    Text(stringResource(Res.string.family_refresh))
                }
            }
        }
    }
}

@Composable
private fun Participant(status: FamilyState.Participant, state: FamilyScreenState) {
    Text(stringResource(Res.string.family_consent))
    RecoveryStatus(status.recovery)
    Text(stringResource(Res.string.family_setup))
    status.contacts.forEach {
        Text(it.email, style = MaterialTheme.typography.titleMedium)
        ViewStatus(it.status)
    }
    Button(onClick = { state.open(ACCESS) }) {
        Text(stringResource(Res.string.family_manage_access))
    }
}

@Composable
private fun Manager(status: FamilyState.Manager, state: FamilyScreenState) {
    val org = "organizations/${status.orgId}"
    Text(stringResource(Res.string.family_manager), style = MaterialTheme.typography.titleLarge)
    if (!status.automatic) {
        Text(stringResource(Res.string.family_policy))
        Button(onClick = { state.open("$org/settings/policies") }) {
            Text(stringResource(Res.string.family_policy_open))
        }
    } else {
        Text(stringResource(Res.string.family_automatic))
        OutlinedButton(onClick = { state.open("$org/members") }) {
            Text(stringResource(Res.string.family_members))
        }
    }
    status.rows.forEach { row ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(row.member.email, style = MaterialTheme.typography.titleMedium)
                if (row.member.status != CONFIRMED) {
                    Text(stringResource(Res.string.family_pending))
                } else {
                    if (row.ready) Text(stringResource(Res.string.family_ready))
                    RecoveryStatus(row.recovery)
                    ViewStatus(row.grant?.status)
                    val id = row.viewId
                    if (id != null) {
                        Button(onClick = { state.open("$ACCESS/$id") }) {
                            Text(stringResource(Res.string.family_view))
                        }
                    } else {
                        TextButton(onClick = { state.open(ACCESS) }) {
                            Text(stringResource(Res.string.family_manage_access))
                        }
                    }
                    if (row.recovery) RecoveryButton(row.member.email, state.recover)
                }
            }
        }
    }
}

@Composable
private fun RecoveryButton(email: String, recover: () -> Unit) {
    var show by remember(email) { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }) {
        Text(stringResource(Res.string.family_reset))
    }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text(email) },
            text = { Text(stringResource(Res.string.family_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    show = false
                    recover()
                }) {
                    Text(stringResource(Res.string.family_web))
                }
            },
            dismissButton = {
                TextButton(onClick = { show = false }) {
                    Text(stringResource(Res.string.close))
                }
            },
        )
    }
}

@Composable
private fun RecoveryStatus(enabled: Boolean) {
    Text(stringResource(if (enabled) Res.string.family_enrolled else Res.string.family_unavailable))
}

@Composable
private fun ViewStatus(status: Int?) {
    val message = when (status) {
        0 -> Res.string.family_invited
        1 -> Res.string.family_accepted
        2 -> Res.string.family_request
        3 -> Res.string.family_approve
        4 -> Res.string.family_approved
        else -> Res.string.family_missing
    }
    Text(stringResource(message))
}
