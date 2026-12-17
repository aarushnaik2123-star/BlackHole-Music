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
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

private data class Track(val id: Long, val title: String, val artist: String, val uri: Uri)

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController by mutableStateOf<MediaController?>(null)
    private var tracks by mutableStateOf<List<Track>>(emptyList())
    private var permissionGranted by mutableStateOf(false)
    private var selectedTrack by mutableStateOf<Track?>(null)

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
        }, ContextCompat.getMainExecutor(this))

        val permission = audioPermission()
        permissionGranted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        if (permissionGranted) loadTracks()

        setContent {
            BlackholeTheme {
                MusicHome(
                    tracks = tracks,
                    selected = selectedTrack,
                    hasPermission = permissionGranted,
                    onRequestPermission = { permissionLauncher.launch(audioPermission()) },
                    onPlay = { track ->
                        selectedTrack = track
                        mediaController?.let { player ->
                            player.setMediaItem(MediaItem.Builder().setUri(track.uri)
                                .setMediaId(track.id.toString())
                                .setMediaMetadata(
                                    androidx.media3.common.MediaMetadata.Builder()
                                        .setTitle(track.title).setArtist(track.artist).build()
                                ).build())
                            player.prepare()
                            player.play()
                        }
                    },
                    onToggle = {
                        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
                    }
                )
            }
        }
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
                    cursor.getString(titleCol) ?: "Unknown track",
                    cursor.getString(artistCol) ?: "Unknown artist",
                    ContentUris.withAppendedId(collection, id)
                )
            }
        }
        tracks = result
    }

    override fun onDestroy() {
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
    onRequestPermission: () -> Unit,
    onPlay: (Track) -> Unit,
    onToggle: () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF11172B), Color(0xFF070A12), Color(0xFF17102B)))
        )
    ) {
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
                color = Color(0x441D2740),
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("YOUR SOUND. YOUR UNIVERSE.", color = Color(0xFF9BE7F0), fontSize = 10.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Find your\nfrequency.", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 33.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("A lightweight home for your music.", color = Color(0xFFB8C0D4), fontSize = 13.sp)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your library", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${tracks.size} TRACKS", color = Color(0xFF9AA6C0), fontSize = 10.sp, letterSpacing = 1.sp)
            }
            if (!hasPermission) {
                Surface(color = Color(0x331D2740), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("Let Blackhole find your audio files.", color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onRequestPermission) { Text("Allow music access") }
                    }
                }
            } else if (tracks.isEmpty()) {
                Text("No local music found yet.", color = Color(0xFF9AA6C0), modifier = Modifier.padding(vertical = 20.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tracks, key = { it.id }) { track ->
                        Row(
                            Modifier.fillMaxWidth().background(Color(0x331C2740), RoundedCornerShape(16.dp))
                                .clickable { onPlay(track) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = Color(0x4478DCE8), shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Default.MusicNote, null, tint = Color(0xFF9BE7F0), modifier = Modifier.padding(12.dp))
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
                    .padding(14.dp).background(Color(0xEE202A42), RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(selected.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(selected.artist, color = Color(0xFF9AA6C0), fontSize = 12.sp)
                }
                IconButton(onClick = onToggle) {
                    Icon(Icons.Default.PlayArrow, null, tint = Color.White)
                }
            }
        }
    }
}
