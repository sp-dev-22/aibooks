package com.somdatt.aibooks.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import com.somdatt.aibooks.data.model.CoverDetails

/**
 * Edits a book's title and dresses up its cover: the design, plus the
 * lines written on it. The same text is drawn on the exported PDF, so a
 * book keeps one face.
 */
@Composable
fun CoverEditorDialog(
    bookTitle: String,
    initialStyle: Int,
    initialDetails: CoverDetails,
    onDismiss: () -> Unit,
    onSave: (title: String, style: Int, details: CoverDetails) -> Unit,
) {
    var title by remember { mutableStateOf(bookTitle) }
    var style by remember { mutableIntStateOf(initialStyle) }
    var details by remember { mutableStateOf(initialDetails) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cover_details_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BookCover(
                    style = style,
                    title = title,
                    details = details,
                    titleSize = 17,
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .aspectRatio(0.68f),
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.book_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    stringResource(R.string.cover_style),
                    style = MaterialTheme.typography.labelLarge,
                )
                CoverStyles.all.chunked(6).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { design ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { style = design.id },
                            ) {
                                CoverSwatch(
                                    design = design,
                                    selected = style == design.id,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        repeat(6 - row.size) {
                            Box(Modifier.weight(1f))
                        }
                    }
                }

                OutlinedTextField(
                    value = details.subtitle,
                    onValueChange = { details = details.copy(subtitle = it) },
                    label = { Text(stringResource(R.string.cover_subtitle)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = details.author,
                    onValueChange = { details = details.copy(author = it) },
                    label = { Text(stringResource(R.string.cover_author)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = details.publisher,
                    onValueChange = { details = details.copy(publisher = it) },
                    label = { Text(stringResource(R.string.cover_publisher)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = details.series,
                    onValueChange = { details = details.copy(series = it) },
                    label = { Text(stringResource(R.string.cover_series)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = details.edition,
                    onValueChange = { details = details.copy(edition = it) },
                    label = { Text(stringResource(R.string.cover_edition)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.cover_details_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title.trim().ifBlank { bookTitle }, style, details) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
