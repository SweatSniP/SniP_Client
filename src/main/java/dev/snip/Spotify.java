package dev.snip;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;

/**
 * Spotify now-playing and controls through the Spotify Web API.
 *
 * Setup: put your tokens in  config/snip-spotify.json :
 *   { "access_token": "..." }                      (quick: a token from the developer console lasts 1 hour)
 *   { "client_id": "...", "client_secret": "...", "refresh_token": "..." }   (renews itself)
 * Playback control needs Spotify Premium. Nothing is sent anywhere except to Spotify.
 */
public final class Spotify {
    private Spotify() {}

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private static final String API = "https://api.spotify.com/v1/me/player";

    public static volatile String title = "";
    public static volatile String artist = "";
    public static volatile String device = "";
    public static volatile boolean playing;
    public static volatile long progressMs, durationMs;
    public static volatile int volume = -1;
    public static volatile String status = "Not started";

    private static volatile String token = "";
    private static String clientId = "", clientSecret = "", refresh = "";
    private static long lastPoll, tokenLoaded, lastProgressStamp;
    private static boolean busy;

    private static String lastWarn = "";

    /** Sets the status and also prints it in chat once, so a long error is never cut off. */
    private static void warn(String msg) {
        status = msg;
        if (msg.equals(lastWarn)) return;
        lastWarn = msg;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.displayClientMessage(Component.literal("[SniP] Spotify: " + msg), false);
        });
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("snip-spotify.json");
    }

    /** Re-read the token file. */
    public static void reload() {
        try {
            Path p = file();
            if (!Files.exists(p)) {
                Files.writeString(p, "{\n  \"access_token\": \"\",\n  \"client_id\": \"\",\n  \"client_secret\": \"\",\n  \"refresh_token\": \"\"\n}\n");
                status = "Put your token in config/snip-spotify.json";
                return;
            }
            JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            token = str(o, "access_token");
            clientId = str(o, "client_id");
            clientSecret = str(o, "client_secret");
            refresh = str(o, "refresh_token");
            tokenLoaded = System.currentTimeMillis();
            lastPoll = 0;
            busy = false;
            if (token.isEmpty() && refresh.isEmpty()) status = "Put your token in config/snip-spotify.json";
            else { status = "Reloaded token (" + token.length() + " characters), connecting..."; lastWarn = ""; }
        } catch (Exception e) {
            status = "Could not read snip-spotify.json";
        }
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? "" : e.getAsString().trim().replace("\"", "").replace("Bearer ", "").replaceAll("\\s+", "");
    }

    public static void tick(SnipConfig cfg) {
        long now = System.currentTimeMillis();
        if (tokenLoaded == 0) reload();
        // smooth progress between polls
        if (playing && durationMs > 0 && lastProgressStamp > 0) {
            progressMs = Math.min(durationMs, progressMs + (now - lastProgressStamp));
        }
        lastProgressStamp = now;
        if (busy || now - lastPoll < Math.max(2, cfg.spotifyPoll) * 1000L) return;
        if (token.isEmpty() && refresh.isEmpty()) return;
        lastPoll = now;
        busy = true;
        request("GET", API, null, resp -> {
            try {
                parse(resp);
            } finally {
                busy = false;
            }
        });
    }

    private static void parse(HttpResponse<String> resp) {
        int code = resp.statusCode();
        if (code == 204) {
            status = "Nothing playing - open Spotify on a device";
            title = "";
            artist = "";
            playing = false;
            return;
        }
        if (code == 401) {
            warn("Spotify rejected the token (401): " + reason(resp.body()) + " | body: " + shorten(resp.body()));
            refreshToken();
            return;
        }
        if (code == 403) {
            warn("Spotify says no (403): " + reason(resp.body()) + " | body: " + shorten(resp.body()));
            return;
        }
        if (code != 200) {
            warn("Spotify error " + code + ": " + reason(resp.body()) + " | body: " + shorten(resp.body()));
            return;
        }
        try {
            JsonObject o = JsonParser.parseString(resp.body()).getAsJsonObject();
            playing = o.has("is_playing") && o.get("is_playing").getAsBoolean();
            progressMs = o.has("progress_ms") && !o.get("progress_ms").isJsonNull() ? o.get("progress_ms").getAsLong() : 0;
            if (o.has("device") && !o.get("device").isJsonNull()) {
                JsonObject d = o.getAsJsonObject("device");
                device = str(d, "name");
                if (d.has("volume_percent") && !d.get("volume_percent").isJsonNull()) volume = d.get("volume_percent").getAsInt();
            }
            if (o.has("item") && !o.get("item").isJsonNull()) {
                JsonObject it = o.getAsJsonObject("item");
                title = str(it, "name");
                durationMs = it.has("duration_ms") ? it.get("duration_ms").getAsLong() : 0;
                StringBuilder sb = new StringBuilder();
                if (it.has("artists")) {
                    JsonArray arr = it.getAsJsonArray("artists");
                    for (int i = 0; i < arr.size(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(str(arr.get(i).getAsJsonObject(), "name"));
                    }
                }
                artist = sb.toString();
            }
            status = "Connected";
        } catch (Exception e) {
            status = "Could not read Spotify reply";
        }
    }

    private static String shorten(String b) {
        if (b == null) return "";
        b = b.replaceAll("\\s+", " ");
        return b.length() > 200 ? b.substring(0, 200) : b;
    }

    /** Pulls the message out of a Spotify error reply. */
    private static String reason(String body) {
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            if (o.has("error") && o.get("error").isJsonObject()) return str(o.getAsJsonObject("error"), "message");
        } catch (Exception ignored) {
            // not JSON
        }
        return "no details";
    }

    private static void refreshToken() {
        if (refresh.isEmpty() || clientId.isEmpty() || clientSecret.isEmpty()) {
            return; // keep the message from the 401 so you can see why
        }
        String basic = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
            .header("Authorization", "Basic " + basic)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .timeout(Duration.ofSeconds(8))
            .POST(HttpRequest.BodyPublishers.ofString("grant_type=refresh_token&refresh_token=" + refresh))
            .build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
            try {
                if (r.statusCode() == 200) {
                    JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
                    token = str(o, "access_token");
                    status = "Token renewed";
                    lastPoll = 0;
                } else {
                    status = "Could not renew token (" + r.statusCode() + ")";
                }
            } catch (Exception e) {
                status = "Could not renew token";
            }
        }).exceptionally(t -> {
            status = "No connection to Spotify";
            return null;
        });
    }

    private static void request(String method, String url, String body, java.util.function.Consumer<HttpResponse<String>> done) {
        if (token.isEmpty()) {
            if (!refresh.isEmpty()) refreshToken();
            busy = false;
            return;
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
            .header("Authorization", "Bearer " + token)
            .timeout(Duration.ofSeconds(8));
        HttpRequest.BodyPublisher pub = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        b.method(method, pub);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
            if (done != null) done.accept(r);
        }).exceptionally(t -> {
            status = "No connection to Spotify";
            busy = false;
            return null;
        });
    }

    // ---------- controls (Premium) ----------

    public static void playPause() {
        request("PUT", API + (playing ? "/pause" : "/play"), null, r -> {
            if (r.statusCode() == 403) status = "Controls need Spotify Premium";
            playing = !playing;
            lastPoll = 0;
        });
    }

    public static void next() {
        request("POST", API + "/next", null, r -> lastPoll = 0);
    }

    public static void previous() {
        request("POST", API + "/previous", null, r -> lastPoll = 0);
    }

    public static void setVolume(int pct) {
        int v = Math.max(0, Math.min(100, pct));
        volume = v;
        request("PUT", API + "/volume?volume_percent=" + v, null, null);
    }

    public static String line() {
        if (title.isEmpty()) return "Spotify: " + status;
        return (playing ? "> " : "|| ") + title + (artist.isEmpty() ? "" : " - " + artist);
    }

    public static String time(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}

