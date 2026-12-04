package com.rietakamine.ballpensaexam.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rietakamine.ballpensaexam.domain.model.KeySetInfo

/** One chip per answer key. Used by the scanner and the review screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeySetPicker(
    keySets: List<KeySetInfo>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        keySets.forEach { k ->
            FilterChip(selected = k.id == selectedId, onClick = { onSelect(k.id) }, label = { Text(k.name) })
        }
    }
}