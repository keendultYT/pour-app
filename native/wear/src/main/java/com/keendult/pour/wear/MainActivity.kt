package com.keendult.pour.wear

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_ADVERTISE
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.BasicSwipeToDismissBox
import com.keendult.pour.wear.ui.Screen

class MainActivity : ComponentActivity() {
    private val vm: WatchModel by viewModels()
    private var then: (() -> Unit)? = null
    private val asker = registerForActivityResult(RequestMultiplePermissions()) { r ->
        val f = then; then = null
        if (r.filterKeys { it != POST_NOTIFICATIONS }.values.all { it }) f?.invoke() else say("설정 › 앱에서 근처 기기 권한을 켜 주세요")
    }
    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun ask(phone: Boolean, next: () -> Unit) {
        val need = if (Build.VERSION.SDK_INT < 31) (if (phone) emptyList() else listOf(ACCESS_FINE_LOCATION)) else listOf(BLUETOOTH_CONNECT, if (phone) BLUETOOTH_ADVERTISE else BLUETOOTH_SCAN)
        val miss = need.filter { checkSelfPermission(it) != PERMISSION_GRANTED }
        if (miss.isEmpty()) { next(); return }
        then = next; asker.launch((miss + if (Build.VERSION.SDK_INT >= 33 && !phone) listOf(POST_NOTIFICATIONS) else emptyList()).toTypedArray())
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent {
            BackHandler(vm.stack.size > 1) { vm.back() }
            val s by vm.scale.state.collectAsStateWithLifecycle()
            // 저울 쪽 알림말. 폰 화면 자리를 말하는 뒷부분은 뺌
            LaunchedEffect(s.message) { s.message?.let { say(it.substringBefore(" · 다른 저울이면")); vm.scale.messageShown() } }
            val at = vm.at; val under = vm.stack.getOrNull(vm.stack.lastIndex - 1)
            BasicSwipeToDismissBox(
                onDismissed = { if (!vm.back()) finish() }, modifier = Modifier.fillMaxSize(), userSwipeEnabled = !vm.busy,
                backgroundKey = under ?: "out", contentKey = at,
            ) { behind -> Box(Modifier.fillMaxSize().background(Color.Black)) { if (!behind) Screen(at, vm, ::ask) else if (under != null) Screen(under, vm, ::ask) } }
        }
    }
    override fun onStart() { super.onStart(); if (Build.VERSION.SDK_INT < 31 || checkSelfPermission(BLUETOOTH_SCAN) == PERMISSION_GRANTED) vm.shown() }
    override fun onStop() { super.onStop(); vm.hidden() }
}
