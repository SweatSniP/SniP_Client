package dev.snip;

/** Small colour helpers (all colours here are plain 0xRRGGBB unless a method says ARGB). */
public final class Colors {
    private Colors() {}

    public static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    public static int rgb(int r, int g, int b) {
        return (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    /** Combine an alpha (0-255) with an RRGGBB colour into ARGB. */
    public static int argb(int alpha, int rgb) {
        return (clamp(alpha) << 24) | (rgb & 0xFFFFFF);
    }

    public static int lerp(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * t);
        int g = (int) (((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * t);
        int b = (int) ((c1 & 255) + ((c2 & 255) - (c1 & 255)) * t);
        return rgb(r, g, b);
    }

    public static int hsv(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        int i = (int) (h * 6);
        float f = h * 6 - i;
        float p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return rgb((int) (r * 255), (int) (g * 255), (int) (b * 255));
    }

    /** A smoothly cycling rainbow colour. */
    public static int rainbow(long millis, double speed, float offset) {
        double t = millis / 1000.0 * speed * 0.1 + offset;
        return hsv((float) (t - Math.floor(t)), 0.75f, 1f);
    }
}
