package dev.t1m3.qplayer.lyric;

import java.util.ArrayList;
import java.util.List;

/** Minimal bridge type required by QPlayer's Tempera engine when compiled outside QPlayer core. */
public final class LyricLine {
    public enum VocalChannel {
        MAIN, BACKGROUND, DUET_LEFT, DUET_RIGHT, BACKGROUND_LEFT, BACKGROUND_RIGHT
    }

    public final List<Syllable> syllables = new ArrayList<>();
    public VocalChannel vocalChannel = VocalChannel.MAIN;
    public String translation;
    public String romaji;

    public long startMs() {
        return syllables.isEmpty() ? 0L : syllables.get(0).startMs;
    }

    public long endMs() {
        return syllables.isEmpty() ? 0L : syllables.get(syllables.size() - 1).endMs();
    }

    public String text() {
        StringBuilder sb = new StringBuilder();
        for (Syllable syllable : syllables) sb.append(syllable.text);
        return sb.toString();
    }
}
