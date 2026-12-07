package com.lin0721.linmusic.feature.player.ui

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lin0721.linmusic.core.player.domain.LyricAlignment
import com.lin0721.linmusic.core.player.domain.LyricLine as MelodiaLyricLine
import com.lin0721.linmusic.core.ui.icons.MelodiaIcons
import com.lin0721.linmusic.core.ui.icons.Play
import com.lin0721.linmusic.core.ui.icons.Pause
import com.lin0721.linmusic.feature.player.ui.tempera.MelodiaTemperaGraphics
import dev.t1m3.qplayer.lyric.LyricLine as TemperaLyricLine
import com.lin0721.linmusic.core.ui.icons.Close
import dev.t1m3.qplayer.lyric.Syllable as TemperaSyllable
import dev.t1m3.qplayer.lyric.tempera.TemperaCompositor
import dev.t1m3.qplayer.lyric.tempera.TemperaFrame
import dev.t1m3.qplayer.lyric.tempera.TemperaHostPage
import dev.t1m3.qplayer.lyric.tempera.TemperaTuning
import com.lin0721.linmusic.core.ui.components.MelodiaIconButton
import com.lin0721.linmusic.core.log.AppLogger
private const val TAG = "TemperaLyrics"
private class Ref<T>(var value: T)


/** Full-screen kinetic-typography lyrics layer driven by Melodia's own lyric clock and parsed lyrics. */
@Composable
internal fun TemperaLyricsOverlay(
    visible: Boolean,
    lyrics: List<MelodiaLyricLine>,
    title: String,
    artist: String,
    coverColor: Color,
    coverPalette: List<Color> = emptyList(),
    positionProvider: () -> Long,
    durationMs: Long,
    playing: Boolean,
    dark: Boolean,
    onPrevious: () -> Unit = {},
    onTogglePlay: () -> Unit = {},
    onNext: () -> Unit = {},
    keepScreenOn: Boolean = false,
    onToggleKeepScreenOn: () -> Unit = {},
    onClose: () -> Unit,
) {

    val page = remember { TemperaHostPage() }
    val errorLogged = remember { Ref(false) }
    val graphics = remember { Ref<MelodiaTemperaGraphics?>(null) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var overlayActive by remember { mutableStateOf(false) }
    var driftStep by remember { mutableStateOf(0) }
    var firstFrameDrawn by remember { mutableStateOf(false) }
    var manualPaused by remember { mutableStateOf(false) }
    val temperaLyrics = remember(lyrics) { lyrics.toTemperaLines() }
    val coverSeed = remember(coverColor, coverPalette) {
        val best = coverPalette.maxByOrNull { color ->
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(color.toArgb(), hsv)
            hsv[1] * hsv[2]
        } ?: coverColor
        "#%06X".format(0xFFFFFF and best.toArgb())
    }
    val coverAccent = remember(coverSeed) { Color(AndroidColor.parseColor(coverSeed)) }
    val togglePlayWithIndicator: () -> Unit = {
        manualPaused = !manualPaused
        onTogglePlay()
    }

    LaunchedEffect(title, artist) {
        manualPaused = false
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(180_000L)
            driftStep = (driftStep + 1) % 2
        }
    }
    val context = LocalContext.current

    val tuning = remember {
        TemperaTuning().apply {
            glyphSettleStretch = 0.5f
            wholeLineLyrics = false
            layerImagesEnabled = false
            textureResolution = 1.5f
            postProcessEnabled = true
        }
    }
    SideEffect { page.configure(tuning, 1f, false) }

    LaunchedEffect(visible) {
        if (visible) {
            overlayActive = true
            val now = System.nanoTime()
            page.advanceFade(true, now)
            page.advanceFade(true, now + 300_000_000L)
            firstFrameDrawn = true
            while (visible) {
                withFrameNanos { frameTick = it }
            }
        }
        overlayActive = false
        firstFrameDrawn = false
        frameTick = 0L
        page.reset()
    }

    DisposableEffect(Unit) {
        onDispose {
            graphics.value?.close()
            graphics.value = null
            page.reset()
        }
    }

    if (overlayActive || visible) {
    if (overlayActive || visible) BackHandler(onBack = onClose)
    Box(modifier = Modifier.fillMaxSize().zIndex(20f)) {
        // 独立点击层：吞掉底层播放页的点击，避免穿透回主界面；X 在最上层仍可点。
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    var totalDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            totalDrag += dragAmount
                            change.consume()
                        },
                        onDragEnd = {
                            if (totalDrag < -80f || totalDrag > 80f) {
                                if (totalDrag < -80f) onNext() else onPrevious()
                            }
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = togglePlayWithIndicator
                )
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val tick = frameTick
            drawIntoCanvas { canvas ->
                val backend = graphics.value ?: MelodiaTemperaGraphics(context.assets).also {
                    graphics.value = it
                }
                backend.bind(canvas.nativeCanvas)
                try {
                    val frame = TemperaFrame(
                        temperaLyrics,
                        coverSeed,
                        title,
                        artist,
                        positionProvider(),
                        durationMs,
                        0,
                        playing,
                        0L,
                        0L
                    )
                    try {
                        TemperaCompositor.composite(
                            backend,
                            page,
                            frame,
                            density,
                            size.width.toInt(),
                            size.height.toInt(),
                            dark,
                            tick
                        ) { }
                    } catch (t: Throwable) {
                        if (!errorLogged.value) {
                            errorLogged.value = true
                            AppLogger.e(TAG, "Tempera 绘制失败", t)
                        }
                    }
                } finally {
                    backend.unbind()
                }
            }
        }
        if (manualPaused && firstFrameDrawn) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(96.dp)
                    .background(coverAccent.copy(alpha = 0.75f), RoundedCornerShape(48.dp))
                    .clickable(onClick = togglePlayWithIndicator),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    MelodiaIcons.Play,
                    contentDescription = "继续播放",
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        if (firstFrameDrawn) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 26.dp, end = 18.dp)
                    .height(40.dp)
                    .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 4.dp)
                    .offset(x = (driftStep * 1).dp, y = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            color = if (keepScreenOn) coverAccent else Color.Transparent,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(onClick = onToggleKeepScreenOn),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "☀",
                        color = if (keepScreenOn) Color.White else Color.White.copy(alpha = 0.6f),
                        fontSize = 16.sp
                    )
                }
                Box(
                    modifier = Modifier.size(32.dp).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        MelodiaIcons.Close,
                        contentDescription = "关闭动态歌词",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
    }
}

private fun List<MelodiaLyricLine>.toTemperaLines(): List<TemperaLyricLine> =
    mapNotNull { line ->
        val result = TemperaLyricLine()
        val words = line.words
        if (words.isEmpty()) {
            result.syllables.add(
                TemperaSyllable(line.text, line.timeMs, line.durationMs.coerceAtLeast(600L))
            )
        } else {
            words.forEach { word ->
                result.syllables.add(
                    TemperaSyllable(
                        word.text,
                        line.timeMs + word.startOffsetMs,
                        word.durationMs.coerceAtLeast(50L)
                    )
                )
            }
        }
        if (result.text().isBlank()) return@mapNotNull null
        result.translation = line.translation
        result.romaji = line.roma
        result.vocalChannel = when (line.alignment) {
            LyricAlignment.START -> TemperaLyricLine.VocalChannel.MAIN
            LyricAlignment.END -> TemperaLyricLine.VocalChannel.DUET_RIGHT
        }
        result
    }
