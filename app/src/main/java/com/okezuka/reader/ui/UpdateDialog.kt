package com.okezuka.reader.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.okezuka.reader.BuildConfig
import com.okezuka.reader.data.UpdateInfo
import com.okezuka.reader.data.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var needPermission by remember { mutableStateOf(false) }

    fun tryInstall() {
        val f = apk ?: return
        if (Updater.canInstall(ctx)) { needPermission = false; Updater.install(ctx, f) } else needPermission = true
    }
    // coming back from the "install unknown apps" screen
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && needPermission && Updater.canInstall(ctx)) tryInstall() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }

    AlertDialog(
        onDismissRequest = { if (progress == null) onDismiss() }, containerColor = Ok.Surface,
        title = { Text("Readly ${info.versionName} is available", fontFamily = Serif) },
        text = {
            Column {
                Text("You have ${BuildConfig.VERSION_NAME}. ${if (info.sizeBytes > 0) "Download size %.0f MB.".format(info.sizeBytes / 1e6) else ""}", color = Ok.TextDim, fontSize = 13.sp)
                if (info.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("WHAT'S NEW", style = SectionLabel)
                    Text(info.notes, color = Ok.Text, fontSize = 14.sp, modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()))
                }
                progress?.let { p ->
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)), color = Ok.Accent, trackColor = Ok.Border, drawStopIndicator = {})
                    Text(if (apk != null) "Downloaded. Tap Install." else "Downloading… ${(p * 100).toInt()}%", color = Ok.TextFaint, fontSize = 12.sp)
                }
                if (needPermission) {
                    Spacer(Modifier.height(10.dp))
                    Text("Android needs your permission once to let Readly install its updates. Tap Allow, switch it on, then come back.", color = Ok.Accent, fontSize = 13.sp)
                }
                error?.let { Spacer(Modifier.height(10.dp)); Text(it, color = Ok.Error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            when {
                needPermission -> TextButton({ Updater.openInstallPermission(ctx) }) { Text("Allow", color = Ok.Accent) }
                apk != null -> TextButton({ tryInstall() }) { Text("Install", color = Ok.Accent) }
                progress == null -> TextButton({
                    error = null; progress = 0f
                    job = scope.launch {
                        runCatching { Updater.download(ctx, info) { progress = it } }
                            .onSuccess { apk = it; progress = 1f; tryInstall() }
                            .onFailure { if (it !is kotlinx.coroutines.CancellationException) { error = "Download failed. Check your connection and try again."; progress = null } }
                    }
                }) { Text("Update now", color = Ok.Accent) }
                else -> {}
            }
        },
        dismissButton = {
            TextButton({ job?.cancel(); if (progress == null && apk == null) Updater.skip(ctx, info.versionCode); onDismiss() }) {
                Text(if (progress == null && apk == null) "Skip this version" else "Cancel", color = Ok.TextDim)
            }
        },
    )
}
