package com.example.kameratv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App() } }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var cams by remember { mutableStateOf(CameraStore.load(ctx)) }
    var fullId by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<Camera?>(null) }
    var adding by remember { mutableStateOf(false) }

    fun persist(list: List<Camera>) { cams = list; CameraStore.save(ctx, list) }

    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        val full = cams.find { it.id == fullId }
        if (full != null) {
            FullScreen(cams, full, active = editing == null && !adding,
                onChange = { fullId = it.id }, onEdit = { editing = full }, onBack = { fullId = null })
        } else {
            Grid(cams, onOpen = { fullId = it.id }, onEdit = { editing = it }, onAdd = { adding = true })
        }
    }

    if (adding) {
        EditDialog(null, onSave = { persist(cams + it); adding = false }, onDelete = null, onDismiss = { adding = false })
    }
    editing?.let { e ->
        EditDialog(
            e,
            onSave = { n -> persist(cams.map { if (it.id == e.id) n else it }); editing = null },
            onDelete = { persist(cams.filter { it.id != e.id }); editing = null },
            onDismiss = { editing = null }
        )
    }
}

@Composable
fun Grid(cams: List<Camera>, onOpen: (Camera) -> Unit, onEdit: (Camera) -> Unit, onAdd: () -> Unit) {
    val total = cams.size + 1 // son hücre: "+ Kamera ekle"
    val cols = ceil(sqrt(total.toDouble())).toInt()
    val rows = (total + cols - 1) / cols
    Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (r in 0 until rows) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until cols) {
                    val i = r * cols + c
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (i < cams.size) Tile(cams[i], onOpen, onEdit)
                        else if (i == cams.size) AddTile(onAdd)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tile(cam: Camera, onOpen: (Camera) -> Unit, onEdit: (Camera) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize()
            .border(if (focused) 4.dp else 1.dp, if (focused) Color(0xFF4FC3F7) else Color(0xFF333333))
            .onKeyEvent {
                // Kumandada MENU tuşu = düzenle
                if (it.type == KeyEventType.KeyUp && it.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) { onEdit(cam); true } else false
            }
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = { onOpen(cam) }, onLongClick = { onEdit(cam) })
    ) {
        CameraPlayer(cam.subUrl, Modifier.fillMaxSize()) // ızgarada alt akış
        Text(
            cam.name, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun AddTile(onAdd: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize()
            .border(if (focused) 4.dp else 1.dp, if (focused) Color(0xFF4FC3F7) else Color(0xFF333333))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAdd() },
        contentAlignment = Alignment.Center
    ) { Text("+ Kamera ekle", color = Color.White) }
}

@Composable
fun FullScreen(cams: List<Camera>, current: Camera, active: Boolean, onChange: (Camera) -> Unit, onEdit: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val fr = remember { FocusRequester() }
    LaunchedEffect(active) { if (active) fr.requestFocus() }
    val idx = cams.indexOf(current)
    Box(
        Modifier.fillMaxSize()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { onChange(cams[(idx + 1) % cams.size]); true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> { onChange(cams[(idx - 1 + cams.size) % cams.size]); true }
                    // OK tuşu = bu kamerayı düzenle
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (e.nativeKeyEvent.repeatCount == 0) onEdit(); true }
                    else -> false
                }
            }
            .focusRequester(fr)
            .focusable()
    ) {
        CameraPlayer(current.mainUrl, Modifier.fillMaxSize())
        Text(
            current.name + "   (OK: düzenle  ◀ ▶: diğer kamera  Geri: çık)", color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).background(Color(0x99000000)).padding(8.dp)
        )
    }
}

@Composable
fun EditDialog(initial: Camera?, onSave: (Camera) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var main by remember { mutableStateOf(initial?.mainUrl ?: "rtsp://") }
    var sub by remember { mutableStateOf(initial?.subUrl ?: "rtsp://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Kamera ekle" else "Kamerayı düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Ad") }, singleLine = true)
                OutlinedTextField(main, { main = it }, label = { Text("Ana akış (tam ekran)") }, singleLine = true)
                OutlinedTextField(sub, { sub = it }, label = { Text("Alt akış (ızgara)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val m = main.trim()
                onSave(Camera(initial?.id ?: System.currentTimeMillis(), name.ifBlank { "Kamera" }, m, sub.trim().ifBlank { m }))
            }) { Text("Kaydet") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Sil") }
                TextButton(onClick = onDismiss) { Text("İptal") }
            }
        }
    )
}
