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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class Pad(val name: String, val uri: String = "")
private val palette = listOf(Color(0xFFE94BCB), Color(0xFFB84DEB), Color(0xFF22C55E), Color(0xFF16A765), Color(0xFF38BDF8), Color(0xFFF4B942), Color(0xFFFF8A24), Color(0xFFDB4FCB), Color(0xFFEF579A))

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
    var setNames by remember { mutableStateOf(listOf("Principal")) }
    var activeSet by remember { mutableIntStateOf(0) }
    var pads by remember { mutableStateOf(List(9) { Pad("Sonido ${it + 1}") }) }
    var fadeMs by remember { mutableFloatStateOf(1200f) }
    var linkDialog by remember { mutableStateOf(false) }
    var linkText by remember { mutableStateOf("") }
    var selectedPad by remember { mutableIntStateOf(0) }
    val players = remember { mutableMapOf<Int, ExoPlayer>() }
    val playing = remember { mutableStateMapOf<Int, Boolean>() }

    fun save() {
        val root = JSONObject()
        root.put("sets", JSONArray(setNames))
        root.put("active", activeSet)
        root.put("pads", JSONArray().apply { pads.forEach { put(JSONObject().put("name", it.name).put("uri", it.uri)) } })
        prefs.edit().putString("data", root.toString()).apply()
    }
    LaunchedEffect(Unit) {
        runCatching {
            val root = JSONObject(prefs.getString("data", "{}")!!)
            val names = root.optJSONArray("sets")
            if (names != null && names.length() > 0) setNames = List(names.length()) { names.getString(it) }
            activeSet = root.optInt("active", 0).coerceIn(0, setNames.lastIndex)
            val arr = root.optJSONArray("pads")
            if (arr != null) pads = List(9) { i -> if (i < arr.length()) arr.getJSONObject(i).let { Pad(it.optString("name", "Sonido ${i+1}"), it.optString("uri")) } else Pad("Sonido ${i+1}") }
        }
    }
    fun stopPad(index: Int) {
        val player = players[index] ?: return
        scope.launch {
            val steps = 20
            val start = player.volume
            repeat(steps) { step ->
                player.volume = start * (1f - (step + 1f) / steps)
                delay((fadeMs.toLong() / steps).coerceAtLeast(1))
            }
            player.stop()
            player.release()
            players.remove(index)
            playing[index] = false
        }
    }
    fun playPad(index: Int) {
        val source = pads[index].uri
        if (source.isBlank()) return
        if (source.contains("youtube.com") || source.contains("youtu.be")) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source))
            context.startActivity(intent)
            return
        }
        players[index]?.release()
        val player = ExoPlayer.Builder(context).build()
        players[index] = player
        player.setMediaItem(MediaItem.fromUri(Uri.parse(source)))
        player.prepare()
        player.playWhenReady = true
        playing[index] = true
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == androidx.media3.common.Player.STATE_ENDED) {
                    player.release(); players.remove(index); playing[index] = false
                }
            }
        })
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            pads = pads.toMutableList().also { list -> list[selectedPad] = Pad(list[selectedPad].name, it.toString()) }
            save()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFDB65E8), background = Color(0xFF171020), surface = Color(0xFF251B32))) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF582078), Color(0xFF21142E), Color(0xFF100D17))))) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SOUND PAD 9", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("Encuentra el sonido que andas buscando", color = Color(0xFFDCCBE8), fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { expanded = true }) { Text(setNames.getOrElse(activeSet) { "Principal" }, color = Color.White) }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            setNames.forEachIndexed { i, name -> DropdownMenuItem(text = { Text(name) }, onClick = { activeSet = i; expanded = false; save() }) }
                        }
                    }
                    OutlinedButton(onClick = { setNames = setNames + "Set ${setNames.size + 1}"; activeSet = setNames.lastIndex; pads = List(9) { Pad("Sonido ${it + 1}") }; save() }) { Text("+ Set", color = Color.White) }
                    IconButton(onClick = { players.keys.toList().forEach { stopPad(it) } }) { Icon(Icons.Default.Stop, "Detener todos", tint = Color.White) }
                }
                Spacer(Modifier.height(16.dp))
                for (row in 0..2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (col in 0..2) {
                            val i = row * 3 + col
                            val pad = pads[i]
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Button(onClick = { if (playing[i] == true) stopPad(i) else playPad(i) }, modifier = Modifier.fillMaxWidth().aspectRatio(1f), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = palette[i], contentColor = Color.White), contentPadding = PaddingValues(4.dp)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(if (playing[i] == true) Icons.Default.Stop else if (pad.uri.isNotBlank()) Icons.Default.PlayArrow else Icons.Default.MusicNote, null, modifier = Modifier.size(28.dp))
                                        Text(pad.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                    }
                                }
                                TextButton(onClick = { selectedPad = i; linkDialog = true }) { Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(14.dp)); Text("Añadir", color = Color.White, fontSize = 10.sp) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.weight(1f))
                Text("Fundido de salida: ${fadeMs.toInt()} ms", color = Color.White, fontSize = 13.sp)
                Slider(value = fadeMs, onValueChange = { fadeMs = it }, valueRange = 200f..5000f)
                Text("Mantén tus efectos organizados en sets", color = Color(0xFFBDAEC9), fontSize = 11.sp)
            }
        }
    }
    if (linkDialog) {
        AlertDialog(onDismissRequest = { linkDialog = false }, title = { Text("Configurar botón ${selectedPad + 1}") }, text = {
            Column {
                OutlinedTextField(value = pads[selectedPad].name, onValueChange = { value -> pads = pads.toMutableList().also { it[selectedPad] = it[selectedPad].copy(name = value) } }, label = { Text("Nombre del sonido") })
                Spacer(Modifier.height(8.dp))
                Text("Importa un archivo de audio o agrega un enlace de YouTube.", fontSize = 12.sp)
                OutlinedTextField(value = linkText, onValueChange = { linkText = it }, label = { Text("URL de YouTube o audio directo") })
                TextButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Elegir archivo de mi biblioteca") }
            }
        }, confirmButton = { TextButton(onClick = { if (linkText.isNotBlank()) pads = pads.toMutableList().also { it[selectedPad] = it[selectedPad].copy(uri = linkText.trim()) }; save(); linkText = ""; linkDialog = false }) { Text("Guardar") } }, dismissButton = { TextButton(onClick = { linkDialog = false }) { Text("Cancelar") } })
    }
}
