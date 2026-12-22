package dev.snip;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Movable on-screen widgets (FPS, coordinates, armor, ...) and a customizable minimap. */
public final class Hud {
    private Hud() {}

    public static final String[] IDS = {"fps", "coords", "health", "armor", "speed", "direction", "clock", "ping",
        "keys", "cps", "potions", "biome", "nether", "light", "memory", "session", "target", "counts", "held",
        "hunger", "xp", "chunk", "slots", "worldtime", "players", "server", "armorhp", "angles",
        "watermark", "wmtext", "cpu", "gpu", "vram", "falldmg", "pearl", "stopwatch", "satbar", "pickups"};
    public static final String[] NAMES = {"FPS", "Coordinates", "Health", "Armor", "Speed", "Direction", "Clock", "Ping",
        "Keystrokes", "CPS", "Potion effects", "Biome", "Nether / Overworld coords", "Light level", "Memory", "Session time",
        "Looking at", "Totems / crystals / gapples", "Held item durability", "Hunger", "XP level", "Chunk", "Inventory slots",
        "World time", "Players online", "Server", "Armor durability", "Yaw / pitch",
        "SniP logo", "SniP text", "CPU", "GPU", "VRAM", "Fall damage", "Ender pearl cooldown", "Stopwatch", "Saturation bar", "Item pickups"};
    public static final int[] COLORS = {0xFFFFFF, 0xFF5555, 0xFFAA33, 0xFFE83C, 0x55FF77, 0x55E6FF, 0x6C8CFF, 0xFF66D9, 0xAAAAAA};

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("snip", "widgets"), (graphics, tracker) -> render(graphics, tracker));
    }

    // ---------- widgets ----------

    public static SnipConfig.Widget widget(SnipConfig cfg, String id) {
        SnipConfig.Widget w = cfg.widgets.get(id);
        if (w == null) {
            int i = 0;
            for (int k = 0; k < IDS.length; k++) {
                if (IDS[k].equals(id)) i = k;
            }
            w = new SnipConfig.Widget();
            w.on = id.equals("fps") || id.equals("coords");
            w.x = 4 + (i / 12) * 118;
            w.y = 40 + (i % 12) * 14;
            cfg.widgets.put(id, w);
        }
        return w;
    }

    public static String label(String id, Minecraft mc) {
        if (mc.player == null) return NAMES[indexOf(id)];
        switch (id) {
            case "fps": return mc.getFps() + " FPS";
            case "coords": return String.format("XYZ %d %d %d", (int) Math.floor(mc.player.getX()),
                (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()));
            case "health": {
                float hp = mc.player.getHealth(), ab = mc.player.getAbsorptionAmount();
                return String.format(Locale.ROOT, "HP %.1f%s", hp, ab > 0 ? String.format(Locale.ROOT, " +%.1f", ab) : "");
            }
            case "speed": return String.format(Locale.ROOT, "%.1f b/s", mc.player.getDeltaMovement().horizontalDistance() * 20.0);
            case "direction": {
                String n = mc.player.getDirection().getName();
                return n.substring(0, 1).toUpperCase(Locale.ROOT) + n.substring(1)
                    + String.format(Locale.ROOT, " (%d)", Math.floorMod((int) mc.player.getYRot(), 360));
            }
            case "clock": return LocalTime.now().format(CLOCK);
            case "ping": {
                int ms = 0;
                if (mc.getConnection() != null) {
                    PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                    if (info != null) ms = info.getLatency();
                }
                return ms + " ms";
            }
            case "cps": return "CPS " + cps(leftClicks) + " | " + cps(rightClicks);
            case "potions": {
                StringBuilder sb = new StringBuilder();
                for (net.minecraft.world.effect.MobEffectInstance e : mc.player.getActiveEffects()) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(e.getEffect().value().getDisplayName().getString());
                    if (e.getAmplifier() > 0) sb.append(' ').append(e.getAmplifier() + 1);
                    sb.append("  ");
                    if (e.isInfiniteDuration()) sb.append("inf");
                    else sb.append(String.format(Locale.ROOT, "%d:%02d", e.getDuration() / 1200, e.getDuration() / 20 % 60));
                }
                return sb.length() == 0 ? "No effects" : sb.toString();
            }
            case "biome": {
                try {
                    String t = String.valueOf(mc.level.getBiome(mc.player.blockPosition()).unwrapKey().orElse(null));
                    int sl = t.lastIndexOf('/');
                    if (sl >= 0) t = t.substring(sl + 1);
                    t = t.replace("]", "").trim();
                    int co = t.indexOf(':');
                    if (co >= 0) t = t.substring(co + 1);
                    StringBuilder out = new StringBuilder();
                    for (String part : t.split("_")) {
                        if (part.isEmpty()) continue;
                        if (out.length() > 0) out.append(' ');
                        out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                    }
                    return out.toString();
                } catch (Throwable ex) {
                    return "Biome ?";
                }
            }
            case "nether": {
                String dim = Modules.dimName(mc);
                int bx = (int) Math.floor(mc.player.getX()), bz = (int) Math.floor(mc.player.getZ());
                if (dim.equals("overworld")) return "Nether " + (bx >> 3) + " " + (bz >> 3);
                if (dim.equals("the_nether")) return "Overworld " + (bx * 8) + " " + (bz * 8);
                return dim;
            }
            case "light": {
                BlockPos p = mc.player.blockPosition();
                int bl = mc.level.getBrightness(LightLayer.BLOCK, p), sk = mc.level.getBrightness(LightLayer.SKY, p);
                return "Light " + bl + " (sky " + sk + ")" + (bl == 0 ? "  mobs can spawn" : "");
            }
            case "memory": {
                Runtime rt = Runtime.getRuntime();
                long used = (rt.totalMemory() - rt.freeMemory()) >> 20, max = rt.maxMemory() >> 20;
                return "RAM " + used + "/" + max + " MB";
            }
            case "session": {
                long sec = (System.currentTimeMillis() - joinMs) / 1000;
                return sec >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60)
                    : String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
            }
            case "target": {
                HitResult hr = mc.hitResult;
                if (hr instanceof BlockHitResult bh && hr.getType() == HitResult.Type.BLOCK) {
                    BlockPos bp = bh.getBlockPos();
                    String nm = mc.level.getBlockState(bp).getBlock().getName().getString();
                    return nm + String.format(Locale.ROOT, "  %.1fm", Math.sqrt(mc.player.distanceToSqr(Vec3.atCenterOf(bp))));
                }
                if (hr instanceof EntityHitResult eh && hr.getType() == HitResult.Type.ENTITY) return eh.getEntity().getName().getString();
                return "Nothing";
            }
            case "counts":
                return "Totems " + count(mc, Items.TOTEM_OF_UNDYING) + "  Crystals " + count(mc, Items.END_CRYSTAL)
                    + "  Gapples " + (count(mc, Items.GOLDEN_APPLE) + count(mc, Items.ENCHANTED_GOLDEN_APPLE))
                    + "  Pearls " + count(mc, Items.ENDER_PEARL);
            case "held": {
                ItemStack st = mc.player.getMainHandItem();
                if (st.isEmpty()) return "Empty hand";
                String nm = st.getHoverName().getString();
                if (!st.isDamageableItem()) return nm;
                return nm + "  " + (st.getMaxDamage() - st.getDamageValue()) + "/" + st.getMaxDamage();
            }
            case "hunger":
                return "Food " + mc.player.getFoodData().getFoodLevel() + "  Sat " + String.format(Locale.ROOT, "%.1f", mc.player.getFoodData().getSaturationLevel());
            case "xp": return "XP level " + mc.player.experienceLevel;
            case "chunk": return "Chunk " + mc.player.chunkPosition().x + " " + mc.player.chunkPosition().z;
            case "slots": {
                int used = 0;
                for (int i = 0; i < 36; i++) {
                    if (!mc.player.getInventory().getItem(i).isEmpty()) used++;
                }
                return "Inventory " + used + "/36";
            }
            case "worldtime": {
                long dt = mc.level.getDayTime();
                long ticks = dt % 24000L;
                int hour = (int) ((ticks / 1000 + 6) % 24), min = (int) (ticks % 1000 * 60 / 1000);
                return String.format(Locale.ROOT, "Day %d  %02d:%02d", dt / 24000L, hour, min);
            }
            case "players": {
                int n = mc.getConnection() == null ? 1 : mc.getConnection().getOnlinePlayers().size();
                return n + " online";
            }
            case "server": {
                net.minecraft.client.multiplayer.ServerData sd = mc.getCurrentServer();
                return sd == null ? "Singleplayer" : sd.ip;
            }
            case "armorhp": {
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                String[] nm = {"Helmet", "Chest", "Legs", "Boots"};
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 4; i++) {
                    ItemStack st = mc.player.getItemBySlot(slots[i]);
                    if (st.isEmpty() || !st.isDamageableItem()) continue;
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(nm[i]).append(' ').append(100 * (st.getMaxDamage() - st.getDamageValue()) / st.getMaxDamage()).append('%');
                }
                return sb.length() == 0 ? "No armor" : sb.toString();
            }
            case "wmtext": return "SniP Client 5.1";
            case "cpu": {
                Sys.ensureRunning();
                return Sys.cpuGame < 0 ? "CPU ..." : "CPU " + Sys.cpuGame + "% (all " + Sys.cpuTotal + "%)";
            }
            case "gpu": {
                Sys.ensureRunning();
                return Sys.gpuLoad < 0 ? "GPU n/a (NVIDIA only)" : "GPU " + Sys.gpuLoad + "%  " + Sys.gpuName;
            }
            case "vram": {
                Sys.ensureRunning();
                return Sys.vramTotalMb < 0 ? "VRAM n/a (NVIDIA only)"
                    : String.format(Locale.ROOT, "VRAM %.1f / %.1f GB", Sys.vramUsedMb / 1024.0, Sys.vramTotalMb / 1024.0);
            }
            case "falldmg": {
                float fd = mc.player.fallDistance;
                if (fd <= 3 || mc.player.onGround()) return "Fall damage: none";
                var jb = mc.player.getEffect(net.minecraft.world.effect.MobEffects.JUMP_BOOST);
                int dmg = Mth.ceil(fd - 3.0f - (jb == null ? 0 : jb.getAmplifier() + 1));
                if (dmg <= 0) return "Fall damage: none";
                return String.format(Locale.ROOT, "Fall damage: -%.1f hearts%s", dmg / 2.0, dmg >= mc.player.getHealth() ? "  (deadly!)" : "");
            }
            case "pearl": {
                float pct = mc.player.getCooldowns().getCooldownPercent(new ItemStack(Items.ENDER_PEARL), 0f);
                return pct <= 0 ? "Pearl: ready" : String.format(Locale.ROOT, "Pearl: %.1fs", pct * 1.0);
            }
            case "stopwatch": {
                long ms = swMs();
                return String.format(Locale.ROOT, "%02d:%02d.%d %s", ms / 60000, ms / 1000 % 60, ms / 100 % 10, swRun ? "" : (ms == 0 ? "" : "(stopped)"));
            }
            case "angles":
                return String.format(Locale.ROOT, "Yaw %.1f  Pitch %.1f", Mth.wrapDegrees(mc.player.getYRot()), mc.player.getXRot());
            default: return "";
        }
    }

    // ---------- small state ----------

    private static boolean swRun;
    private static long swStart, swBase;

    private static long swMs() {
        return swBase + (swRun ? System.currentTimeMillis() - swStart : 0);
    }

    public static void stopwatchToggle() {
        if (swRun) {
            swBase = swMs();
            swRun = false;
        } else {
            swStart = System.currentTimeMillis();
            swRun = true;
        }
    }

    public static void stopwatchReset() {
        swBase = 0;
        swStart = System.currentTimeMillis();
    }

    /** True while the HUD editor is open, so empty widgets still show something to drag. */
    public static boolean editing;
    private static final Identifier WATERMARK = Identifier.fromNamespaceAndPath("snip", "textures/gui/watermark.png");

    private static long joinMs = System.currentTimeMillis();
    private static Object lastLevel;
    private static boolean wasLeft, wasRight;
    private static final java.util.ArrayDeque<Long> leftClicks = new java.util.ArrayDeque<>();
    private static final java.util.ArrayDeque<Long> rightClicks = new java.util.ArrayDeque<>();

    private static int cps(java.util.ArrayDeque<Long> q) {
        long now = System.currentTimeMillis();
        while (!q.isEmpty() && now - q.peekFirst() > 1000) q.pollFirst();
        return q.size();
    }

    private static int count(Minecraft mc, net.minecraft.world.item.Item item) {
        int n = 0;
        var inv = mc.player.getInventory();
        int size = inv.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) n += st.getCount();
        }
        if (size <= 40 && mc.player.getOffhandItem().is(item)) n += mc.player.getOffhandItem().getCount();
        return n;
    }

    private static void key(GuiGraphics g, Minecraft mc, SnipConfig.Widget w, String label, int x, int y, int bw, int bh, boolean down) {
        g.fill(x, y, x + bw, y + bh, down ? (0xAA000000 | w.color) : 0x66000000);
        int tc = down ? 0xFF000000 : (0xFF000000 | w.color);
        g.drawString(mc.font, label, x + (bw - mc.font.width(label)) / 2, y + (bh - 8) / 2 + 1, tc, false);
    }

    private static void drawKeys(GuiGraphics g, Minecraft mc, SnipConfig.Widget w) {
        var o = mc.options;
        boolean live = mc.player != null;
        key(g, mc, w, "W", 19, 0, 18, 18, live && o.keyUp.isDown());
        key(g, mc, w, "A", 0, 19, 18, 18, live && o.keyLeft.isDown());
        key(g, mc, w, "S", 19, 19, 18, 18, live && o.keyDown.isDown());
        key(g, mc, w, "D", 38, 19, 18, 18, live && o.keyRight.isDown());
        key(g, mc, w, "SPACE", 0, 38, 56, 11, live && o.keyJump.isDown());
        key(g, mc, w, "LMB " + (live ? cps(leftClicks) : 0), 0, 50, 28, 17, live && o.keyAttack.isDown());
        key(g, mc, w, "RMB " + (live ? cps(rightClicks) : 0), 29, 50, 28, 17, live && o.keyUse.isDown());
    }

    private static int pickRows() {
        return Feedback.PICKS.isEmpty() ? (editing ? 3 : 0) : Math.min(6, Feedback.PICKS.size());
    }

    private static void drawPicks(GuiGraphics g, Minecraft mc, SnipConfig.Widget w) {
        long now = System.currentTimeMillis();
        if (Feedback.PICKS.isEmpty()) {
            if (!editing) return;
            String[] demo = {"+12 Cobblestone", "+1 Diamond", "+3 Golden Apple"};
            net.minecraft.world.item.Item[] its = {Items.COBBLESTONE, Items.DIAMOND, Items.GOLDEN_APPLE};
            for (int i = 0; i < 3; i++) {
                g.renderItem(new ItemStack(its[i]), 0, i * 18);
                g.drawString(mc.font, demo[i], 20, i * 18 + 5, 0xFF000000 | w.color, w.shadow);
            }
            return;
        }
        int row = 0;
        for (Feedback.Pick p : Feedback.PICKS) {
            long age = now - p.at();
            int a = age > 2200 ? (int) Math.max(0, 255 - (age - 2200) * 255 / 600) : 255;
            if (a < 8) continue;
            int y = row++ * 18;
            if (w.bg) g.fill(0, y, 130, y + 17, ((a / 3) << 24));
            g.renderItem(p.stack(), 0, y);
            String t = "+" + p.count() + " " + p.stack().getHoverName().getString();
            if (t.length() > 24) t = t.substring(0, 23) + ".";
            g.drawString(mc.font, t, 20, y + 5, (a << 24) | (w.color & 0xFFFFFF), w.shadow);
        }
    }

    private static void drawSat(GuiGraphics g, Minecraft mc, SnipConfig.Widget w) {
        float food = mc.player == null ? 20 : mc.player.getFoodData().getFoodLevel();
        float sat = mc.player == null ? 5 : mc.player.getFoodData().getSaturationLevel();
        if (w.bg) g.fill(0, 0, 84, 16, 0x66000000);
        g.fill(2, 2, 82, 6, 0xFF2A1A0A);
        g.fill(2, 2, 2 + (int) (80 * food / 20f), 6, 0xFFB8742E);
        g.fill(2, 9, 82, 13, 0xFF2A2408);
        g.fill(2, 9, 2 + (int) (80 * Math.min(20f, sat) / 20f), 13, 0xFFFFD83C);
        g.drawString(mc.font, String.format(Locale.ROOT, "%.1f", sat), 86, 4, 0xFF000000 | w.color, w.shadow);
    }

    private static int indexOf(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) return i;
        }
        return 0;
    }

    /** Size in GUI pixels of a widget, after its scale. */
    public static int[] size(Minecraft mc, SnipConfig.Widget w, String id) {
        float s = w.scale / 100f;
        if (id.equals("armor")) return new int[]{(int) (4 * 18 * s), (int) (18 * s)};
        if (id.equals("keys")) return new int[]{(int) (57 * s), (int) (68 * s)};
        if (id.equals("watermark")) return new int[]{(int) (64 * s), (int) (64 * s)};
        if (id.equals("satbar")) return new int[]{(int) (84 * s), (int) (16 * s)};
        if (id.equals("pickups")) return new int[]{(int) (130 * s), (int) (Math.max(1, pickRows()) * 18 * s)};
        String[] lines = label(id, mc).split("\n");
        int tw = 0;
        for (String ln : lines) tw = Math.max(tw, mc.font.width(ln));
        tw += w.bg ? 6 : 0;
        int th = lines.length * 10 - 1 + (w.bg ? 4 : 0);
        return new int[]{(int) (tw * s), (int) (th * s)};
    }

    public static void drawWidget(GuiGraphics g, Minecraft mc, SnipConfig.Widget w, String id) {
        float s = w.scale / 100f;
        g.pose().pushMatrix();
        g.pose().translate((float) w.x, (float) w.y);
        g.pose().scale(s, s);
        if (id.equals("armor")) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            if (w.bg) g.fill(0, 0, 4 * 18, 18, 0x66000000);
            for (int i = 0; i < 4; i++) {
                ItemStack st = mc.player == null ? ItemStack.EMPTY : mc.player.getItemBySlot(slots[i]);
                if (st.isEmpty()) continue;
                g.renderItem(st, i * 18 + 1, 1);
                g.renderItemDecorations(mc.font, st, i * 18 + 1, 1);
            }
        } else if (id.equals("keys")) {
            drawKeys(g, mc, w);
        } else if (id.equals("watermark")) {
            g.blit(RenderPipelines.GUI_TEXTURED, WATERMARK, 0, 0, 0f, 0f, 64, 64, 64, 64);
        } else if (id.equals("satbar")) {
            drawSat(g, mc, w);
        } else if (id.equals("pickups")) {
            drawPicks(g, mc, w);
        } else {
            String[] lines = label(id, mc).split("\n");
            int tw = 0;
            for (String ln : lines) tw = Math.max(tw, mc.font.width(ln));
            if (w.bg) g.fill(0, 0, tw + 6, lines.length * 10 + 3, 0x66000000);
            for (int i = 0; i < lines.length; i++) {
                g.drawString(mc.font, lines[i], w.bg ? 3 : 0, (w.bg ? 3 : 0) + i * 10, 0xFF000000 | w.color, w.shadow);
            }
        }
        g.pose().popMatrix();
    }

    // ---------- main render ----------

    private static void render(GuiGraphics g, net.minecraft.client.DeltaTracker tracker) {
        SnipConfig cfg = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (cfg == null || mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (mc.screen instanceof SnipScreen || mc.screen instanceof HudEditor) return;
        Feedback.render(g, mc, cfg, tracker);
        if (!cfg.hudMaster) return;

        for (String id : IDS) {
            SnipConfig.Widget w = widget(cfg, id);
            if (w.on) drawWidget(g, mc, w, id);
        }
        if (cfg.mmOn) drawMinimap(g, mc, cfg, false);

        if (cfg.deathHud && Modules.deathHere(mc, cfg)) {
            double d = Math.sqrt(mc.player.distanceToSqr(cfg.deathX, cfg.deathY, cfg.deathZ));
            g.drawString(mc.font, String.format("Last death: %d, %d, %d  (%dm)", (int) cfg.deathX, (int) cfg.deathY, (int) cfg.deathZ, (int) d),
                6, g.guiHeight() - 40, 0xFFFF6B6B, true);
        }
    }

    // ---------- minimap ----------

    public static int mapX(GuiGraphics g, SnipConfig cfg) {
        return cfg.mmX < 0 ? g.guiWidth() - cfg.mmSize - 4 : cfg.mmX;
    }

    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            if (mc.level != null) joinMs = System.currentTimeMillis();
        }
        if (mc.player != null && mc.screen == null) {
            boolean l = mc.options.keyAttack.isDown(), r = mc.options.keyUse.isDown();
            long now = System.currentTimeMillis();
            if (l && !wasLeft) leftClicks.addLast(now);
            if (r && !wasRight) rightClicks.addLast(now);
            wasLeft = l;
            wasRight = r;
        }
        Feedback.tick(mc, cfg);
        Minimap.tick(mc, cfg);
    }

    public static void drawMinimap(GuiGraphics g, Minecraft mc, SnipConfig cfg, boolean preview) {
        Minimap.draw(g, mc, cfg, preview);
    }
}
