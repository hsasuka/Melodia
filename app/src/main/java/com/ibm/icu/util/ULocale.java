package com.ibm.icu.util;

/** Tiny adapter from QPlayer's icu4j imports to Android's built-in ICU (API 24+). */
public final class ULocale {
    public static final ULocale ROOT = new ULocale();
    public final android.icu.util.ULocale delegate = android.icu.util.ULocale.ROOT;
}
