package com.blackhole.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(onPlay: (OnlineTrack) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<OnlineTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun search() {
        val term = query.trim()
        if (term.isEmpty() || loading) return
        scope.launch {
            loading = true
            error = null
            try {
                results = OnlineCatalog.searchAudius(term)
            } catch (exception: Exception) {
                error = exception.message ?: "Couldn't reach Audius. Check your connection."
            } finally {
                loading = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0A0C18), Color(0xFF19172E), Color(0xFF090D18))))
            .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 105.dp)
    ) {
        Text("EXPLORE THE UNIVERSE", color = Color(0xFF8FE5F0), fontSize = 10.sp, letterSpacing = 3.sp)
        Text("Search music", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xCC41415F), Color(0xBB202B43))), RoundedCornerShape(26.dp))
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Search, null, tint = Color(0xFFB8B1D8))
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Artists, tracks, moods…", color = Color(0xFF8D91A9)) },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
            IconButton(onClick = ::search, enabled = query.isNotBlank() && !loading) {
                Icon(Icons.Default.ArrowForward, "Search", tint = Color(0xFFD9C9FF))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("OPEN CATALOGUE · AUDIUS", color = Color(0xFF9AA6C0), fontSize = 10.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(12.dp))
        when {
            loading -> CircularProgressIndicator(color = Color(0xFFB6A4FF))
            error != null -> Text(error.orEmpty(), color = Color(0xFFFFA6B2), fontSize = 13.sp)
            results.isEmpty() -> Text(
                "Search the open music catalogue to find your next track.",
                color = Color(0xFF9AA6C0), fontSize = 14.sp
            )
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(results, key = { it.id }) { track ->
                    Row(
                        Modifier.fillMaxWidth()
                             .background(Brush.linearGradient(listOf(Color(0x77434A6A), Color(0x55212D45))), RoundedCornerShape(20.dp))
                            .clickable { onPlay(track) }.padding(13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(color = Color(0x443F2A80), shape = RoundedCornerShape(13.dp)) {
                            Icon(
                                Icons.Default.GraphicEq, null, tint = Color(0xFF9BE7F0),
                                modifier = Modifier.padding(14.dp).size(24.dp)
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(
                                track.title, color = Color.White, fontWeight = FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${track.artist} · Audius", color = Color(0xFF9AA6C0),
                                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Default.PlayCircle, null, tint = Color(0xFFD6C5FF), modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}
