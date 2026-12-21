package com.reillyfarrell.stockroom.ui.common

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.reillyfarrell.stockroom.R

/**
 * Lays out the icon and text itself, because the version of this button with
 * separate icon and text slots hides the text from screen readers.
 */
@Composable
fun AddButton(text: String, onClick: () -> Unit) {
    ExtendedFloatingActionButton(onClick = onClick) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text(text)
    }
}
