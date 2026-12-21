package com.brahm.dualspeaker

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var engine: AudioEngine
    private var a2dp: BluetoothProfile? = null
    private var speakers by mutableStateOf(listOf<Pair<String, String>>()) // name to address
    private var paired by mutableStateOf(listOf<String>())
    private var selected by mutableStateOf(listOf<String>())
    private var message by mutableStateOf("")

    private fun allowed() =
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun refresh() {
        if (!allowed()) { message = "Allow Nearby devices to see your speakers."; return }
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        if (adapter == null || !adapter.isEnabled) { speakers = emptyList(); message = "Turn Bluetooth on."; return }
        paired = adapter.bondedDevices.map { it.name ?: it.address }
        speakers = a2dp?.connectedDevices?.map { (it.name ?: "Speaker") to it.address } ?: emptyList()
        selected = selected.filter { s -> speakers.any { it.second == s } }
        if (selected.isEmpty()) selected = speakers.take(2).map { it.second }
        message = when {
            engine.route(selected) -> "Two outputs requested. Confirm by ear: both speakers must play."
            speakers.size < 2 -> "Connect two speakers."
            else -> "${speakers.size} connected, but only ${engine.outputs().size} audio output exposed. " +
                "This is NOT dual playback unless OxygenOS Dual Audio is on and you hear both."
        }
    }

    private fun connectProfile() {
        if (!allowed()) return
        getSystemService(BluetoothManager::class.java).adapter?.getProfileProxy(this,
            object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(p: Int, proxy: BluetoothProfile) { a2dp = proxy; refresh() }
                override fun onServiceDisconnected(p: Int) { a2dp = null }
            }, BluetoothProfile.A2DP)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = AudioEngine(this) { message = it }
        engine.watch { window.decorView.postDelayed({ refresh() }, 700) }
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface(Modifier.fillMaxSize()) { Screen() } } }
        connectProfile()
    }

    override fun onResume() { super.onResume(); refresh() }

    override fun onDestroy() {
        a2dp?.let { getSystemService(BluetoothManager::class.java).adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        engine.release()
        super.onDestroy()
    }

    @Composable
    private fun Screen() {
        val permission = rememberLauncherForActivityResult(RequestPermission()) { connectProfile(); refresh() }
        val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { if (it.isNotEmpty()) engine.load(it) }
        LaunchedEffect(Unit) { if (!allowed()) permission.launch(Manifest.permission.BLUETOOTH_CONNECT) }
        var tick by remember { mutableIntStateOf(0) }
        var volume by remember { mutableFloatStateOf(1f) }
        LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
        val p = engine.main
        val position = remember(tick) { p.currentPosition }
        val duration = remember(tick) { p.duration.coerceAtLeast(0) }
        val title = remember(tick) {
            p.mediaMetadata.title?.toString()
                ?: p.currentMediaItem?.localConfiguration?.uri?.lastPathSegment?.substringAfterLast('/')
                ?: "No song selected"
        }
        fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Dual Speaker", style = MaterialTheme.typography.headlineMedium)
            Text("● ${speakers.size} Bluetooth audio device(s) connected")
            for (i in 0 until maxOf(2, speakers.size)) {
                val s = speakers.getOrNull(i)
                Card(onClick = {
                    s?.let {
                        selected = if (it.second in selected) selected - it.second else (selected + it.second).takeLast(2)
                        refresh()
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(s?.first ?: "Speaker ${i + 1}")
                        Text(when { s == null -> "Not connected"; s.second in selected -> "Connected · selected"; else -> "Connected" })
                    }
                }
            }
            Button(onClick = { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                modifier = Modifier.fillMaxWidth()) { Text("Connect Both (opens Bluetooth settings)") }
            Text(message)
            Text("Paired: " + paired.joinToString().ifEmpty { "none" }, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Choose songs") }
            Text(title)
            Slider(value = position.toFloat().coerceIn(0f, duration.toFloat()), valueRange = 0f..maxOf(1f, duration.toFloat()),
                onValueChange = { engine.seek(it.toLong()); tick++ })
            Text("${time(position)} / ${time(duration)}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { engine.previous() }) { Text("Prev") }
                Button(onClick = { engine.toggle() }) { Text(if (tick >= 0 && p.isPlaying) "Pause" else "Play") }
                Button(onClick = { engine.next() }) { Text("Next") }
            }
            Text("App volume")
            Slider(value = volume, onValueChange = { volume = it; engine.volume(it) })
        }
    }
}
