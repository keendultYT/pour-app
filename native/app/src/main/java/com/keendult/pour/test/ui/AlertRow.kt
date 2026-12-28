package com.keendult.pour.test.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.keendult.pour.test.data.WinnerAlert

/** '1위가 되면 알림 받기' */
@Composable
fun AlertRow(sub: String, onChanged: () -> Unit) { val c = LocalContext.current; AlertSwitch("1위가 되면 알림 받기", sub, { WinnerAlert.wanted(c) }, { WinnerAlert.allowed(c) }) { WinnerAlert.want(c, it); if (it) onChanged() } }

/** 알림 하나를 켜고 끄는 줄. 켤 때만 안드로이드가 허용을 물음. 폰에서 막혀 있으면 폰 설정을 여는 버튼으로 바뀜 */
@Composable
fun AlertSwitch(title: String, sub: String, wanted: () -> Boolean, allowed: () -> Boolean, want: (Boolean) -> Unit) {
    val ctx = LocalContext.current; val act = LocalActivity.current
    var on by remember { mutableStateOf(wanted()) }; var ok by remember { mutableStateOf(allowed()) }
    LifecycleResumeEffect(Unit) { ok = allowed(); on = wanted(); onPauseOrDispose { } }
    fun set(v: Boolean) { want(v); on = v; ok = allowed() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        // 두 번 거절하면 안드로이드가 더 묻지 않으므로, 그때는 폰 설정을 여는 버튼을 보여 줌
        if (yes || act?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) != true) set(true)
    }
    if (on && !ok) Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
        Words2(title, "폰 설정에서 더블블룸 알림이 꺼져 있어요")
        LineButton("폰 알림 설정 열기", { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }, Modifier.fillMaxWidth())
    } else Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { v -> if (v && Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else set(v) }.heightIn(min = 60.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) { Column(Modifier.weight(1f)) { Words2(title, sub) }; Knob(on) }
}

/** 내리는 동안 다른 앱을 볼 때의 알림. 끄고 켜는 것은 폰 설정에서 */
@Composable
fun BrewNoteRow() {
    val ctx = LocalContext.current; var ok by remember { mutableStateOf(com.keendult.pour.test.Guard.allowed(ctx)) }
    LifecycleResumeEffect(Unit) { ok = com.keendult.pour.test.Guard.allowed(ctx); onPauseOrDispose { } }
    LinkRow("내리는 동안 알림", if (ok) "켜져 있어요 · 다른 앱을 봐도 시간과 무게가 보여요" else "꺼져 있어요 · 눌러서 폰 설정에서 켜기") { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
}

@Composable
private fun Words2(title: String, sub: String) = Column { Text(title, color = pour.txt, style = MaterialTheme.typography.titleSmall); Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
