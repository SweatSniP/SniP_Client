package dev.snip;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SnipConfig {
    public static class Widget {
        public boolean on;
        public int x, y;
        public int scale = 100;     // percent
        public int color = 0xFFFFFF;
        public boolean shadow = true;
        public boolean bg = false;
    }

    public static class State {
        public boolean enabled;
        public int threshold;
        public boolean tracer = true;
        public int range = 32;
    }

    // general
    public boolean chatAlerts = true;
    public int budgetMs = 3;       // total scan time per tick, shared by everything that scans

    // visuals
    public boolean showBoxes = true;
    public int boxAlpha = 25;      // percent
    public boolean hud = true;
    public boolean tracers = true;
    public int tracerAlpha = 50;   // percent
    public int tracerWidth = 2;    // 1..5
    public int maxDraw = 2500;     // max boxes per source; every drawn box also gets a tracer

    // window / theme
    public int accentR = 230, accentG = 57, accentB = 70;
    public boolean rainbowAccent = false;
    public int uiAlpha = 95;       // percent
    public int corner = 2;         // old setting, no longer used
    public int radiusWin = 12;     // window corner radius in pixels (0..40)
    public int radiusCtl = 6;      // button / card corner radius in pixels (0..20)
    public int cornerStyle = 0;    // 0 round, 1 chamfer, 2 square
    public int cornerMask = 15;    // which corners are shaped: TL=1 TR=2 BL=4 BR=8
    public int outlineThick = 1;
    public int logoStyle = 0;      // 0 pixel, 1 neon, 2 rainbow
    public int logoScale = 3;      // 2..4
    public int logoFont = 0;       // 0 slanted, 1 upright, 2 wide
    public int tabLayout = 0;      // 0 = tabs on the left, 1 = tabs on top
    public boolean winSaved = false;
    public int winX = 0, winY = 0, winW = 560, winH = 330;
    public int uiScale = 0;        // 0 = fit the screen automatically, else percent
    public boolean blurBg = false; // blur the game behind the windows
    public String presetName = "";

    // background
    public int bgType = 0;
    public int bgR1 = 18, bgG1 = 20, bgB1 = 36;
    public int bgR2 = 10, bgG2 = 11, bgB2 = 20;
    public int bgScale = 16;
    public int bgSpeed = 4;

    // esp
    public boolean espEnabled = false;
    public boolean espTracers = true;
    public int espRange = 128;     // blocks
    public Map<String, Boolean> espCats = new HashMap<>();

    // block finder
    public boolean blockFinderEnabled = false;
    public boolean blockTracers = true;
    public int blockRange = 12;    // chunks
    public List<String> blocks = new ArrayList<>();

    // freecam
    public int freecamSpeed = 12;  // blocks per second

    // crosshair
    public boolean xhEnabled = false;
    public int xhShape = 0;
    public int xhLength = 6;
    public int xhThick = 2;
    public int xhGap = 3;
    public boolean xhDot = false;
    public int xhDotSize = 2;
    public int xhR = 255, xhG = 255, xhB = 255;
    public int xhAlpha = 100;
    public boolean xhRainbow = false;
    public int xhRainbowSpeed = 5;
    public boolean xhOutline = true;
    public int xhOutlineSize = 1;
    public boolean xhDynamic = false;
    public int xhSpread = 6;
    public boolean xhEntity = true;
    public int xhEntColor = 0;
    public int xhOffX = 0, xhOffY = 0;
    public boolean xhInvert = false;   // colours are inverted against whatever is behind the crosshair
    public boolean xhTop = true, xhBottom = true, xhLeft = true, xhRight = true;
    // v5 extras: -1 means "same as the main setting"
    public int xhLenT = -1, xhLenB = -1, xhLenL = -1, xhLenR = -1;
    public int xhGapX = -1, xhGapY = -1;
    public int xhThickH = -1, xhThickV = -1;
    public boolean xhRing = false;
    public int xhRingRadius = 10, xhRingThick = 1;
    public boolean xhDotCircle = false, xhDotCustom = false;
    public int xhDotR = 255, xhDotG = 60, xhDotB = 60;
    public int xhOutR = 0, xhOutG = 0, xhOutB = 0;
    public boolean xhShadow = false;
    public boolean xhPulse = false;
    public int xhPulseSpeed = 5, xhPulseAmt = 3;
    public int xhScale = 100, xhRotate = 0;

    // sus chunk detector
    public boolean susDeepOnly = false; // ignore anything near the surface, look only underground

    // quality of life
    public int armorHide = 0;          // 0 off, 1 only my armor, 2 everyone
    public boolean fullbright = false;
    public boolean zoomEnabled = true;
    public int zoomStrength = 40;       // tenths: 40 = 4.0x
    public boolean zoomSmooth = true;
    public boolean zoomSens = true;     // lower mouse sensitivity while zoomed
    public boolean zoomScroll = true;   // mouse wheel changes zoom while zooming
    public boolean deathPos = true;
    public boolean deathChat = true;
    public boolean deathTracer = true;
    public boolean deathHud = true;
    public double deathX, deathY, deathZ;
    public String deathDim = "";
    public boolean hasDeath = false;
    public boolean wpShow = true;

    // ---- v5.1 ----
    public int lang = 0;
    // sounds: 0 menu click, 1 toggle, 2 hit, 3 kill, 4 low health, 5 pickup
    public boolean sndOn = true;
    public int sndVol = 70;
    public boolean[] sndEn = {true, true, true, true, true, false};
    public int[] sndSel = {0, 3, 8, 7, 9, 5};
    public int[] sndPitch = {100, 100, 100, 100, 100, 120};
    // menu effects
    public boolean fxRipple = true, fxGlow = true;
    public int fxGlowSize = 40;
    // combat feedback
    public boolean hitMarker = true;
    public int hmStyle = 0, hmSize = 6, hmTime = 300, hmColor = 0xFFFFFF, hmKillColor = 0xFF4040;
    public boolean lowHp = true;
    public int lowHpAt = 6;
    public boolean dmgTint = true;
    public int dmgColor = 0xFF2020, dmgAlpha = 45, dmgTime = 350;
    // block outline
    public boolean boOn = false, boRainbow = false, boPulse = false;
    public int boStyle = 0, boColor = 0x55FFFF, boAlpha = 90, boThick = 3;
    // small helpers
    public boolean tntTimer = true, portalScreens = true, hotbarStop = false;
    public boolean invSearch = true, shulkerPeek = true, enchDesc = true;
    public int fireLow = 0;
    // minimap extras
    public boolean mmRotate = false, mmEnts = true, mmGrid = false, mmWps = true, mmSwapRB = false;
    // 3D cosmetics (drawn only for you)
    public boolean cos3d = false;
    public int cosHat = 0, cosFace = 0, cosPet = 0, cosPetSide = 0, cosCape = 0, cosRing = 0;
    public int cosColA = 0xFFD54A, cosColB = 0xFF6EC7;
    public java.util.List<Wp> waypoints = new ArrayList<>();

    public static class Wp {
        public String name = "WP";
        public double x, y, z;
        public String dim = "overworld";
    }
    public boolean shotOnDeath = false;

    // spotify / emotes / cosmetics / routes / textures
    public boolean emotesOn = true;
    public boolean cosOn = false, cosHalo = true, cosWings = false, cosOrbs = false, cosTrail = false, cosAura = false;
    public boolean cosThirdOnly = true;
    public int cosParticle = 0, cosDensity = 3, cosSize = 5, cosSpeed = 5;
    public boolean routeShow = true;
    public int routeSpeed = 1;
    public int texMode = 0, texR = 255, texG = 120, texB = 0, texStrength = 80;
    public List<String> texEnts = new ArrayList<>();
    public int modCat = 0;

    // hud
    public boolean hudMaster = true;
    public Map<String, Widget> widgets = new HashMap<>();
    public boolean mmOn = false;
    public int mmX = -1, mmY = 4;       // x = -1 means "top right"
    public int mmSize = 96;
    public int mmZoom = 1;              // old setting, no longer used
    public int mmLevel = 4;             // 1 (closest) .. 7, see Minimap.LEVEL_NAMES
    public int mmMode = 0;              // 0 auto (cave view when underground), 1 surface, 2 cave
    public int mmRound = 4;             // corner radius of the square map
    public boolean mmCoords = true;     // coordinates under the map
    public int mmShape = 0;             // 0 square, 1 circle
    public boolean mmBorder = true;
    public int mmAlpha = 90;
    public boolean mmFinds = true;
    public boolean mmPlayers = true;

    // combat
    public boolean autoTotem = false;
    public int totemDelay = 1;      // ticks between swaps
    public int totemHealth = 0;     // 0 = keep a totem in the offhand all the time, else only at/below this health
    public boolean autoCrystal = false;
    public int crystalPlaceDelay = 2;
    public int crystalBreakDelay = 2;
    public int crystalRange = 10;   // target search range (blocks)
    public int crystalMinHealth = 6;
    public int crystalSelfDist = 3; // never place/break closer than this to yourself
    public boolean crystalSwitch = true;

    // builder
    public boolean builderGhost = true;
    public int builderDelay = 4;    // ticks between placements
    public int builderReach = 45;   // tenths of a block
    public int bShape = 0;
    public int bBlock = 0;
    public int bSizeX = 9, bSizeY = 5, bSizeZ = 9;
    public int bOffX = 0, bOffY = 0, bOffZ = 0;
    public int bRot = 0;

    // hotkeys: action id -> GLFW key code (-1 = unbound)
    public Map<String, Integer> binds = new HashMap<>();

    public Map<String, State> finders = new HashMap<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("snip-client.json");
    }

    public boolean espOn(Esp.Cat c) {
        return espCats.getOrDefault(c.name(), true);
    }

    public void toggleEsp(Esp.Cat c) {
        espCats.put(c.name(), !espOn(c));
    }

    public int bindOf(String action) {
        Integer k = binds.get(action);
        return k != null ? k : Hotkeys.defaultKey(action);
    }

    public int accentRgb() {
        return 0xFF000000 | (Colors.clamp(accentR) << 16) | (Colors.clamp(accentG) << 8) | Colors.clamp(accentB);
    }

    public void syncFinders() {
        finders.clear();
        for (Finder f : Finders.ALL) {
            State s = new State();
            s.enabled = f.enabled;
            s.threshold = f.threshold;
            s.tracer = f.tracer;
            s.range = f.range;
            finders.put(f.id, s);
        }
    }

    /** Reset the look of the window (theme, accent, background, layout) to the defaults. */
    public void resetAppearance() {
        SnipConfig d = new SnipConfig();
        accentR = d.accentR; accentG = d.accentG; accentB = d.accentB; rainbowAccent = d.rainbowAccent;
        uiAlpha = d.uiAlpha; radiusWin = d.radiusWin; radiusCtl = d.radiusCtl; cornerStyle = d.cornerStyle;
        cornerMask = d.cornerMask; outlineThick = d.outlineThick; logoStyle = d.logoStyle; logoScale = d.logoScale; logoFont = d.logoFont;
        tabLayout = d.tabLayout; winW = d.winW; winH = d.winH;
        bgType = d.bgType; bgR1 = d.bgR1; bgG1 = d.bgG1; bgB1 = d.bgB1;
        bgR2 = d.bgR2; bgG2 = d.bgG2; bgB2 = d.bgB2; bgScale = d.bgScale; bgSpeed = d.bgSpeed;
    }

    public static String toJson(SnipConfig c) {
        c.syncFinders();
        return GSON.toJson(c);
    }

    public static SnipConfig fromJson(String json) {
        try {
            SnipConfig c = GSON.fromJson(json, SnipConfig.class);
            if (c == null) return null;
            if (c.finders == null) c.finders = new HashMap<>();
            if (c.espCats == null) c.espCats = new HashMap<>();
            if (c.binds == null) c.binds = new HashMap<>();
            if (c.widgets == null) c.widgets = new HashMap<>();
            if (c.texEnts == null) c.texEnts = new ArrayList<>();
            if (c.blocks == null) c.blocks = new ArrayList<>();
            if (c.waypoints == null) c.waypoints = new ArrayList<>();
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    public static SnipConfig load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                SnipConfig c = fromJson(Files.readString(p));
                if (c != null) return c;
            }
        } catch (Exception e) {
            System.err.println("[SniP] Could not read config, using defaults: " + e);
        }
        return new SnipConfig();
    }

    public void save() {
        try {
            Files.writeString(path(), toJson(this));
        } catch (Exception e) {
            System.err.println("[SniP] Could not save config: " + e);
        }
    }
}
