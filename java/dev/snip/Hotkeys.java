package dev.snip;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Customizable hotkeys, polled every frame. Rebind them in the Hotkeys tab. */
public final class Hotkeys {
    private Hotkeys() {}

    public record Action(String id, String label, int defaultKey) {}

    public static final int KEY_NONE = -1;
    private static final int KEY_RIGHT_SHIFT = 344;
    private static final int KEY_RIGHT_ALT = 346;

    public static final List<Action> ACTIONS = build();

    private static final Map<String, Boolean> PREV = new HashMap<>();

    private static List<Action> build() {
        List<Action> l = new ArrayList<>();
        l.add(new Action("gui", "Open SniP window", KEY_RIGHT_SHIFT));
        l.add(new Action("freecam", "Freecam", KEY_RIGHT_ALT));
        l.add(new Action("blockfinder", "Block Finder", KEY_NONE));
        l.add(new Action("esp", "ESP", KEY_NONE));
        l.add(new Action("tracers", "Tracer lines", KEY_NONE));
        l.add(new Action("crosshair", "Custom crosshair", KEY_NONE));
        l.add(new Action("autototem", "Auto Totem", KEY_NONE));
        l.add(new Action("autocrystal", "Auto Crystal", KEY_NONE));
        l.add(new Action("builder", "Auto Builder", KEY_NONE));
        l.add(new Action("zoom", "Zoom (hold)", 67));
        l.add(new Action("armorcycle", "Invisible armor: next mode", KEY_NONE));
        l.add(new Action("sw:toggle", "Stopwatch start / stop", KEY_NONE));
        l.add(new Action("sw:reset", "Stopwatch reset", KEY_NONE));
        l.add(new Action("wp:add", "Add waypoint here", KEY_NONE));
        l.add(new Action("wp:copy", "Copy my coordinates", KEY_NONE));
        l.add(new Action("emotes", "Emote wheel (hold)", 71));
        for (int i = 0; i < Emotes.NAMES.length; i++) l.add(new Action("emote:" + i, "Emote: " + Emotes.NAMES[i], KEY_NONE));
        l.add(new Action("cosmetics", "Particle cosmetics", KEY_NONE));
        l.add(new Action("route:rec", "Route record / stop", KEY_NONE));
        l.add(new Action("route:play", "Route play", KEY_NONE));
        l.add(new Action("fullbright", "Fullbright", KEY_NONE));
        l.add(new Action("screenshot", "Take screenshot", KEY_NONE));
        l.add(new Action("hudedit", "Edit HUD", KEY_NONE));
        l.add(new Action("minimap", "Minimap", KEY_NONE));
        l.add(new Action("refresh:sus", "Refresh Sus Chunk Detector", KEY_NONE));
        l.add(new Action("refresh:blocks", "Refresh Block Finder", KEY_NONE));
        l.add(new Action("refresh:all", "Refresh everything", KEY_NONE));
        l.add(new Action("cmd:rtp", "Send /rtp", KEY_NONE));
        l.add(new Action("cmd:ah", "Send /ah", KEY_NONE));
        l.add(new Action("cmd:friends", "Send /friends", KEY_NONE));
        l.add(new Action("cmd:home", "Send /home", KEY_NONE));
        l.add(new Action("cmd:sell", "Send /sell", KEY_NONE));
        for (int i = 1; i <= ConfigStore.SLOTS; i++) l.add(new Action("preset" + i, "Load preset " + i, KEY_NONE));
        for (Finder f : Finders.ALL) l.add(new Action("finder:" + f.id, f.title, KEY_NONE));
        return l;
    }

    public static int defaultKey(String id) {
        for (Action a : ACTIONS) {
            if (a.id().equals(id)) return a.defaultKey();
        }
        return KEY_NONE;
    }

    public static String keyName(int k) {
        if (k < 0) return "None";
        switch (k) {
            case 32: return "Space";
            case 96: return "`";
            case 257: return "Enter";
            case 258: return "Tab";
            case 259: return "Backspace";
            case 260: return "Insert";
            case 261: return "Delete";
            case 262: return "Right";
            case 263: return "Left";
            case 264: return "Down";
            case 265: return "Up";
            case 266: return "Page Up";
            case 267: return "Page Down";
            case 268: return "Home";
            case 269: return "End";
            case 340: return "L-Shift";
            case 341: return "L-Ctrl";
            case 342: return "L-Alt";
            case 344: return "R-Shift";
            case 345: return "R-Ctrl";
            case 346: return "R-Alt";
            default: break;
        }
        if (k >= 290 && k <= 314) return "F" + (k - 289);
        if (k >= 320 && k <= 329) return "Num " + (k - 320);
        if ((k >= 65 && k <= 90) || (k >= 48 && k <= 57)) return String.valueOf((char) k);
        return "Key " + k;
    }

    /** Called every frame. Fires an action on the frame its key goes down (only while no screen is open). */
    public static void poll(Minecraft mc, SnipConfig cfg) {
        if (mc.player == null) return;
        for (Action a : ACTIONS) {
            int k = cfg.bindOf(a.id());
            if (k < 0) continue;
            boolean now = InputConstants.isKeyDown(mc.getWindow(), k);
            boolean was = PREV.getOrDefault(a.id(), false);
            PREV.put(a.id(), now);
            if (a.id().equals("zoom")) { Modules.zoomHeld = now && mc.screen == null; continue; }
            if (now && !was && mc.screen == null) fire(a.id(), mc, cfg);
        }
    }

    private static void say(Minecraft mc, String what, boolean on) {
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("[SniP] " + what + (on ? " ON" : " OFF")), true);
        }
    }

    static void fire(String id, Minecraft mc, SnipConfig cfg) {
        switch (id) {
            case "gui" -> mc.setScreen(new SnipScreen());
            case "freecam" -> {
                Freecam.toggle(mc);
                say(mc, "Freecam", Freecam.active());
            }
            case "blockfinder" -> {
                cfg.blockFinderEnabled = !cfg.blockFinderEnabled;
                say(mc, "Block Finder", cfg.blockFinderEnabled);
            }
            case "esp" -> {
                cfg.espEnabled = !cfg.espEnabled;
                say(mc, "ESP", cfg.espEnabled);
            }
            case "tracers" -> {
                cfg.tracers = !cfg.tracers;
                say(mc, "Tracers", cfg.tracers);
            }
            case "crosshair" -> {
                cfg.xhEnabled = !cfg.xhEnabled;
                say(mc, "Crosshair", cfg.xhEnabled);
            }
            case "autototem" -> {
                cfg.autoTotem = !cfg.autoTotem;
                say(mc, "Auto Totem", cfg.autoTotem);
            }
            case "autocrystal" -> {
                cfg.autoCrystal = !cfg.autoCrystal;
                say(mc, "Auto Crystal", cfg.autoCrystal);
            }
            case "emotes" -> {
                if (cfg.emotesOn) mc.setScreen(new EmoteWheel(cfg.bindOf("emotes")));
            }
            case "cosmetics" -> {
                cfg.cosOn = !cfg.cosOn;
                say(mc, "Cosmetics", cfg.cosOn);
            }
            case "route:rec" -> {
                if (Routes.recording()) Routes.stopRecording();
                else Routes.startRecording(mc);
                say(mc, "Route recording", Routes.recording());
            }
            case "route:play" -> {
                if (Routes.playing()) Routes.stopPlaying();
                else Routes.play();
            }
            case "armorcycle" -> {
                cfg.armorHide = (cfg.armorHide + 1) % ArmorHider.MODES.length;
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("[SniP] Invisible armor: " + ArmorHider.MODES[cfg.armorHide]), true);
            }
            case "sw:toggle" -> Hud.stopwatchToggle();
            case "sw:reset" -> Hud.stopwatchReset();
            case "wp:add" -> {
                SnipConfig.Wp wp = new SnipConfig.Wp();
                wp.name = "WP " + (cfg.waypoints.size() + 1);
                wp.x = mc.player.getX(); wp.y = mc.player.getY(); wp.z = mc.player.getZ();
                wp.dim = Modules.dimName(mc);
                cfg.waypoints.add(wp);
                cfg.save();
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("[SniP] Saved " + wp.name + " at " + (int) wp.x + " " + (int) wp.y + " " + (int) wp.z), true);
            }
            case "wp:copy" -> {
                String t = (int) Math.floor(mc.player.getX()) + " " + (int) Math.floor(mc.player.getY()) + " " + (int) Math.floor(mc.player.getZ());
                mc.keyboardHandler.setClipboard(t);
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("[SniP] Copied " + t), true);
            }
            case "fullbright" -> {
                cfg.fullbright = !cfg.fullbright;
                say(mc, "Fullbright", cfg.fullbright);
            }
            case "screenshot" -> Modules.screenshot(mc);
            case "hudedit" -> mc.setScreen(new HudEditor());
            case "minimap" -> {
                cfg.mmOn = !cfg.mmOn;
                say(mc, "Minimap", cfg.mmOn);
            }
            case "refresh:sus" -> {
                for (Finder f : Finders.ALL) {
                    if (f.id.equals("sus-chunk-detector")) f.rescan();
                }
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("[SniP] Sus chunks refreshed"), true);
            }
            case "refresh:blocks" -> {
                BlockSearch.clear();
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("[SniP] Block finder refreshed"), true);
            }
            case "refresh:all" -> {
                Finders.ALL.forEach(Finder::rescan);
                BlockSearch.clear();
                Esp.clear();
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("[SniP] Everything refreshed"), true);
            }
            case "builder" -> {
                Builder.setRunning(!Builder.running());
                say(mc, "Auto Builder", Builder.running());
            }
            default -> {
                if (id.startsWith("emote:")) {
                    if (cfg.emotesOn) Emotes.start(mc, Integer.parseInt(id.substring(6)));
                } else if (id.startsWith("cmd:")) {
                    // typed and sent instantly, no chat screen
                    if (mc.getConnection() != null) mc.getConnection().sendCommand(id.substring(4));
                } else if (id.startsWith("preset")) {
                    int n = id.charAt(6) - '0';
                    if (mc.player != null) {
                        boolean ok = ConfigStore.load(n);
                        mc.player.displayClientMessage(Component.literal("[SniP] " + (ok ? "Loaded preset " + n : "Preset " + n + " is empty")), true);
                    }
                } else if (id.startsWith("finder:")) {
                    String fid = id.substring(7);
                    for (Finder f : Finders.ALL) {
                        if (f.id.equals(fid)) {
                            f.enabled = !f.enabled;
                            say(mc, f.title, f.enabled);
                        }
                    }
                }
            }
        }
    }
}
