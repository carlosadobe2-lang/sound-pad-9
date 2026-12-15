package com.imaginario.soundpad9

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class Pad(val name: String, val uri: String = "")
private val padColors = listOf(
    Color(0xFFE94BCB), Color(0xFFB84DEB), Color(0xFF22C55E),
    Color(0xFF16A765), Color(0xFF38BDF8), Color(0xFFF4B942),
    Color(0xFFFF8A24), Color(0xFFDB4FCB), Color(0xFFEF579A)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SoundPadApp() }
    }
}

@Composable
fun SoundPadApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("soundpad", 0) }
    val scope = rememberCoroutineScope()
    val defaultPads = { List(9) { i -> Pad("Sonido ${i + 1}") } }

    var setNames by remember { mutableStateOf(listOf("Principal")) }
    var setPads by remember { mutableStateOf(mapOf("Principal" to defaultPads())) }
    var activeSet by remember { mutableStateOf("Principal") }
    val pads = setPads[activeSet] ?: defaultPads()
    var fadeMs by remember { mutableFloatStateOf(1200f) }
    var editDialog by remember { mutableStateOf(false) }
    var linkText by remember { mutableStateOf("") }
    var selectedPad by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    val players = remember { mutableMapOf<Int, ExoPlayer>() }
    val fadeJobs = remember { mutableMapOf<Int, Job>() }
    val playing = remember { mutableStateMapOf<Int, Boolean>() }

    fun updatePad(index: Int, pad: Pad) {
        val updated = pads.toMutableList()
        updated[index] = pad
        setPads = setPads + (activeSet to updated)
    }

    fun stopPad(index: Int) {
        val player = players[index] ?: return
        fadeJobs[index]?.cancel()
        fadeJobs[index] = scope.launch {
            val steps = 24
            val initialVolume = player.volume
            val stepDelay = (fadeMs.toLong() / steps).coerceAtLeast(1L)
            repeat(steps) { step ->
                player.volume = (initialVolume * (1f - (step + 1f) / steps)).coerceAtLeast(0f)
                delay(stepDelay)
            }
            player.stop()
            player.release()
            players.remove(index)
            fadeJobs.remove(index)
            playing[index] = false
        }
    }

    fun playPad(index: Int) {
        val source = pads[index].uri.trim()
        if (source.isBlank()) return
        if (source.contains("youtube.com", true) || source.contains("youtu.be", true)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            return
        }
        fadeJobs[index]?.cancel()
        players[index]?.release()
        val player = ExoPlayer.Builder(context).build()
        players[index] = player
        player.setMediaItem(MediaItem.fromUri(Uri.parse(source)))
        player.volume = 1f
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    player.release()
                    if (players[index] === player) players.remove(index)
                    playing[index] = false
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                player.release()
                if (players[index] === player) players.remove(index)
                playing[index] = false
            }
        })
        player.prepare()
        player.playWhenReady = true
        playing[index] = true
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            updatePad(selectedPad, pads[selectedPad].copy(uri = it.toString()))
        }
    }

    LaunchedEffect(Unit) {
        runCatching {
            val root = JSONObject(prefs.getString("data", "{}") ?: "{}")
            val namesJson = root.optJSONArray("setNames")
            if (namesJson != null && namesJson.length() > 0) {
                setNames = List(namesJson.length()) { namesJson.getString(it) }
            }
            val allPads = mutableMapOf<String, List<Pad>>()
            val setsJson = root.optJSONObject("sets")
            setNames.forEach { name ->
                val arr = setsJson?.optJSONArray(name)
                allPads[name] = if (arr != null) List(9) { i ->
                    if (i < arr.length()) arr.getJSONObject(i).let { Pad(it.optString("name", "Sonido ${i + 1}"), it.optString("uri")) }
                    else Pad("Sonido ${i + 1}")
                } else defaultPads()
            }
            setPads = allPads
            activeSet = root.optString("activeSet", setNames.first()).takeIf { it in setNames } ?: setNames.first()
            fadeMs = root.optDouble("fadeMs", 1200.0).toFloat().coerceIn(200f, 5000f)
        }
    }

    LaunchedEffect(setNames, setPads, activeSet, fadeMs) {
        val root = JSONObject()
        root.put("setNames", JSONArray(setNames))
        root.put("activeSet", activeSet)
        root.put("fadeMs", fadeMs.toDouble())
        val all = JSONObject()
        setNames.forEach { name ->
            val arr = JSONArray()
            (setPads[name] ?: defaultPads()).forEach { pad ->
                arr.put(JSONObject().put("name", pad.name).put("uri", pad.uri))
            }
            all.put(name, arr)
        }
        root.put("sets", all)
        prefs.edit().putString("data", root.toString()).apply()
    }

    DisposableEffect(Unit) {
        onDispose {
            fadeJobs.values.forEach { it.cancel() }
            players.values.forEach { it.release() }
            players.clear()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFFDB65E8),
        background = Color(0xFF171020),
        surface = Color(0xFF251B32)
    )) {
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF582078), Color(0xFF21142E), Color(0xFF100D17)))
        )) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("SOUND PAD 9", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("Encuentra el sonido que andas buscando", color = Color(0xFFDCCBE8), fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        OutlinedButton(onClick = { menuExpanded = true }) {
                            Text(activeSet, color = Color.White, maxLines = 1)
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            setNames.forEach { name ->
                                DropdownMenuItem(text = { Text(name) }, onClick = {
                                    activeSet = name
                                    menuExpanded = false
                                })
                            }
                        }
                    }
                    OutlinedButton(onClick = {
                        val newName = "Set ${setNames.size + 1}"
                        setNames = setNames + newName
                        setPads = setPads + (newName to defaultPads())
                        activeSet = newName
                    }) { Text("+ Set", color = Color.White) }
                    IconButton(onClick = { players.keys.toList().forEach { stopPad(it) } }) {
                        Icon(Icons.Default.Stop, "Detener todos", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(12.dp))
                for (row in 0..2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (col in 0..2) {
                            val index = row * 3 + col
                            val pad = pads[index]
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Button(
                                    onClick = {
                                        if (playing[index] == true) stopPad(index) else playPad(index)
                                    },
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = padColors[index], contentColor = Color.White),
                                    contentPadding = PaddingValues(3.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            if (playing[index] == true) Icons.Default.Stop
                                            else if (pad.uri.isNotBlank()) Icons.Default.PlayArrow
                                            else Icons.Default.MusicNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Text(pad.name, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                    }
                                }
                                TextButton(onClick = {
                                    selectedPad = index
                                    linkText = ""
                                    editDialog = true
                                }) {
                                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text("Editar", color = Color.White, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                }
                Spacer(Modifier.weight(1f))
                Text("Fundido de salida: ${fadeMs.toInt()} ms", color = Color.White, fontSize = 13.sp)
                Slider(value = fadeMs, onValueChange = { fadeMs = it }, valueRange = 200f..5000f)
                Text("Los sets guardan sus propios nueve sonidos", color = Color(0xFFBDAEC9), fontSize = 11.sp)
            }
        }
    }

    if (editDialog) {
        AlertDialog(
            onDismissRequest = { editDialog = false },
            title = { Text("Configurar botón ${selectedPad + 1}") },
            text = {
                Column {
                    OutlinedTextField(
                        value = pads[selectedPad].name,
                        onValueChange = { updatePad(selectedPad, pads[selectedPad].copy(name = it)) },
                        label = { Text("Nombre del sonido") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Importa un archivo o pega un enlace directo de audio.", fontSize = 12.sp)
                    OutlinedTextField(
                        value = linkText,
                        onValueChange = { linkText = it },
                        label = { Text("URL de audio o YouTube") },
                        singleLine = true
                    )
                    TextButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                        Text("Elegir archivo de mi biblioteca")
                    }
                    Text("YouTube se abre en su aplicación oficial; no se extrae su audio.", fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (linkText.isNotBlank()) updatePad(selectedPad, pads[selectedPad].copy(uri = linkText.trim()))
                    editDialog = false
                    linkText = ""
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { editDialog = false; linkText = "" }) { Text("Cerrar") }
            }
        )
    }
}
