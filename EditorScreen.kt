package com.example.apkhub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(project: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var files by remember { mutableStateOf(ProjectStore.textFiles(ctx, project)) }
    var selected by remember {
        mutableStateOf(files.firstOrNull { it.endsWith("MainActivity.kt") } ?: files.firstOrNull())
    }
    var text by remember { mutableStateOf("") }
    var dirty by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showBuild by remember { mutableStateOf(false) }

    LaunchedEffect(selected) {
        text = selected?.let { ProjectStore.read(ctx, project, it) } ?: ""
        dirty = false
    }

    fun save() {
        selected?.let {
            ProjectStore.write(ctx, project, it, text)
            dirty = false
            scope.launch { snackbar.showSnackbar("تم الحفظ") }
        }
    }

    BackHandler {
        if (dirty) save()
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project) },
                navigationIcon = {
                    TextButton(onClick = { if (dirty) save(); onBack() }) { Text("رجوع") }
                },
                actions = {
                    TextButton(onClick = { if (dirty) save(); showBuild = true }) { Text("بناء") }
                    TextButton(onClick = { showNew = true }) { Text("ملف جديد") }
                    TextButton(onClick = { save() }, enabled = dirty) { Text("حفظ") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(files) { path ->
                    FilterChip(
                        selected = path == selected,
                        onClick = {
                            if (dirty) save()
                            selected = path
                        },
                        label = { Text(path.substringAfterLast('/')) }
                    )
                }
            }
            selected?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            // الكود يُكتب دائمًا من اليسار إلى اليمين
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; dirty = true },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    modifier = Modifier.fillMaxSize().padding(8.dp)
                )
            }
        }
    }

    if (showBuild) BuildDialog(project, onDismiss = { showBuild = false })

    if (showNew) {
        var path by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text("ملف جديد") },
            text = {
                OutlinedTextField(
                    path, { path = it },
                    label = { Text("المسار مثل app/src/main/res/values/colors.xml") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = path.trim().trimStart('/')
                    if (p.isNotEmpty()) {
                        if (dirty) save()
                        runCatching { ProjectStore.write(ctx, project, p, "") }
                        files = ProjectStore.textFiles(ctx, project)
                        selected = p
                    }
                    showNew = false
                }) { Text("إنشاء") }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text("إلغاء") } }
        )
    }
}
