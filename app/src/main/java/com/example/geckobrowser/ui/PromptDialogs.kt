package com.example.geckobrowser.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.geckobrowser.engine.PagePrompt

/** Renders alert / confirm / prompt dialogs requested by the current page. */
@Composable
fun PagePromptDialog(prompt: PagePrompt, host: String) {
    val heading = prompt.title.ifBlank { if (host.isBlank()) "Message from the page" else "Message from $host" }

    when (prompt) {
        is PagePrompt.Alert -> AlertDialog(
            onDismissRequest = prompt.onDone,
            title = { Text(heading) },
            text = { Text(prompt.message) },
            confirmButton = { TextButton(onClick = prompt.onDone) { Text("OK") } },
        )

        is PagePrompt.Confirm -> AlertDialog(
            onDismissRequest = { prompt.onResult(false) },
            title = { Text(heading) },
            text = { Text(prompt.message) },
            confirmButton = { TextButton(onClick = { prompt.onResult(true) }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { prompt.onResult(false) }) { Text("Cancel") } },
        )

        is PagePrompt.Text -> {
            var value by remember(prompt) { mutableStateOf(prompt.defaultValue) }
            AlertDialog(
                onDismissRequest = { prompt.onResult(null) },
                title = { Text(heading) },
                text = {
                    Column {
                        Text(prompt.message)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = value,
                            onValueChange = { value = it },
                            singleLine = true,
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { prompt.onResult(value) }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { prompt.onResult(null) }) { Text("Cancel") } },
            )
        }
    }
}
