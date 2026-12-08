package com.lin0721.linmusic.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaySourceTextTest {
    @Test
    fun unifiedSourceText() {
        assertEquals("播放自" to "NOW PLAYING", playSourceText(null, "", null))
        assertEquals("播放自" to "神麓屿林喜欢的音乐", playSourceText(null, "", "神麓屿林喜欢的音乐"))
        assertEquals(
            "播放自" to "心动模式",
            playSourceText(PlaybackController.CONTEXT_INTELLIGENCE, "", "神麓屿林喜欢的音乐")
        )
        assertEquals("播放自" to "神麓屿林喜欢的音乐", playSourceText("神麓屿林喜欢的音乐", "", null))
        assertEquals("播放自" to "私人FM", playSourceText(PlaybackController.CONTEXT_PERSONAL_FM, "", null))
        assertEquals("播放自" to "播客", playSourceText(PlaybackController.CONTEXT_PODCAST, "", null))
    }
}
