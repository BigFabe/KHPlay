package de.khplay

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayer(song:Song,p:Player,active:Boolean,loved:Boolean?,busy:Boolean,toggle:()->Unit,heart:()->Unit,close:()->Unit,
    shuffled:Boolean,shuffle:()->Unit,openAlbum:()->Unit) {
    var position by remember(song) { mutableLongStateOf(0) }
    var dragging by remember(song) { mutableStateOf<Float?>(null) }
    var duration by remember(song) { mutableLongStateOf(0) }
    var format by remember(song) { mutableStateOf("") }
    LaunchedEffect(song) {
        while(true) {
            position=p.currentPosition.coerceAtLeast(0)
            duration=p.duration.coerceAtLeast(0)
            format=p.currentTracks.groups.firstOrNull { it.isSelected && it.type==C.TRACK_TYPE_AUDIO }
                ?.getTrackFormat(0)?.sampleMimeType?.let { if(it=="audio/flac") "FLAC" else if(it=="audio/mpeg") "MP3" else it }.orEmpty()
            delay(350)
        }
    }
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    fun minimize() {
        scope.launch {
            sheet.hide()
            if (!sheet.isVisible) close()
        }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet, sheetMaxWidth = Dp.Unspecified,
        shape = RectangleShape, containerColor = bg, dragHandle = null,
        contentWindowInsets = { WindowInsets(0) }) {
        Column(Modifier.fillMaxSize().playerLight().systemBarsPadding().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.minimize), act = ::minimize)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Label(stringResource(R.string.now_playing), 13, color = accent)
                }
                AlbumHeart(loved, busy, heart)
            }
            PlayerDetails(song, active, openAlbum, Modifier.weight(1f))
            Label(when {
                p.playerError!=null -> stringResource(R.string.stream_error)
                p.playbackState==Player.STATE_BUFFERING -> stringResource(R.string.connecting)
                else -> format
            },13,color=accent,lines=2)
            val slider = remember(song, duration) {
                SliderState(trackRange = 0f..duration.coerceAtLeast(1).toFloat())
            }
            LaunchedEffect(slider, position, dragging == null) {
                if (dragging == null) slider.value = position.toFloat()
            }
            Slider(slider, onValueChange = { slider.value = it; dragging = it },
                colors = SliderDefaults.colors(inactiveTrackColor = panel),
                onValueChangeFinished = {
                    dragging?.let { position = it.toLong(); p.seekTo(position) }
                    dragging = null
                })
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Label(clock(dragging?.toLong() ?: position),14,false,quiet)
                Label(clock(duration),14,false,quiet)
            }
            Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.SpaceEvenly,
                verticalAlignment=Alignment.CenterVertically) {
                Action(Icons.Rounded.Shuffle,stringResource(if(shuffled) R.string.shuffle_off else R.string.shuffle_on),
                    Modifier.background(if(shuffled) panel else Color.Transparent,CircleShape),
                    tint=if(shuffled) accent else quiet,act=shuffle)
                Action(Icons.Rounded.SkipPrevious,stringResource(R.string.back),size=36) { p.seekToPrevious() }
                PlayButton(active,toggle,72.dp)
                Action(Icons.Rounded.SkipNext,stringResource(R.string.next),size=36) { p.seekToNextMediaItem() }
                Action(Icons.Rounded.Album,stringResource(R.string.open_album),tint=accent,act=openAlbum)
            }
        }
    }
}

// Measure the text before allocating the remaining height to the square cover.
// Only oversized metadata scrolls, leaving transport and seek controls in reach.
@Composable
private fun PlayerDetails(song: Song, active: Boolean, openAlbum: () -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val height = maxHeight
        if (height < 240.dp) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                if (height >= 120.dp && this@BoxWithConstraints.maxWidth >= 400.dp) {
                    PlayerArtwork(song.album, active, height - 52.dp)
                    Spacer(Modifier.width(20.dp))
                }
                PlayerText(song, openAlbum, Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val side = minOf(360.dp, maxWidth, maxHeight - 54.dp)
                    PlayerArtwork(song.album, active, side)
                }
                PlayerText(song, openAlbum, Modifier.heightIn(max = height * .55f))
            }
        }
    }
}

@Composable
private fun PlayerText(song: Song, openAlbum: () -> Unit, modifier: Modifier) {
    key(song.url) {
        Column(modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(song.name, fontFamily = typeface, fontWeight = FontWeight.Black, fontSize = 24.sp,
                lineHeight = 29.sp, textAlign = TextAlign.Center, color = cream)
            Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = openAlbum).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val arrowSize = 24.dp
                Spacer(Modifier.width(arrowSize))
                Text(song.album.name, Modifier.weight(1f, fill = false), color = quiet,
                    fontFamily = typeface, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                    lineHeight = 20.sp, textAlign = TextAlign.Center,
                    style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading))
                Icon(Icons.Rounded.ChevronRight, stringResource(R.string.open_album),
                    modifier = Modifier.size(arrowSize), tint = accent)
            }
        }
    }
}
