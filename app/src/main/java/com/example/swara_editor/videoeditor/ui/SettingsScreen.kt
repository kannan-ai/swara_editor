package com.example.swara_editor.videoeditor.ui

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.example.swara_editor.videoeditor.data.AppSettings
import com.example.swara_editor.videoeditor.data.UpdateChecker
import com.example.swara_editor.videoeditor.data.UpdateInfo
import com.example.swara_editor.videoeditor.diagnostics.EditorDiagnosticEngine
import com.example.swara_editor.videoeditor.models.Resolution
import com.example.swara_editor.videoeditor.utils.ApkSharer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@UnstableApi
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateOledEnabled: (Boolean) -> Unit,
    onUpdateDefaultResolution: (Resolution) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isSystemDark = isSystemInDarkTheme()
    var isRunningDiagnostic by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // SECTION A: APPEARANCE & THEME
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Follow system theme", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isSystemDark) Icons.Default.NightsStay else Icons.Default.WbSunny,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("System Theme (Android Default)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (isSystemDark) "Currently in Dark Mode" else "Currently in Light Mode",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }
            }

            // SECTION B: OLED DISPLAY
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Brightness2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("OLED Display", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Save battery on OLED displays", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pure OLED Black (True Dark)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSystemDark) MaterialTheme.colorScheme.onSurface else Color.Gray
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isSystemDark)
                                    "Turns dark pixels completely off to save battery on OLED displays"
                                else
                                    "OLED mode works only when Dark system theme is active",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray
                            )
                        }

                        Switch(
                            checked = settings.isOledEnabled,
                            onCheckedChange = { enabled -> onUpdateOledEnabled(enabled) },
                            enabled = isSystemDark
                        )
                    }
                }
            }

            // SECTION C: EDITOR DEFAULTS
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Editor Defaults", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Default Export Quality", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Resolution.R_720P to "720p",
                            Resolution.R_1080P to "1080p Full HD",
                            Resolution.R_4K to "4K Ultra HD"
                        ).forEach { (res, label) ->
                            val isSelected = settings.defaultExportResolution == res
                            FilterChip(
                                selected = isSelected,
                                onClick = { onUpdateDefaultResolution(res) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                                } else null
                            )
                        }
                    }
                }
            }

            // SECTION D: ABOUT & UPDATES
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("About & Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Swara Studio Gallery v0.0.1", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("Media3 ExoPlayer & Transformer 1.11.0", style = MaterialTheme.typography.labelSmall, color = Color.Gray)

                    Spacer(modifier = Modifier.height(12.dp))

                    var isCheckingUpdate by remember { mutableStateOf(false) }
                    var updateCheckInfo by remember { mutableStateOf<UpdateInfo?>(null) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                isCheckingUpdate = true
                                scope.launch {
                                    val info = UpdateChecker.checkForUpdates()
                                    isCheckingUpdate = false
                                    updateCheckInfo = info
                                }
                            },
                            enabled = !isCheckingUpdate,
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                            } else {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Check for Updates", fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                isRunningDiagnostic = true
                                scope.launch {
                                    val engine = EditorDiagnosticEngine(context)
                                    val results = engine.runFullDiagnostic()
                                    val passed = results.count { it.isPassed }
                                    isRunningDiagnostic = false
                                    Log.i("SWARA_DIAGNOSTIC", "Diagnostic complete: $passed/9 Passed")
                                }
                            },
                            enabled = !isRunningDiagnostic,
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            if (isRunningDiagnostic) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Diagnostics", fontSize = 12.sp)
                            }
                        }
                    }

                    var isSharingApk by remember { mutableStateOf(false) }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            isSharingApk = true
                            scope.launch {
                                ApkSharer.shareAppApk(context)
                                isSharingApk = false
                            }
                        },
                        enabled = !isSharingApk,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().height(40.dp)
                    ) {
                        if (isSharingApk) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                        } else {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share App APK File")
                        }
                    }

                    if (updateCheckInfo != null) {
                        val info = updateCheckInfo!!
                        AlertDialog(
                            onDismissRequest = { updateCheckInfo = null },
                            icon = {
                                Icon(
                                    imageVector = if (info.hasUpdate) Icons.Default.SystemUpdate else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            title = {
                                Text(if (info.hasUpdate) "New Update Available (${info.latestVersion})" else "Swara Editor is Up to Date")
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (info.hasUpdate)
                                            "A new version (${info.latestVersion}) is available on GitHub!"
                                        else
                                            "You are running the latest version (${info.currentVersion}). Connected live to GitHub Releases (kannan-ai/swara_editor)."
                                    )
                                    if (info.releaseNotes.isNotBlank()) {
                                        Text(
                                            text = info.releaseNotes.take(300),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.Gray
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                        context.startActivity(intent)
                                        updateCheckInfo = null
                                    }
                                ) {
                                    Text(if (info.hasUpdate) "Download Update" else "View GitHub Releases")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { updateCheckInfo = null }) {
                                    Text("Close")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
