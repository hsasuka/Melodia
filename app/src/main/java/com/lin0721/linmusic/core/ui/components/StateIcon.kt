package com.lin0721.linmusic.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lin0721.linmusic.core.ui.theme.LocalUiMotion
import com.lin0721.linmusic.core.ui.icons.MelodiaIcons
import com.lin0721.linmusic.core.ui.icons.Pause
import com.lin0721.linmusic.core.ui.icons.Play

// 二态图标切换：固定尺寸 Box + 纯透明度交叉淡入淡出。
// 不做缩放和尺寸动画，避免播放/暂停切换时带动外层按钮位移。
@Composable
fun StateIcon(active: Boolean, content: @Composable (Boolean) -> Unit) {
    val motion = LocalUiMotion.current
    val inAlpha by animateFloatAsState(targetValue = if (active) 1f else 0f, animationSpec = motion.tween(120))
    val outAlpha by animateFloatAsState(targetValue = if (active) 0f else 1f, animationSpec = motion.tween(120))
    Box(contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.graphicsLayer { alpha = outAlpha }) { content(false) }
        Box(modifier = Modifier.graphicsLayer { alpha = inAlpha }) { content(true) }
    }
}

// 播放/暂停图标；按钮自身的按压缩放由调用点用 MelodiaPress.Transport 提供
@Composable
fun PlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    contentDescription: String? = null
) {
    StateIcon(isPlaying) { playing ->
        Icon(
            imageVector = if (playing) MelodiaIcons.Pause else MelodiaIcons.Play,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier.then(Modifier.size(size))
        )
    }
}
