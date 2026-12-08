package com.example.geckobrowser.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.geckobrowser.engine.AndroidPermissionRequest
import com.example.geckobrowser.engine.ChoiceItem
import com.example.geckobrowser.engine.Credentials
import com.example.geckobrowser.engine.FilePickerRequest
import com.example.geckobrowser.engine.PagePrompt

/** Renders dialogs requested by the current page: alert / confirm / prompt / select / login. */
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
                        OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true)
                    }
                },
                confirmButton = { TextButton(onClick = { prompt.onResult(value) }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { prompt.onResult(null) }) { Text("Cancel") } },
            )
        }

        is PagePrompt.Choice -> ChoiceDialog(prompt)

        is PagePrompt.Auth -> AuthDialog(prompt, host)

        is PagePrompt.SitePermission -> AlertDialog(
            onDismissRequest = { prompt.onResult(false) },
            title = { Text(prompt.host.ifBlank { "This site" }) },
            text = { Text("wants to ${prompt.what}.") },
            confirmButton = { TextButton(onClick = { prompt.onResult(true) }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { prompt.onResult(false) }) { Text("Block") } },
        )
    }
}

@Composable
private fun ChoiceDialog(prompt: PagePrompt.Choice) {
    // ids of the currently ticked options (used for multi-select and to mark the current single choice)
    val selected = remember(prompt) {
        prompt.items.filter { it.selected && !it.isHeader }.map { it.id }.toMutableStateList()
    }

    AlertDialog(
        onDismissRequest = { prompt.onResult(null) },
        title = { Text(prompt.title.ifBlank { "Select" }) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                items(prompt.items) { item ->
                    ChoiceRow(
                        item = item,
                        multiple = prompt.multiple,
                        checked = item.id in selected,
                        onClick = {
                            if (prompt.multiple) {
                                if (item.id in selected) selected.remove(item.id) else selected.add(item.id)
                            } else {
                                prompt.onResult(listOf(item.id))
                            }
                        },
                    )
                }
            }
        },
        confirmButton = {
            if (prompt.multiple) {
                TextButton(onClick = { prompt.onResult(selected.toList()) }) { Text("OK") }
            }
        },
        dismissButton = { TextButton(onClick = { prompt.onResult(null) }) { Text("Cancel") } },
    )
}

@Composable
private fun ChoiceRow(item: ChoiceItem, multiple: Boolean, checked: Boolean, onClick: () -> Unit) {
    if (item.separator) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        return
    }
    if (item.isHeader) {
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = (item.depth * 16).dp, top = 8.dp, bottom = 4.dp),
        )
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (item.disabled) 0.5f else 1f)
            .then(if (item.disabled) Modifier else Modifier.clickable(onClick = onClick))
            .padding(start = (item.depth * 16).dp),
    ) {
        if (multiple) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = !item.disabled)
        } else {
            RadioButton(selected = checked, onClick = null, enabled = !item.disabled)
        }
        Text(text = item.label, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 12.dp))
    }
}

@Composable
private fun AuthDialog(prompt: PagePrompt.Auth, pageHost: String) {
    var username by remember(prompt) { mutableStateOf(prompt.initialUsername) }
    var password by remember(prompt) { mutableStateOf("") }
    val where = prompt.host.removePrefix("https://").removePrefix("http://").substringBefore('/')
        .ifBlank { pageHost }

    AlertDialog(
        onDismissRequest = { prompt.onResult(null) },
        title = { Text(if (where.isBlank()) "Sign in" else "Sign in to $where") },
        text = {
            Column {
                if (prompt.message.isNotBlank()) {
                    Text(prompt.message)
                    Spacer(Modifier.height(12.dp))
                }
                if (!prompt.onlyPassword) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { prompt.onResult(Credentials(username, password)) }) { Text("Sign in") }
        },
        dismissButton = { TextButton(onClick = { prompt.onResult(null) }) { Text("Cancel") } },
    )
}

/** Opens the system file picker for <input type="file"> and reports the result back to the page. */
@Composable
fun FilePickerHost(request: FilePickerRequest) {
    val context = LocalContext.current
    val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        request.onResult(context, listOfNotNull(uri))
    }
    val multi = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        request.onResult(context, uris)
    }
    val types = request.mimeTypes.filter { it.contains('/') }.ifEmpty { listOf("*/*") }.toTypedArray()

    LaunchedEffect(request) {
        if (request.multiple) multi.launch(types) else single.launch(types)
    }
}

/** Asks Android for the system permissions (location, camera, microphone) a site feature needs. */
@Composable
fun AndroidPermissionHost(request: AndroidPermissionRequest) {
    // Location is fine with either "precise" or "approximate"; camera + mic need all of them.
    val anyIsEnough = request.permissions.all { it.startsWith("android.permission.ACCESS_") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        request.onResult(if (anyIsEnough) results.values.any { it } else results.values.all { it })
    }
    LaunchedEffect(request) {
        launcher.launch(request.permissions.toTypedArray())
    }
}
