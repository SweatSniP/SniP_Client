package dev.snip;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Inventory search (Ctrl+F), shulker peek and enchantment descriptions. */
public final class ScreenTools {
    private ScreenTools() {}

    private static boolean searching;
    private static String query = "";

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
            searching = false;
            query = "";
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> allowKey(event.key(), event.modifiers()));
            ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> afterRender(cs, g, mx, my));
        });
        ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
            try {
                enchantLines(stack, lines);
            } catch (Throwable ignored) {
            }
        });
    }

    // ---------- keys ----------

    private static boolean allowKey(int key, int mods) {
        SnipConfig c = SnipClient.config;
        if (c == null || !c.invSearch) return true;
        boolean ctrl = (mods & 2) != 0; // GLFW_MOD_CONTROL
        if (ctrl && key == 70) { // F
            searching = !searching;
            if (searching) query = "";
            return false;
        }
        if (!searching) return true;
        if (key == 256) { // escape
            searching = false;
            query = "";
            return false;
        }
        if (key == 257 || key == 335) { // enter keeps the highlight but stops typing
            searching = false;
            return false;
        }
        if (key == 259) { // backspace
            if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
            return false;
        }
        if (key >= 65 && key <= 90 && query.length() < 30) query += (char) (key + 32);
        else if (key >= 48 && key <= 57 && query.length() < 30) query += (char) key;
        else if (key == 32 && query.length() < 30) query += ' ';
        else if (key == 45 && query.length() < 30) query += '_';
        return false; // while typing, nothing reaches the inventory
    }

    // ---------- drawing ----------

    private static int[] origin(AbstractContainerScreen<?> cs) {
        try {
            var acc = (dev.snip.mixin.ContainerAccess) cs;
            return new int[]{acc.snip$left(), acc.snip$top()};
        } catch (Throwable t) {
            int slots = cs.getMenu().slots.size();
            int imgH = slots == 46 ? 166 : 114 + Math.max(1, (slots - 36) / 9) * 18;
            return new int[]{(cs.width - 176) / 2, (cs.height - imgH) / 2};
        }
    }

    private static boolean matches(ItemStack st, String q) {
        if (st.isEmpty()) return false;
        if (st.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) return true;
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        if (path.replace('_', ' ').contains(q) || path.contains(q)) return true;
        ItemContainerContents cc = st.get(DataComponents.CONTAINER);
        if (cc != null) {
            NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
            cc.copyInto(list);
            for (ItemStack in : list) {
                if (!in.isEmpty() && matches(in, q)) return true;
            }
        }
        return false;
    }

    private static void afterRender(AbstractContainerScreen<?> cs, GuiGraphics g, int mx, int my) {
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (c == null) return;
        int[] o = origin(cs);
        List<Slot> slots = cs.getMenu().slots;
        int acc = c.accentRgb() & 0xFFFFFF;

        if (c.invSearch && (searching || !query.isEmpty())) {
            String q = query.toLowerCase(Locale.ROOT).trim();
            if (!q.isEmpty()) {
                for (Slot s : slots) {
                    int sx = o[0] + s.x, sy = o[1] + s.y;
                    if (matches(s.getItem(), q)) {
                        int col = 0xFF000000 | acc;
                        g.fill(sx - 1, sy - 1, sx + 17, sy, col);
                        g.fill(sx - 1, sy + 16, sx + 17, sy + 17, col);
                        g.fill(sx - 1, sy, sx, sy + 16, col);
                        g.fill(sx + 16, sy, sx + 17, sy + 16, col);
                    } else {
                        g.fill(sx, sy, sx + 16, sy + 16, 0xC0000000);
                    }
                }
            }
            String text = L.t("Search") + ": " + query + (searching && System.currentTimeMillis() / 400 % 2 == 0 ? "_" : "");
            int tw = Math.max(110, mc.font.width(text) + 12);
            int bx = cs.width / 2 - tw / 2, by = 6;
            g.fill(bx, by, bx + tw, by + 16, 0xE0101018);
            g.fill(bx, by + 15, bx + tw, by + 16, 0xFF000000 | acc);
            g.drawString(mc.font, text, bx + 6, by + 4, 0xFFFFFFFF, true);
            if (searching) g.drawString(mc.font, L.t("Enter: keep highlight  Esc: clear"), bx, by + 19, 0xFFAAAAAA, true);
        } else if (c.invSearch && cs.getMenu().slots.size() > 0 && System.currentTimeMillis() % 6000 < 2500) {
            // short reminder next to the title while no search is active
            g.drawString(mc.font, L.t("Ctrl+F: search"), 4, 4, 0x88FFFFFF, false);
        }

        // shulker peek
        if (c.shulkerPeek) {
            for (Slot s : slots) {
                int sx = o[0] + s.x, sy = o[1] + s.y;
                if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) {
                    peek(g, mc, cs, s.getItem(), mx, my, acc);
                    break;
                }
            }
        }
    }

    private static void peek(GuiGraphics g, Minecraft mc, AbstractContainerScreen<?> cs, ItemStack st, int mx, int my, int acc) {
        if (st.isEmpty()) return;
        ItemContainerContents cc = st.get(DataComponents.CONTAINER);
        if (cc == null) return;
        NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
        cc.copyInto(list);
        boolean any = false;
        for (ItemStack in : list) {
            if (!in.isEmpty()) {
                any = true;
                break;
            }
        }
        if (!any) return;
        int w = 9 * 18 + 8, h = 3 * 18 + 8;
        int x = Math.min(cs.width - w - 2, mx + 10), y = my - h - 4;
        if (y < 2) y = Math.min(cs.height - h - 2, my + 24);
        g.pose().pushMatrix();
        g.fill(x, y, x + w, y + h, 0xF0100C18);
        g.fill(x, y, x + w, y + 1, 0xFF000000 | acc);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF000000 | acc);
        g.fill(x, y, x + 1, y + h, 0xFF000000 | acc);
        g.fill(x + w - 1, y, x + w, y + h, 0xFF000000 | acc);
        for (int i = 0; i < 27; i++) {
            int ix = x + 4 + (i % 9) * 18, iy = y + 4 + (i / 9) * 18;
            g.fill(ix, iy, ix + 17, iy + 17, 0x33FFFFFF);
            ItemStack in = list.get(i);
            if (in.isEmpty()) continue;
            g.renderItem(in, ix + 1, iy + 1);
            g.renderItemDecorations(mc.font, in, ix + 1, iy + 1);
        }
        g.pose().popMatrix();
    }

    // ---------- enchantment descriptions ----------

    private static final Map<String, String> DESC = new HashMap<>();

    static {
        String[][] d = {
            {"protection", "Reduces most damage"}, {"fire_protection", "Reduces fire damage"},
            {"feather_falling", "Reduces fall damage"}, {"blast_protection", "Reduces explosion damage"},
            {"projectile_protection", "Reduces arrow damage"}, {"respiration", "Breathe longer underwater"},
            {"aqua_affinity", "Mine faster underwater"}, {"thorns", "Hurts attackers"},
            {"depth_strider", "Move faster underwater"}, {"frost_walker", "Freezes water you walk on"},
            {"binding_curse", "Cannot be taken off"}, {"soul_speed", "Faster on soul sand"},
            {"swift_sneak", "Sneak faster"}, {"sharpness", "More melee damage"},
            {"smite", "More damage to undead"}, {"bane_of_arthropods", "More damage to spiders"},
            {"knockback", "Pushes enemies back"}, {"fire_aspect", "Sets enemies on fire"},
            {"looting", "More mob drops"}, {"sweeping_edge", "Stronger sweep attacks"},
            {"efficiency", "Mine faster"}, {"silk_touch", "Mines blocks as they are"},
            {"unbreaking", "Lasts longer"}, {"fortune", "More drops from ores"},
            {"power", "More arrow damage"}, {"punch", "Arrows knock back"},
            {"flame", "Arrows set targets on fire"}, {"infinity", "Arrows are not used up"},
            {"luck_of_the_sea", "Better fishing loot"}, {"lure", "Fish bite faster"},
            {"loyalty", "Trident returns"}, {"impaling", "More damage to sea mobs"},
            {"riptide", "Launches you with water"}, {"channeling", "Calls lightning in storms"},
            {"multishot", "Shoots 3 arrows"}, {"quick_charge", "Reload faster"},
            {"piercing", "Arrows go through mobs"}, {"density", "More smash damage when falling"},
            {"breach", "Mace ignores armor"}, {"wind_burst", "Mace smash launches you up"},
            {"mending", "Repairs with XP"}, {"vanishing_curse", "Disappears on death"},
            {"lunge", "Spear attack launches you forward"},
        };
        for (String[] e : d) DESC.put(e[0], e[1]);
    }

    public static String[] descriptionKeys() {
        return DESC.values().toArray(new String[0]);
    }

    private static void enchantLines(ItemStack stack, List<Component> lines) {
        SnipConfig c = SnipClient.config;
        if (c == null || !c.enchDesc) return;
        ItemEnchantments ench = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments stored = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        addFor(ench, lines);
        addFor(stored, lines);
    }

    private static void addFor(ItemEnchantments ench, List<Component> lines) {
        for (var e : ench.entrySet()) {
            var holder = e.getKey();
            int lvl = e.getIntValue();
            var key = holder.unwrapKey();
            if (key.isEmpty()) continue;
            String ks = key.get().toString();
            int slash = ks.lastIndexOf('/');
            String path = ks.substring(slash + 1).replace("]", "").trim();
            if (path.contains(":")) path = path.substring(path.indexOf(':') + 1);
            String desc = DESC.get(path);
            if (desc == null) continue;
            String name = Enchantment.getFullname(holder, lvl).getString();
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).getString().equals(name)) {
                    lines.add(i + 1, Component.literal("  " + L.t(desc)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
                    break;
                }
            }
        }
    }
}
