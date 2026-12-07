package dev.t1m3.qplayer.bridge;

import java.util.List;

import dev.t1m3.qplayer.lyric.LyricLine;

/** Minimal bridge type required by TemperaFrame.capture when compiled outside QPlayer core. */
public final class PlayerController {
    public static final class State<T> {
        private T value;

        public T peek() {
            return value;
        }
    }

    public final State<Long> durationMs = new State<>();
    public final State<List<LyricLine>> lyrics = new State<>();
    public final State<String> coverSeed = new State<>();
    public final State<String> title = new State<>();
    public final State<String> artist = new State<>();

    public long lyricClockPosition() {
        return 0L;
    }

    public boolean isLyricClockRunning() {
        return false;
    }

    public long playbackRevision() {
        return 0L;
    }

    public long seekRevision() {
        return 0L;
    }
}
