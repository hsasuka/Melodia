package dev.t1m3.qplayer.lyric;

/** Minimal bridge type required by TemperaFrame.capture when compiled outside QPlayer core. */
public final class LyricConfig {
    public static final LyricConfig instance = new LyricConfig();

    public final IntValue offsetMs = new IntValue();

    public static final class IntValue {
        public int getValue() {
            return 0;
        }
    }
}
