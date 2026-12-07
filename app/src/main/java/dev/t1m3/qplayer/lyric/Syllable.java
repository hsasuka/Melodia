package dev.t1m3.qplayer.lyric;

/** Minimal bridge type required by QPlayer's Tempera engine when compiled outside QPlayer core. */
public final class Syllable {
    public final String text;
    public final long startMs;
    public final long durationMs;

    public Syllable(String text, long startMs, long durationMs) {
        this.text = text;
        this.startMs = startMs;
        this.durationMs = durationMs;
    }

    public long endMs() {
        return startMs + durationMs;
    }
}
