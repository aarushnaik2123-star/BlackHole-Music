package com.blackhole.music

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay

private data class Track(val id: Long, val title: String, val artist: String, val uri: Uri)

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController by mutableStateOf<MediaController?>(null)
    private var tracks by mutableStateOf<List<Track>>(emptyList())
    private var permissionGranted by mutableStateOf(false)
    private var selectedTrack by mutableStateOf<Track?>(null)
    private var playing by mutableStateOf(false)
    private var position by mutableStateOf(0L)
    private var duration by mutableStateOf(0L)
    private var showPlayer by mutableStateOf(false)

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.toLongOrNull()
            selectedTrack = tracks.firstOrNull { it.id == id }
            updateDuration()
        }
        override fun onPlaybackStateChanged(playbackState: Int) { updateDuration() }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) loadTracks()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            mediaController = runCatching { controllerFuture?.get() }.getOrNull()
            mediaController?.addListener(playerListener)
        }, ContextCompat.getMainExecutor(this))

        val permission = audioPermission()
        permissionGranted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        if (permissionGranted) loadTracks()

        setContent {
            BlackholeTheme {
                LaunchedEffect(mediaController, playing) {
                    while (true) {
                        mediaController?.let { player ->
                            position = player.currentPosition.coerceAtLeast(0L)
                            duration = player.duration.takeIf { it > 0L } ?: 0L
                        }
                        delay(500)
                    }
                }
                MusicHome(
                    tracks = tracks,
                    selected = selectedTrack,
                    hasPermission = permissionGranted,
                    playing = playing,
                    position = position,
                    duration = duration,
                    showPlayer = showPlayer,
                    onRequestPermission = { permissionLauncher.launch(audioPermission()) },
                    onPlay = { track -> playTrack(track) },
                    onToggle = { togglePlayback() },
                    onNext = { mediaController?.seekToNextMediaItem() },
                    onPrevious = { mediaController?.seekToPreviousMediaItem() },
                    onSeek = { fraction ->
                        val d = mediaController?.duration ?: 0L
                        if (d > 0) mediaController?.seekTo((d * fraction).toLong())
                    },
                    onOpenPlayer = { showPlayer = true },
                    onClosePlayer = { showPlayer = false }
                )
            }
        }
    }

    private fun playTrack(track: Track) {
        val player = mediaController ?: return
        val list = tracks.map { t ->
            MediaItem.Builder().setUri(t.uri).setMediaId(t.id.toString())
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(t.title).setArtist(t.artist).build()
                ).build()
        }
        val index = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        selectedTrack = track
        player.setMediaItems(list, index, 0L)
        player.prepare()
        player.play()
        showPlayer = true
    }

    private fun togglePlayback() {
        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    private fun updateDuration() {
        val player = mediaController ?: return
        duration = player.duration.takeIf { it > 0L } ?: 0L
        position = player.currentPosition.coerceAtLeast(0L)
    }

    private fun audioPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun loadTracks() {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        val result = mutableListOf<Track>()
        contentResolver.query(
            collection, projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                result += Track(
                    id,
                    cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown track",
                    cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist",
                    ContentUris.withAppendedId(collection, id)
                )
            }
        }
        tracks = result
    }

    override fun onDestroy() {
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
        super.onDestroy()
    }
}

@Composable
private fun BlackholeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Color(0xFF070A12),
            surface = Color(0xFF111827),
            primary = Color(0xFFB6A4FF),
            secondary = Color(0xFF78DCE8)
        ),
        content = content
    )
}

@Composable
private fun MusicHome(
    tracks: List<Track>,
    selected: Track?,
    hasPermission: Boolean,
    playing: Boolean,
    position: Long,
    duration: Long,
    showPlayer: Boolean,
    onRequestPermission: () -> Unit,
    onPlay: (Track) -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onOpenPlayer: () -> Unit,
    onClosePlayer: () -> Unit
) {
    val bg = Brush.linearGradient(listOf(Color(0xFF11172B), Color(0xFF070A12), Color(0xFF17102B)))
    Box(Modifier.fillMaxSize().background(bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("BLACKHOLE", color = Color.White, fontSize = 12.sp, letterSpacing = 4.sp)
                    Text("Music", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
                Surface(color = Color(0x3378DCE8), shape = CircleShape) {
                    Icon(Icons.Default.GraphicEq, null, tint = Color(0xFF9BE7F0), modifier = Modifier.padding(13.dp))
                }
            }
            Spacer(Modifier.height(22.dp))
            Surface(color = Color(0x441D2740), shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("YOUR SOUND. YOUR UNIVERSE.", color = Color(0xFF9BE7F0), fontSize = 10.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Music without\nboundaries.", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 33.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Your offline collection, ready to play.", color = Color(0xFFB8C0D4), fontSize = 13.sp)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your library", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${tracks.size} TRACKS", color = Color(0xFF9AA6C0), fontSize = 10.sp, letterSpacing = 1.sp)
            }
            if (!hasPermission) {
                Surface(color = Color(0x331D2740), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("Allow access to your audio library.", color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onRequestPermission) { Text("Allow music access") }
                    }
                }
            } else if (tracks.isEmpty()) {
                Text("No local music found yet.", color = Color(0xFF9AA6C0), modifier = Modifier.padding(vertical = 20.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 190.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tracks, key = { it.id }) { track ->
                        Row(
                            Modifier.fillMaxWidth().background(Color(0x551C2740), RoundedCornerShape(17.dp))
                                .clickable { onPlay(track) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = Color(0x4478DCE8), shape = RoundedCornerShape(13.dp)) {
                                Icon(Icons.Default.Album, null, tint = Color(0xFF9BE7F0), modifier = Modifier.padding(13.dp).size(26.dp))
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(track.artist, color = Color(0xFF9AA6C0), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Default.PlayArrow, null, tint = Color.White)
                        }
                    }
                }
            }
        }

        if (selected != null) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = 14.dp).padding(bottom = 82.dp)
                    .background(Color(0xF2222D48), RoundedCornerShape(20.dp))
                    .clickable { onOpenPlayer() }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.GraphicEq, null, tint = Color(0xFF9BE7F0), modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(selected.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(selected.artist, color = Color(0xFF9AA6C0), fontSize = 12.sp)
                }
                IconButton(onClick = onToggle) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White)
                }
                IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, null, tint = Color.White) }
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(start = 34.dp, end = 34.dp, bottom = 12.dp)
                .fillMaxWidth().height(66.dp),
            color = Color(0xCC171B2D),
            shape = RoundedCornerShape(34.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x557F79C8)),
            shadowElevation = 18.dp
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 13.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                DockItem(Icons.Default.Home, "Home", true)
                DockItem(Icons.Default.Search, "Search", false)
                DockItem(Icons.Default.LibraryMusic, "Library", false)
            }
        }

        if (showPlayer && selected != null) {
            NowPlaying(
                track = selected, playing = playing, position = position, duration = duration,
                onClose = onClosePlayer, onToggle = onToggle, onNext = onNext,
                onPrevious = onPrevious, onSeek = onSeek
            )
        }
    }
}

@Composable
private fun DockItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean) {
    Column(Modifier.width(76.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Surface(color = if (selected) Color(0x443F2A80) else Color.Transparent,
            shape = RoundedCornerShape(18.dp)) {
            Icon(icon, contentDescription = label,
                tint = if (selected) Color(0xFFD6C5FF) else Color(0xFF9AA6C0),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp).size(23.dp))
        }
        Text(label, color = if (selected) Color.White else Color(0xFF9AA6C0),
            fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun NowPlaying(
    track: Track, playing: Boolean, position: Long, duration: Long,
    onClose: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit,
    onPrevious: () -> Unit, onSeek: (Float) -> Unit
) {
    var slider by remember(position, duration) { mutableFloatStateOf(if (duration > 0) position.toFloat() / duration else 0f) }
    Column(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF18213A), Color(0xFF080B15), Color(0xFF211735))))
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, "Close player", tint = Color.White) }
            Text("NOW PLAYING", color = Color(0xFF9BE7F0), letterSpacing = 3.sp, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Icon(Icons.Default.MoreHoriz, null, tint = Color.White)
        }
        Spacer(Modifier.weight(1f))
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(34.dp),
            color = Color(0x553B4568)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.GraphicEq, null, tint = Color(0xFF9BE7F0), modifier = Modifier.size(112.dp))
            }
        }
        Spacer(Modifier.height(38.dp))
        Text(track.title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(7.dp))
        Text(track.artist, color = Color(0xFFABB5CC), fontSize = 15.sp)
        Spacer(Modifier.height(30.dp))
        Slider(
            value = slider.coerceIn(0f, 1f),
            onValueChange = { slider = it },
            onValueChangeFinished = { onSeek(slider) },
            enabled = duration > 0
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), color = Color(0xFF9AA6C0), fontSize = 11.sp)
            Text(formatTime(duration), color = Color(0xFF9AA6C0), fontSize = 11.sp)
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Surface(shape = CircleShape, color = Color(0xFF9BE7F0)) {
                IconButton(onClick = onToggle, modifier = Modifier.size(68.dp)) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", tint = Color(0xFF101827), modifier = Modifier.size(36.dp))
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Text("PLAYING FROM YOUR LIBRARY", color = Color(0xFF7F8AA5), fontSize = 10.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(24.dp))
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}
