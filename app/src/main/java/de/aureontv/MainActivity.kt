package de.aureontv

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URL
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import android.view.KeyEvent

private val Night = Color(0xFF080B12)
private val Panel = Color(0xFF111827)
private val Lime = Color(0xFFB8F36B)
private val Muted = Color(0xFF8C96A8)

data class Channel(val name: String, val url: String, val group: String, val logo: String = "", val tvgId: String = "")
data class TvProgram(val channelId: String, val title: String, val description: String, val start: Long, val stop: Long)

fun getCurrentAndNext(ch: Channel, programs: List<TvProgram>, now: Long = System.currentTimeMillis()): Pair<TvProgram?, TvProgram?> {
    val current = programs.filter { it.channelId == ch.tvgId && it.start <= now && it.stop > now }.firstOrNull()
    val next = programs.filter { it.channelId == ch.tvgId && it.start > now }.minByOrNull { it.start }
    return current to next
}

class MainActivity : ComponentActivity() {
    private var importCallback: ((String) -> Unit)? = null
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> importCallback?.invoke(r.readText()) } }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AureonApp { callback -> importCallback = callback; openFile.launch(arrayOf("*/*")) } }
    }
}

@Composable
fun AureonApp(onPickFile: (((String) -> Unit) -> Unit)) {
    val context = LocalContext.current
    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var selected by remember { mutableStateOf<Channel?>(null) }
    var page by remember { mutableStateOf("Start") }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Alle Sender") }
    var status by remember { mutableStateOf("Noch keine Playlist geladen") }
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var programs by remember { mutableStateOf<List<TvProgram>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val favorites = remember { mutableStateListOf<String>() }
    val groups = channels.map { it.group }.distinct().sorted()
    val liveChannels = channels.filter { !it.group.contains("movie", true) && !it.group.contains("film", true) && !it.group.contains("series", true) && !it.group.contains("serie", true) }
    val movies = channels.filter { it.group.contains("movie", true) || it.group.contains("film", true) }
    val series = channels.filter { it.group.contains("series", true) || it.group.contains("serie", true) }
    val shown = channels.filter {
        (category == "Alle Sender" || it.group == category || (category == "Favoriten" && favorites.contains(it.url))) &&
        (query.isBlank() || it.name.contains(query, true) || it.group.contains(query, true))
    }
    val player = remember { 
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    // Error handling placeholder
                }
            })
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }

    MaterialTheme(colorScheme = darkColorScheme(primary = Lime, background = Night, surface = Panel, onBackground = Color.White, onSurface = Color.White)) {
        Row(Modifier.fillMaxSize().background(Night)) {
            Column(Modifier.width(220.dp).fillMaxHeight().background(Color(0xFF0D1320)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("AUREON", color = Lime, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text("TV EXPERIENCE", color = Muted, fontSize = 10.sp, letterSpacing = 3.sp)
                Spacer(Modifier.height(12.dp))
                listOf("Start", "Live TV", "Filme", "Serien", "Favoriten", "EPG", "Einstellungen").forEach { item ->
                    val active = page == item
                    Text(item, color = if (active) Night else Color.White, modifier = Modifier.fillMaxWidth().background(if (active) Lime else Color.Transparent, RoundedCornerShape(8.dp)).padding(12.dp).clickable { page = item }.focusable())
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                when (page) {
                    "Start" -> StartScreen(liveChannels, movies, series, programs) { selected = it; page = "Player" }
                    "Live TV" -> ChannelList(shown, groups, query, category, favorites, programs, { query = it }, { category = it }, { fav -> if (favorites.contains(fav)) favorites.remove(fav) else favorites.add(fav) }) { selected = it; page = "Player" }
                    "Filme" -> ChannelList(movies, emptyList(), query, "Alle", favorites, programs, { query = it }, {}, { fav -> if (favorites.contains(fav)) favorites.remove(fav) else favorites.add(fav) }) { selected = it; page = "Player" }
                    "Serien" -> ChannelList(series, emptyList(), query, "Alle", favorites, programs, { query = it }, {}, { fav -> if (favorites.contains(fav)) favorites.remove(fav) else favorites.add(fav) }) { selected = it; page = "Player" }
                    "Favoriten" -> ChannelList(channels.filter { favorites.contains(it.url) }, emptyList(), "", "Favoriten", favorites, programs, {}, {}, {}) { selected = it; page = "Player" }
                    "EPG" -> EpgScreen(programs, channels)
                    "Einstellungen" -> SettingsScreen(server, username, password, epgUrl, status, busy, onPickFile, { server = it }, { username = it }, { password = it }, { epgUrl = it }, { 
                        scope.launch { 
                            busy = true
                            status = "Lade Playlist..."
                            try {
                                val url = "$server/player_api.php?username=$username&password=$password&action=get_live_streams"
                                val json = withContext(Dispatchers.IO) { URL(url).readText() }
                                val arr = JSONArray(json)
                                channels = (0 until arr.length()).map { i ->
                                    val o = arr.getJSONObject(i)
                                    Channel(o.optString("name"), "$server/live/$username/$password/${o.optString("stream_id")}.m3u8", o.optString("category_name", "Live"), o.optString("stream_icon"), o.optString("epg_channel_id"))
                                }
                                status = "${channels.size} Sender geladen"
                            } catch (e: Exception) { status = "Fehler: ${e.message}" }
                            busy = false
                        }
                    }, { text ->
                        channels = text.lines().mapNotNull { line ->
                            if (line.startsWith("#EXTINF")) null else if (line.startsWith("http")) {
                                val prev = text.lines().indexOf(line) - 1
                                val info = if (prev >= 0) text.lines()[prev] else ""
                                val name = info.substringAfter(",").ifBlank { "Kanal" }
                                Channel(name, line.trim(), "M3U", "")
                            } else null
                        }
                        status = "${channels.size} aus M3U"
                    }, {
                        scope.launch {
                            busy = true
                            try {
                                val xml = withContext(Dispatchers.IO) { URL(epgUrl).readText() }
                                programs = parseXmltv(xml)
                                status = "EPG geladen: ${programs.size}"
                            } catch (e: Exception) { status = "EPG Fehler: ${e.message}" }
                            busy = false
                        }
                    })
                    "Player" -> selected?.let { PlayerScreen(it, player, programs) { page = "Live TV" } }
                }
            }
        }
    }
}

@Composable
fun StartScreen(live: List<Channel>, movies: List<Channel>, series: List<Channel>, programs: List<TvProgram>, onSelect: (Channel) -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Willkommen bei AUREON TV", color = Lime, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Wähle eine Kategorie oder lade eine Playlist", color = Muted)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(live.take(10)) { ch -> ChannelCard(ch, programs, onSelect) }
        }
        Text("Filme", color = Color.White, fontSize = 20.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(movies.take(10)) { ch -> ChannelCard(ch, programs, onSelect) }
        }
    }
}

@Composable
fun ChannelCard(ch: Channel, programs: List<TvProgram>, onSelect: (Channel) -> Unit) {
    val (current, next) = getCurrentAndNext(ch, programs)
    Column(Modifier.width(180.dp).background(Panel, RoundedCornerShape(12.dp)).clickable { onSelect(ch) }.focusable().padding(8.dp)) {
        AsyncImage(model = ch.logo.ifBlank { null }, contentDescription = null, modifier = Modifier.height(90.dp).fillMaxWidth().background(Color.DarkGray, RoundedCornerShape(8.dp)))
        Text(ch.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        Text(ch.group, color = Muted, fontSize = 10.sp)
        if (current != null) {
            Text("Jetzt: ${current.title}", color = Lime, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        if (next != null) {
            Text("Als Nächstes: ${next.title}", color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ChannelList(list: List<Channel>, groups: List<String>, query: String, category: String, favorites: List<String>, programs: List<TvProgram>, onQuery: (String) -> Unit, onCategory: (String) -> Unit, onFav: (String) -> Unit, onSelect: (Channel) -> Unit) {
    Column {
        OutlinedTextField(
            value = query, 
            onValueChange = onQuery, 
            label = { Text("Suchen") }, 
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    val digit = when (event.key.nativeKeyCode) {
                        KeyEvent.KEYCODE_0 -> "0"
                        KeyEvent.KEYCODE_1 -> "1"
                        KeyEvent.KEYCODE_2 -> "2"
                        KeyEvent.KEYCODE_3 -> "3"
                        KeyEvent.KEYCODE_4 -> "4"
                        KeyEvent.KEYCODE_5 -> "5"
                        KeyEvent.KEYCODE_6 -> "6"
                        KeyEvent.KEYCODE_7 -> "7"
                        KeyEvent.KEYCODE_8 -> "8"
                        KeyEvent.KEYCODE_9 -> "9"
                        else -> null
                    }
                    if (digit != null) {
                        onQuery(query + digit)
                        true
                    } else false
                } else false
            }, 
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Lime, cursorColor = Lime),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
        )
        if (groups.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = category == "Alle Sender", onClick = { onCategory("Alle Sender") }, label = { Text("Alle") }) }
                item { FilterChip(selected = category == "Favoriten", onClick = { onCategory("Favoriten") }, label = { Text("Favoriten") }) }
                items(groups) { g -> FilterChip(selected = category == g, onClick = { onCategory(g) }, label = { Text(g) }) }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            items(list) { ch ->
                val (current, next) = getCurrentAndNext(ch, programs)
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(12.dp).clickable { onSelect(ch) }.focusable(), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(model = ch.logo.ifBlank { null }, contentDescription = null, modifier = Modifier.size(48.dp).background(Color.DarkGray, RoundedCornerShape(6.dp)))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(ch.name, color = Color.White, fontWeight = FontWeight.Medium)
                        Text(ch.group, color = Muted, fontSize = 12.sp)
                        if (current != null) {
                            Text("Jetzt: ${current.title}", color = Lime, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (next != null) {
                            Text("Als Nächstes: ${next.title}", color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Icon(if (favorites.contains(ch.url)) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = Lime, modifier = Modifier.clickable { onFav(ch.url) }.focusable())
                }
            }
        }
    }
}

@Composable
fun PlayerScreen(ch: Channel, player: ExoPlayer, programs: List<TvProgram>, onBack: () -> Unit) {
    val (current, next) = getCurrentAndNext(ch, programs)
    LaunchedEffect(ch) {
        player.setMediaItem(MediaItem.fromUri(ch.url))
        player.prepare()
        player.playWhenReady = true
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Color(0xAA000000)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ArrowBack, null, tint = Lime, modifier = Modifier.clickable { onBack() }.padding(8.dp).focusable())
            Column(Modifier.weight(1f)) {
                Text(ch.name, color = Color.White, fontSize = 18.sp)
                if (current != null) {
                    Text("Jetzt: ${current.title}", color = Lime, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (next != null) {
                    Text("Als Nächstes: ${next.title}", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        AndroidView(factory = { ctx -> PlayerView(ctx).apply { this.player = player } }, modifier = Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
fun EpgScreen(programs: List<TvProgram>, channels: List<Channel>) {
    val now = System.currentTimeMillis()
    LazyColumn {
        items(channels.take(20)) { ch ->
            val (current, next) = getCurrentAndNext(ch, programs, now)
            Column(Modifier.fillMaxWidth().padding(8.dp).background(Panel, RoundedCornerShape(8.dp)).padding(12.dp)) {
                Text(ch.name, color = Lime, fontWeight = FontWeight.Bold)
                Text(current?.title ?: "Kein EPG", color = Color.White)
                Text(next?.let { "Nächstes: ${it.title}" } ?: "", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun SettingsScreen(server: String, username: String, password: String, epgUrl: String, status: String, busy: Boolean, onPickFile: (((String) -> Unit) -> Unit), onServer: (String) -> Unit, onUser: (String) -> Unit, onPass: (String) -> Unit, onEpg: (String) -> Unit, onLoadXtream: () -> Unit, onM3u: (String) -> Unit, onLoadEpg: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Einstellungen", color = Lime, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(server, onServer, label = { Text("Xtream Server URL") }, modifier = Modifier.fillMaxWidth().onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                val digit = when (event.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_0 -> "0"; KeyEvent.KEYCODE_1 -> "1"; KeyEvent.KEYCODE_2 -> "2"; KeyEvent.KEYCODE_3 -> "3"; KeyEvent.KEYCODE_4 -> "4"
                    KeyEvent.KEYCODE_5 -> "5"; KeyEvent.KEYCODE_6 -> "6"; KeyEvent.KEYCODE_7 -> "7"; KeyEvent.KEYCODE_8 -> "8"; KeyEvent.KEYCODE_9 -> "9"
                    else -> null
                }
                if (digit != null) { onServer(server + digit); true } else false
            } else false
        }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(username, onUser, label = { Text("Benutzername") }, modifier = Modifier.fillMaxWidth().onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                val digit = when (event.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_0 -> "0"; KeyEvent.KEYCODE_1 -> "1"; KeyEvent.KEYCODE_2 -> "2"; KeyEvent.KEYCODE_3 -> "3"; KeyEvent.KEYCODE_4 -> "4"
                    KeyEvent.KEYCODE_5 -> "5"; KeyEvent.KEYCODE_6 -> "6"; KeyEvent.KEYCODE_7 -> "7"; KeyEvent.KEYCODE_8 -> "8"; KeyEvent.KEYCODE_9 -> "9"
                    else -> null
                }
                if (digit != null) { onUser(username + digit); true } else false
            } else false
        }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
        OutlinedTextField(password, onPass, label = { Text("Passwort") }, modifier = Modifier.fillMaxWidth().onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                val digit = when (event.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_0 -> "0"; KeyEvent.KEYCODE_1 -> "1"; KeyEvent.KEYCODE_2 -> "2"; KeyEvent.KEYCODE_3 -> "3"; KeyEvent.KEYCODE_4 -> "4"
                    KeyEvent.KEYCODE_5 -> "5"; KeyEvent.KEYCODE_6 -> "6"; KeyEvent.KEYCODE_7 -> "7"; KeyEvent.KEYCODE_8 -> "8"; KeyEvent.KEYCODE_9 -> "9"
                    else -> null
                }
                if (digit != null) { onPass(password + digit); true } else false
            } else false
        }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        Button(onClick = onLoadXtream, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Night)) { Text(if (busy) "Lade..." else "Xtream Playlist laden") }
        Button(onClick = { onPickFile { text -> onM3u(text) } }, colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Lime)) { Text("M3U Datei importieren") }
        OutlinedTextField(epgUrl, onEpg, label = { Text("XMLTV EPG URL") }, modifier = Modifier.fillMaxWidth().onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                val digit = when (event.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_0 -> "0"; KeyEvent.KEYCODE_1 -> "1"; KeyEvent.KEYCODE_2 -> "2"; KeyEvent.KEYCODE_3 -> "3"; KeyEvent.KEYCODE_4 -> "4"
                    KeyEvent.KEYCODE_5 -> "5"; KeyEvent.KEYCODE_6 -> "6"; KeyEvent.KEYCODE_7 -> "7"; KeyEvent.KEYCODE_8 -> "8"; KeyEvent.KEYCODE_9 -> "9"
                    else -> null
                }
                if (digit != null) { onEpg(epgUrl + digit); true } else false
            } else false
        }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        Button(onClick = onLoadEpg, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Night)) { Text("EPG laden") }
        Text(status, color = Muted)
    }
}

fun parseXmltv(xml: String): List<TvProgram> {
    val result = mutableListOf<TvProgram>()
    val parser = Xml.newPullParser()
    parser.setInput(StringReader(xml))
    var event = parser.eventType
    var channelId = ""
    var title = ""
    var desc = ""
    var start = 0L
    var stop = 0L
    val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
    while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name == "programme") {
            channelId = parser.getAttributeValue(null, "channel") ?: ""
            start = parser.getAttributeValue(null, "start")?.let { try { fmt.parse(it)?.time ?: 0L } catch (e: Exception) { 0L } } ?: 0L
            stop = parser.getAttributeValue(null, "stop")?.let { try { fmt.parse(it)?.time ?: 0L } catch (e: Exception) { 0L } } ?: 0L
        } else if (event == XmlPullParser.START_TAG && parser.name == "title") {
            title = parser.nextText()
        } else if (event == XmlPullParser.START_TAG && parser.name == "desc") {
            desc = parser.nextText()
        } else if (event == XmlPullParser.END_TAG && parser.name == "programme") {
            result.add(TvProgram(channelId, title, desc, start, stop))
            title = ""; desc = ""
        }
        event = parser.next()
    }
    return result
}
