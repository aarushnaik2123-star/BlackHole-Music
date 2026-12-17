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
import androidx.compose.ui.draw.shadow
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

data class Track(val id: Long, val title: String, val artist: String, val uri: Uri, val source: String = "Device")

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
    private var appVisible by mutableStateOf(true)

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.toLongOrNull()
            selectedTrack = tracks.firstOrNull { it.id == id } ?: selectedTrack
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
                LaunchedEffect(mediaController, playing, appVisible) {
                    while (appVisible) {
                        mediaController?.let { player ->
                            position = player.currentPosition.coerceAtLeast(0L)
                            duration = player.duration.takeIf { it > 0L } ?: 0L
                        }
                        delay(500)
                    }
                }
                BlackholeApp(
                    tracks = tracks, selected = selectedTrack, hasPermission = permissionGranted,
                    playing = playing, position = position, duration = duration, showPlayer = showPlayer,
                    appVisible = appVisible,
                    onRequestPermission = { permissionLauncher.launch(audioPermission()) },
                    onPlay = { track -> playTrack(track) }, onToggle = { togglePlayback() },
                    onNext = { mediaController?.seekToNextMediaItem() },
                    onPrevious = { mediaController?.seekToPreviousMediaItem() },
                    onSeek = { fraction -> val d = mediaController?.duration ?: 0L; if (d > 0) mediaController?.seekTo((d * fraction).toLong()) },
                    onOpenPlayer = { showPlayer = true }, onClosePlayer = { showPlayer = false }
                )
            }
        }
    }

    private fun playTrack(track: Track) {
        val player = mediaController ?: return
        if (track.source == "Audius") {
            selectedTrack = track
            player.setMediaItem(
                MediaItem.Builder().setUri(track.uri).setMediaId(track.id.toString())
                    .setMediaMetadata(
                        androidx.media3.common.MediaMetadata.Builder()
                            .setTitle(track.title).setArtist(track.artist).build()
                    ).build()
            )
            player.prepare()
            player.play()
            showPlayer = true
            return
        }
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

    override fun onStart() {
        super.onStart()
        appVisible = true
    }

    override fun onStop() {
        appVisible = false
        super.onStop()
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
    var selectedTab by remember { mutableIntStateOf(0) }
    val bg = Brush.linearGradient(listOf(Color(0xFF080A14), Color(0xFF17172F), Color(0xFF090D1A)))
    Box(Modifier.fillMaxSize().background(bg)) {
        if (selectedTab == 1) {
            SearchScreen { online ->
                onPlay(Track(
                    id = -kotlin.math.abs(online.id.hashCode().toLong()) - 1L,
                    title = online.title,
                    artist = online.artist,
                    uri = Uri.parse(online.streamUrl),
                    source = "Audius"
                ))
            }
        } else {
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
            Surface(
                color = Color(0x552C3150),
                shape = RoundedCornerShape(30.dp),
                modifier = Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(30.dp)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x55E4DCFF))
            ) {
                Column(
                    Modifier.background(Brush.linearGradient(listOf(Color(0x553F4770), Color(0x2219A9C0), Color(0x331C173D))))
                        .padding(22.dp)
                ) {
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
                            Modifier.fillMaxWidth()
                                .background(Brush.linearGradient(listOf(Color(0x66343B5D), Color(0x33222D48))), RoundedCornerShape(20.dp))
                                .clickable { onPlay(track) }.padding(13.dp),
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

        }
        if (selected != null) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = 14.dp).padding(bottom = 82.dp)
                     .background(Brush.linearGradient(listOf(Color(0xEE454568), Color(0xE91C2942))), RoundedCornerShape(23.dp))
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
                .padding(start = 42.dp, end = 42.dp, bottom = 10.dp)
                .fillMaxWidth().height(68.dp),
            color = Color(0xAA25263B),
            shape = RoundedCornerShape(40.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x88E5DFFF)),
            shadowElevation = 28.dp
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockItem(Icons.Default.Home, "Home", selectedTab == 0) { selectedTab = 0 }
                DockItem(Icons.Default.Search, "Search", selectedTab == 1) { selectedTab = 1 }
                DockItem(Icons.Default.LibraryMusic, "Library", selectedTab == 2) { selectedTab = 2 }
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
private fun DockItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 76.dp, height = 52.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                Modifier.size(48.dp).background(
                    Brush.radialGradient(
                        listOf(Color(0x995F36FF), Color(0x335F36FF), Color.Transparent)
                    ),
                    CircleShape
                )
            )
        }
        Icon(
            icon,
            contentDescription = label,
            tint = if (selected) Color(0xFFE8DDFF) else Color(0xFFB9B5CC),
            modifier = Modifier.size(if (selected) 29.dp else 27.dp)
        )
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
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF252747), Color(0xFF080B15), Color(0xFF24183C))))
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
            color = Color(0x664C5478),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x55E9E3FF))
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
