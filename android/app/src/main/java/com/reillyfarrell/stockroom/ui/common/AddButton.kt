package com.reillyfarrell.stockroom.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.reillyfarrell.stockroom.R

/**
 * Lays out the icon and text itself, because the version of this button with
 * separate icon and text slots hides the text from screen readers.
 */
@Composable
fun AddButton(text: String, @DrawableRes icon: Int = R.drawable.ic_add, onClick: () -> Unit) {
    ExtendedFloatingActionButton(onClick = onClick) {
        Icon(painterResource(icon), contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text(text)
    }
}

/** Scanning is quicker, so it gets the big button. */
@Composable
fun AddItemButtons(onScan: () -> Unit, onAddReceipt: () -> Unit, onAddItem: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.End,
    ) {
        SmallFloatingActionButton(onClick = onAddItem) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_item))
        }
        SmallFloatingActionButton(onClick = onAddReceipt) {
            Icon(painterResource(R.drawable.ic_receipt), stringResource(R.string.receipt_title))
        }
        AddButton(stringResource(R.string.scan), R.drawable.ic_scan, onClick = onScan)
    }
}
