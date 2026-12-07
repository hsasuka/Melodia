package com.ibm.icu.text;

/** Tiny adapter from QPlayer's icu4j imports to Android's built-in ICU (API 24+). */
public final class BreakIterator {
    public static final int DONE = android.icu.text.BreakIterator.DONE;
    public static final int WORD_NONE_LIMIT = android.icu.text.BreakIterator.WORD_NONE_LIMIT;

    private final android.icu.text.BreakIterator delegate;

    private BreakIterator(android.icu.text.BreakIterator delegate) {
        this.delegate = delegate;
    }

    public static BreakIterator getWordInstance(com.ibm.icu.util.ULocale locale) {
        return new BreakIterator(android.icu.text.BreakIterator.getWordInstance(locale.delegate));
    }

    public void setText(String text) {
        delegate.setText(text);
    }

    public int first() {
        return delegate.first();
    }

    public int next() {
        return delegate.next();
    }

    public int getRuleStatus() {
        return delegate.getRuleStatus();
    }
}
