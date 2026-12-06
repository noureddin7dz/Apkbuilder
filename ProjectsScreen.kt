package com.example.apkhub

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    var projects by remember { mutableStateOf(ProjectStore.list(ctx)) }
    var showCreate by remember { mutableStateOf(false) }
    var showGh by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<String?>(null) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var exportProject by remember { mutableStateOf<String?>(null) }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri = uri
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val p = exportProject
        if (uri != null && p != null) {
            val ok = runCatching { ProjectStore.exportZip(ctx, p, uri) }.isSuccess
            Toast.makeText(ctx, if (ok) "تم التصدير" else "فشل التصدير", Toast.LENGTH_SHORT).show()
        }
        exportProject = null
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = {
                importPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            }) { Text("استيراد ZIP") }
        },
        topBar = {
            TopAppBar(
                title = { Text("مشاريعي") },
                actions = {
                    TextButton(onClick = { showGh = true }) { Text("GitHub") }
                    TextButton(onClick = { showCreate = true }) { Text("مشروع جديد") }
                }
            )
        }
    ) { padding ->
        if (projects.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("لا توجد مشاريع بعد.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(projects, key = { it }) { name ->
                    Card(onClick = { onOpen(name) }, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Row {
                                TextButton(onClick = {
                                    exportProject = name
                                    exportLauncher.launch("$name.zip")
                                }) { Text("تصدير") }
                                TextButton(onClick = { toDelete = name }) { Text("حذف") }
                            }
                        }
                    }
                }
            }
        }
    }

    importUri?.let { uri ->
        var name by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { importUri = null },
            title = { Text("استيراد مشروع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("اسم المشروع") }, singleLine = true)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val err = ProjectStore.importZip(ctx, uri, name.trim())
                    if (err == null) {
                        projects = ProjectStore.list(ctx)
                        importUri = null
                    } else error = err
                }) { Text("استيراد") }
            },
            dismissButton = { TextButton(onClick = { importUri = null }) { Text("إلغاء") } }
        )
    }

    if (showGh) GitHubSettingsDialog { showGh = false }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var pkg by remember { mutableStateOf("com.example.myapp") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("مشروع جديد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("اسم المشروع") }, singleLine = true)
                    OutlinedTextField(pkg, { pkg = it }, label = { Text("اسم الحزمة") }, singleLine = true)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val err = ProjectStore.create(ctx, name.trim(), pkg.trim())
                    if (err == null) {
                        projects = ProjectStore.list(ctx)
                        showCreate = false
                    } else error = err
                }) { Text("إنشاء") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("إلغاء") } }
        )
    }

    toDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("حذف المشروع؟") },
            text = { Text("سيُحذف $name وكل ملفاته نهائيًا.") },
            confirmButton = {
                TextButton(onClick = {
                    ProjectStore.delete(ctx, name)
                    projects = ProjectStore.list(ctx)
                    toDelete = null
                }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("إلغاء") } }
        )
    }
}
