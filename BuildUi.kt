package com.example.apkhub

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun GitHubSettingsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val current = remember { GitHubSettings.load(ctx) }
    var owner by remember { mutableStateOf(current?.owner ?: "") }
    var token by remember { mutableStateOf(current?.token ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إعدادات GitHub") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(owner, { owner = it }, label = { Text("اسم المستخدم") }, singleLine = true)
                OutlinedTextField(
                    token, { token = it },
                    label = { Text("Token (repo + workflow)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                GitHubSettings.save(ctx, owner, token)
                onDismiss()
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun BuildDialog(project: String, onDismiss: () -> Unit, vm: BuildViewModel = viewModel()) {
    val logs by vm.logs.collectAsState()
    val running by vm.running.collectAsState()

    LaunchedEffect(Unit) { vm.build(project) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("بناء $project") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                logs.forEach { Text(it, fontSize = 12.sp) }
                if (running) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (running) "إخفاء" else "إغلاق") }
        }
    )
}
