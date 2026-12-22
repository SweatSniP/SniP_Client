package dev.snip;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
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

    public static final String[] IDS = {"fps", "coords", "health", "armor", "speed", "direction", "clock", "ping"};
    public static final String[] NAMES = {"FPS", "Coordinates", "Health", "Armor", "Speed", "Direction", "Clock", "Ping"};
    public static final int[] COLORS = {0xFFFFFF, 0xFF5555, 0xFFAA33, 0xFFE83C, 0x55FF77, 0x55E6FF, 0x6C8CFF, 0xFF66D9, 0xAAAAAA};

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("snip", "widgets"), (graphics, tracker) -> render(graphics));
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
            w.x = 4;
            w.y = 40 + i * 16;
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
            default: return "";
        }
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
        int tw = mc.font.width(label(id, mc)) + (w.bg ? 6 : 0);
        return new int[]{(int) (tw * s), (int) ((w.bg ? 13 : 9) * s)};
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
        } else {
            String t = label(id, mc);
            if (w.bg) {
                g.fill(0, 0, mc.font.width(t) + 6, 13, 0x66000000);
                g.drawString(mc.font, t, 3, 3, 0xFF000000 | w.color, w.shadow);
            } else {
                g.drawString(mc.font, t, 0, 0, 0xFF000000 | w.color, w.shadow);
            }
        }
        g.pose().popMatrix();
    }

    // ---------- main render ----------

    private static void render(GuiGraphics g) {
        SnipConfig cfg = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (cfg == null || mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (mc.screen instanceof SnipScreen || mc.screen instanceof HudEditor) return;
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
        Minimap.tick(mc, cfg);
    }

    public static void drawMinimap(GuiGraphics g, Minecraft mc, SnipConfig cfg, boolean preview) {
        Minimap.draw(g, mc, cfg, preview);
    }
}
