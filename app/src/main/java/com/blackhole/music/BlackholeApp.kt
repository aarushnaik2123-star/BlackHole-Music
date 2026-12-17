package com.blackhole.music

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.min

private val CosmicText = Color(0xFFEEE9FA)
private val CosmicMuted = Color(0xFFB9AECF)
private val CosmicPurple = Color(0xFFC6A8FF)

@Composable
fun BlackholeApp(
    tracks: List<Track>, selected: Track?, hasPermission: Boolean, playing: Boolean,
    position: Long, duration: Long, showPlayer: Boolean, appVisible: Boolean, onRequestPermission: () -> Unit,
    onPlay: (Track) -> Unit, onToggle: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit,
    onSeek: (Float) -> Unit, onOpenPlayer: () -> Unit, onClosePlayer: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(Color(0xFF080510))) {
        if (!showPlayer) {
            BlackHoleWallpaper(Modifier.fillMaxSize(), animate = appVisible)
        }
        when(tab) {
            0 -> HomeFeed(tracks, onPlay)
            1 -> LibraryFeed(tracks,hasPermission,onRequestPermission,onPlay)
            2 -> SearchScreen { t -> onPlay(Track(-kotlin.math.abs(t.id.hashCode().toLong())-1L,t.title,t.artist,android.net.Uri.parse(t.streamUrl),"Audius")) }
            3 -> SimplePage("Settings","Adaptive audio · Purple cosmic theme · Private listening",Icons.Default.Settings)
            else -> SimplePage("You","Your private music space",Icons.Default.Person)
        }
        if(selected!=null && !showPlayer) MiniPlayer(selected,playing,onOpenPlayer,onToggle,onNext,Modifier.align(Alignment.BottomCenter).padding(start=14.dp,end=14.dp,bottom=91.dp))
        GlassDock(tab,{tab=it},Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal=14.dp,vertical=9.dp))
        if(showPlayer && selected!=null) FullPlayer(selected,playing,position,duration,onClosePlayer,onToggle,onNext,onPrevious,onSeek,appVisible)
    }
}

@Composable
private fun BlackHoleWallpaper(modifier: Modifier=Modifier, animate: Boolean = true) {
    val rotation = if (animate) {
        val transition = rememberInfiniteTransition(label="black-hole")
        transition.animateFloat(0f,360f,infiniteRepeatable(tween(52000,easing=LinearEasing)),label="orbit").value
    } else 0f
    val breathe = if (animate) {
        val transition = rememberInfiniteTransition(label="black-hole-breathe")
        transition.animateFloat(.97f,1.03f,infiniteRepeatable(tween(6000,easing=LinearEasing),RepeatMode.Reverse),label="breathe").value
    } else 1f
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF080510),Color(0xFF160B28),Color(0xFF06040C))))
        for(i in 0 until 70) {
            val x=((i*137+19)%997)/997f*size.width
            val y=((i*251+73)%991)/991f*size.height
            drawCircle(Color(0x668E78C2),if(i%9==0) 1.7f else .8f,Offset(x,y))
        }
        val c=Offset(size.width*.5f,size.height*.29f)
        val dw=min(size.width*.92f,size.height*.78f)*breathe
        val dh=dw*.34f
        drawCircle(Brush.radialGradient(listOf(Color(0x663F1B80),Color(0x22220D4B),Color.Transparent),c,dw*.75f),dw*.75f,c)
        withTransform({rotate(rotation,c)}) {
            drawOval(Brush.verticalGradient(listOf(Color.Transparent,Color(0xAA9B67E9),Color(0xFFF1C9FF),Color(0x995C36B6),Color.Transparent)),Offset(c.x-dw/2,c.y-dh/2),Size(dw,dh))
            drawOval(Color(0xFF080510),Offset(c.x-dw*.31f,c.y-dh*.31f),Size(dw*.62f,dh*.62f))
            drawArc(Color(0xFFFFDFFF),195f,145f,false,Offset(c.x-dw*.48f,c.y-dh*.48f),Size(dw*.96f,dh*.96f),style=Stroke(2.4f))
            drawArc(Color(0x99B99AFF),12f,140f,false,Offset(c.x-dw*.40f,c.y-dh*.40f),Size(dw*.80f,dh*.80f),style=Stroke(5f))
        }
        drawCircle(Color.Black,dw*.205f,c)
        drawCircle(Brush.radialGradient(listOf(Color.Black,Color(0xFF030108),Color.Transparent),c,dw*.25f),dw*.25f,c)
        drawRect(Brush.verticalGradient(0f to Color.Transparent,.34f to Color(0x33080510),.62f to Color(0xCC080510),1f to Color(0xFF080510)))
    }
}

@Composable
private fun HomeFeed(tracks: List<Track>,play:(Track)->Unit) {
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=18.dp,bottom=180.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        item {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("GOOD EVENING",color=CosmicPurple,fontSize=10.sp,letterSpacing=2.sp)
                    Text("Your universe",color=CosmicText,fontSize=29.sp,fontWeight=FontWeight.Bold)
                }
                GlassIcon(Icons.Default.NotificationsNone)
                Spacer(Modifier.width(9.dp)); GlassIcon(Icons.Default.AccountCircle)
            }
        }
        item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            QuickCard("Liked songs","Your favourites",Icons.Default.Favorite,Modifier.weight(1f))
            QuickCard("Recently played","Pick up where you left off",Icons.Default.History,Modifier.weight(1f))
        } }
        item { Heading("Made for you","BASED ON YOUR TASTE") }
        item { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            MixCard("Your cosmic mix","A mix shaped around your listening",Modifier.weight(1f))
            MixCard("Late night orbit","For the after-hours",Modifier.weight(1f))
        } }
        item { Heading("Trending now","ACROSS THE UNIVERSE") }
        if(tracks.isEmpty()) item { GlassPanel { Text("Your next favourite track is waiting.",color=CosmicText,fontWeight=FontWeight.SemiBold); Text("Search the open catalogue or add music on your device.",color=CosmicMuted,fontSize=12.sp) } }
        else items(tracks.take(8),key={"home-${it.id}"}) { TrackRow(it.title,it.artist,"ON YOUR DEVICE"){play(it)} }
        item { Heading("What's new","FRESH DISCOVERIES") }
        item { GlassPanel { Text("New sounds, new worlds.",color=CosmicText,fontSize=18.sp,fontWeight=FontWeight.Bold); Text("Connected music catalogues and new releases will appear here as supported integrations are added.",color=CosmicMuted,fontSize=12.sp) } }
    }
}
@Composable private fun Heading(title:String,eyebrow:String) { Column { Text(eyebrow,color=CosmicPurple,fontSize=9.sp,letterSpacing=2.sp); Text(title,color=CosmicText,fontSize=21.sp,fontWeight=FontWeight.Bold) } }
@Composable private fun GlassPanel(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0x99543D7A),Color(0x77231835),Color(0x773A2859)))).border(1.dp,Color(0x66E9DFFF),RoundedCornerShape(20.dp)).padding(14.dp),verticalArrangement=Arrangement.Center,content=content)
}
@Composable private fun QuickCard(title:String,sub:String,icon:androidx.compose.ui.graphics.vector.ImageVector,modifier:Modifier=Modifier) {
    GlassPanel(modifier) { Row(verticalAlignment=Alignment.CenterVertically) { Icon(icon,null,tint=CosmicPurple,modifier=Modifier.size(24.dp)); Spacer(Modifier.width(9.dp)); Column { Text(title,color=CosmicText,fontWeight=FontWeight.SemiBold,fontSize=12.sp); Text(sub,color=CosmicMuted,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis) } } }
}
@Composable private fun MixCard(title:String,sub:String,modifier:Modifier=Modifier) {
    GlassPanel(modifier.height(126.dp)) { Text("PERSONALISED MIX",color=CosmicPurple,fontSize=8.sp,letterSpacing=1.sp); Spacer(Modifier.height(8.dp)); Text(title,color=CosmicText,fontSize=16.sp,fontWeight=FontWeight.Bold); Text(sub,color=CosmicMuted,fontSize=11.sp) }
}
@Composable private fun TrackRow(title:String,artist:String,source:String,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x77302145)).clickable(onClick=click).padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFF69449A),Color(0xFF1D1232)))),contentAlignment=Alignment.Center) { Icon(Icons.Default.Album,null,tint=CosmicText) }
        Column(Modifier.weight(1f).padding(horizontal=12.dp)) { Text(title,color=CosmicText,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis); Text("$artist · $source",color=CosmicMuted,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis) }
        Icon(Icons.Default.PlayCircle,null,tint=CosmicPurple)
    }
}
@Composable private fun LibraryFeed(tracks:List<Track>,allowed:Boolean,request:()->Unit,play:(Track)->Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(18.dp)) {
        Heading("Library","YOUR COLLECTION"); Spacer(Modifier.height(16.dp))
        if(!allowed) Button(onClick=request){Text("Allow music access")}
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=150.dp)) { items(tracks,key={it.id}) { TrackRow(it.title,it.artist,"ON THIS DEVICE"){play(it)} } }
    }
}
@Composable private fun SimplePage(title:String,subtitle:String,icon:androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxSize().statusBarsPadding(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) { Icon(icon,null,tint=CosmicPurple,modifier=Modifier.size(48.dp)); Text(title,color=CosmicText,fontSize=28.sp,fontWeight=FontWeight.Bold); Text(subtitle,color=CosmicMuted) }
}
@Composable private fun GlassIcon(icon:androidx.compose.ui.graphics.vector.ImageVector) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x88563D79)).border(1.dp,Color(0x88EADFFF),CircleShape),contentAlignment=Alignment.Center){Icon(icon,null,tint=CosmicText)}
}
@Composable private fun MiniPlayer(track:Track,playing:Boolean,open:()->Unit,toggle:()->Unit,next:()->Unit,modifier:Modifier=Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(Brush.horizontalGradient(listOf(Color(0xF04D3974),Color(0xED251A38)))).border(1.dp,Color(0xAAE9DFFF),RoundedCornerShape(19.dp)).clickable(onClick=open).padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(Icons.Default.GraphicEq,null,tint=CosmicPurple,modifier=Modifier.size(27.dp))
        Column(Modifier.weight(1f).padding(horizontal=9.dp)) { Text(track.title,color=CosmicText,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis); Text(track.artist,color=CosmicMuted,fontSize=11.sp) }
        IconButton(onClick=toggle){Icon(if(playing) Icons.Default.Pause else Icons.Default.PlayArrow,null,tint=CosmicText)}
        IconButton(onClick=next){Icon(Icons.Default.SkipNext,null,tint=CosmicText)}
    }
}
@Composable private fun GlassDock(tab:Int,select:(Int)->Unit,modifier:Modifier=Modifier) {
    val entries=listOf(Triple(Icons.Default.Home,"Home",0),Triple(Icons.Default.LibraryMusic,"Library",1),Triple(Icons.Default.Search,"Search",2),Triple(Icons.Default.Settings,"Settings",3),Triple(Icons.Default.Person,"You",4))
    Row(modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(36.dp)).background(Color(0xD31D172C)).border(1.dp,Color(0xAAE9DFFF),RoundedCornerShape(36.dp)).padding(4.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
        entries.forEach { (icon,label,index) ->
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(if(tab==index) Color(0x775C4389) else Color.Transparent).clickable{select(index)}.padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Icon(icon,null,tint=if(tab==index) Color.White else CosmicMuted,modifier=Modifier.size(21.dp))
                Text(label,color=if(tab==index) Color.White else CosmicMuted,fontSize=9.sp)
            }
        }
    }
}
@Composable private fun FullPlayer(track:Track,playing:Boolean,position:Long,duration:Long,close:()->Unit,toggle:()->Unit,next:()->Unit,previous:()->Unit,seek:(Float)->Unit,appVisible:Boolean) {
    var progress by remember(position,duration){mutableFloatStateOf(if(duration>0) position.toFloat()/duration else 0f)}
    Box(Modifier.fillMaxSize().background(Color(0xF20A0612)).statusBarsPadding().navigationBarsPadding()) {
        BlackHoleWallpaper(Modifier.fillMaxSize().alpha(.7f), animate = appVisible)
        Column(Modifier.fillMaxSize().padding(horizontal=24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) { IconButton(onClick=close){Icon(Icons.Default.KeyboardArrowDown,"Close",tint=Color.White)}; Text("NOW PLAYING",color=CosmicPurple,letterSpacing=2.sp,modifier=Modifier.weight(1f)); Icon(Icons.Default.MoreHoriz,null,tint=Color.White) }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(Color(0x77503970)).border(1.dp,Color(0x99E9DFFF),RoundedCornerShape(28.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.GraphicEq,null,tint=CosmicText,modifier=Modifier.size(96.dp))}
            Spacer(Modifier.height(25.dp)); Text(track.title,color=CosmicText,fontSize=22.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis); Text(track.artist,color=CosmicMuted)
            Slider(value=progress.coerceIn(0f,1f),onValueChange={progress=it},onValueChangeFinished={seek(progress)},enabled=duration>0)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(clock(position),color=CosmicMuted,fontSize=10.sp);Text(clock(duration),color=CosmicMuted,fontSize=10.sp)}
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(26.dp)){IconButton(onClick=previous){Icon(Icons.Default.SkipPrevious,null,tint=Color.White)};Surface(shape=CircleShape,color=CosmicPurple){IconButton(onClick=toggle){Icon(if(playing) Icons.Default.Pause else Icons.Default.PlayArrow,null,tint=Color.Black)}};IconButton(onClick=next){Icon(Icons.Default.SkipNext,null,tint=Color.White)}}
            Spacer(Modifier.weight(1f)); Text("BLACKHOLE MUSIC · COSMIC AUDIO",color=CosmicMuted,fontSize=9.sp,letterSpacing=1.5.sp); Spacer(Modifier.height(22.dp))
        }
    }
}
private fun clock(ms:Long):String { val s=(ms.coerceAtLeast(0L)/1000L).toInt(); return "${s/60}:${(s%60).toString().padStart(2,'0')}" }
