package dev.snip;

/** Translation lookup. Filled in by the language tables. */
public final class L {
    private L() {}

    public static String t(String english) {
        return Lang.tr(english);
    }
}
