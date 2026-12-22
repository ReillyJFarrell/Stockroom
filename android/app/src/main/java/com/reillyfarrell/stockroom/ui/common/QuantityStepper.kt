package com.reillyfarrell.stockroom.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.reillyfarrell.stockroom.R

@Composable
fun QuantityStepper(name: String, quantity: Int, min: Int = 0, onChange: (change: Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(-1) }, enabled = quantity > min) {
            Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.use_one, name))
        }
        Text(
            quantity.toString(),
            Modifier.widthIn(min = 24.dp),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = { onChange(1) }) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_one, name))
        }
    }
}
