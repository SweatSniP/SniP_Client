package dev.snip;

import java.util.HashMap;
import java.util.Map;

/** Language tables. English text is the key; anything without a translation stays in English. */
public final class Lang {
    private Lang() {}

    public static final String[] NAMES = {"English", "Deutsch", "Fran\u00e7ais", "Espa\u00f1ol", "Portugu\u00eas", "Italiano", "Polski", "\u0420\u0443\u0441\u0441\u043a\u0438\u0439", "Magyar"};

    private static final Map<String, String>[] TABLES = new Map[NAMES.length];

    private static final String[] CODES = {"en", "de", "fr", "es", "pt", "it", "pl", "ru", "hu"};

    private static Map<String, String> load(int idx) {
        Map<String, String> m = new HashMap<>();
        try (java.io.InputStream in = Lang.class.getResourceAsStream("/assets/snip/lang/" + CODES[idx] + ".tsv")) {
            if (in != null) {
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                String ln;
                while ((ln = r.readLine()) != null) {
                    int t = ln.indexOf('\t');
                    if (t <= 0) continue;
                    m.put(ln.substring(0, t).replace("\\n", "\n"), ln.substring(t + 1).replace("\\n", "\n"));
                }
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    public static String tr(String s) {
        SnipConfig c = SnipClient.config;
        if (c == null || s == null || c.lang <= 0 || c.lang >= TABLES.length) return s;
        Map<String, String> t = TABLES[c.lang];
        if (t == null) {
            t = load(c.lang);
            TABLES[c.lang] = t;
        }
        String r = t.get(s);
        return r == null ? s : r;
    }
}
