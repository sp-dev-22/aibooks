package com.somdatt.aibooks.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.somdatt.aibooks.R
import com.somdatt.aibooks.ui.common.CoverStyles
import com.somdatt.aibooks.ui.common.CoverSwatch

@Composable
fun NewBookDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, style: Int, voiceGender: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var style by remember { mutableIntStateOf(0) }
    // "" = device default; "male" / "female" picks a matching voice when
    // the book is read aloud (see TtsEngine.pickVoiceForGender).
    var voiceGender by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_new_book)) },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.new_book_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.cover_pick),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 240.dp),
                ) {
                    items(CoverStyles.all, key = { it.id }) { design ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { style = design.id },
                        ) {
                            CoverSwatch(
                                design = design,
                                selected = style == design.id,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f),
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.new_book_voice),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = voiceGender.isEmpty(),
                        onClick = { voiceGender = "" },
                        label = { Text(stringResource(R.string.voice_default)) },
                    )
                    FilterChip(
                        selected = voiceGender == "male",
                        onClick = { voiceGender = "male" },
                        label = { Text(stringResource(R.string.voice_male)) },
                    )
                    FilterChip(
                        selected = voiceGender == "female",
                        onClick = { voiceGender = "female" },
                        label = { Text(stringResource(R.string.voice_female)) },
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(title.ifBlank { "Untitled" }, style, voiceGender) }) {
                Text(stringResource(R.string.new_book_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
