package com.reillyfarrell.stockroom.ui.account

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.account.Account
import com.reillyfarrell.stockroom.account.SignInResult
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AccountScreen(onBack: () -> Unit, viewModel: AccountViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    AccountContent(
        state,
        onBack = onBack,
        onSignIn = { activity?.let(viewModel::signIn) },
        onSyncNow = viewModel::syncNow,
        onSignOut = viewModel::signOut,
        onSignOutAnyway = viewModel::signOutAnyway,
        onStaySignedIn = viewModel::staySignedIn,
    )
}

@Composable
fun AccountContent(
    state: AccountState?,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onSignOutAnyway: () -> Unit,
    onStaySignedIn: () -> Unit,
) {
    Scaffold(topBar = { BackTopBar(stringResource(R.string.account), onBack) }) { padding ->
        if (state == null) return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.isBusy || state.isSyncing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.account == null) {
                SignedOut(state, onSignIn)
            } else {
                SignedIn(state.account, state, onSyncNow, onSignOut)
            }
        }
        if (state.confirmSignOut) {
            ConfirmSignOut(state.unsentCount, onSignOutAnyway, onStaySignedIn)
        }
    }
}

@Composable
private fun SignedOut(state: AccountState, onSignIn: () -> Unit) {
    Text(stringResource(R.string.sign_in_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.sign_in_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
    state.signInProblem?.let { problem ->
        val text = if (problem == SignInResult.NoBrowser) R.string.sign_in_no_browser else R.string.sign_in_failed
        Text(stringResource(text), color = MaterialTheme.colorScheme.error)
    }
    Button(onSignIn, Modifier.fillMaxWidth(), enabled = !state.isBusy) {
        Text(stringResource(R.string.sign_in))
    }
}

@Composable
private fun SignedIn(account: Account, state: AccountState, onSyncNow: () -> Unit, onSignOut: () -> Unit) {
    Column {
        Text(
            stringResource(R.string.signed_in_as),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(account.email ?: stringResource(R.string.your_account), style = MaterialTheme.typography.titleLarge)
    }
    Column {
        Text(
            when {
                state.isSyncing -> stringResource(R.string.syncing)
                state.unsentCount > 0 ->
                    pluralStringResource(R.plurals.changes_waiting, state.unsentCount, state.unsentCount)
                state.syncedAt == null -> stringResource(R.string.not_synced_yet)
                else -> stringResource(R.string.all_backed_up)
            },
        )
        state.syncedAt?.let {
            Text(
                stringResource(R.string.last_synced, it.forPeople()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Button(onSyncNow, Modifier.fillMaxWidth(), enabled = !state.isBusy && !state.isSyncing) {
        Text(stringResource(R.string.sync_now))
    }
    OutlinedButton(onSignOut, Modifier.fillMaxWidth(), enabled = !state.isBusy) {
        Text(stringResource(R.string.sign_out))
    }
    Text(
        stringResource(R.string.sign_out_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ConfirmSignOut(unsentCount: Int, onSignOut: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.sign_out_lose_title)) },
        text = { Text(pluralStringResource(R.plurals.sign_out_lose_body, unsentCount, unsentCount)) },
        confirmButton = {
            TextButton(onSignOut) {
                Text(stringResource(R.string.sign_out_anyway), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun Instant.forPeople(): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(atZone(ZoneId.systemDefault()))
