package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Decides whether worn armor is drawn. Called from the two mixins. */
public final class ArmorHider {
    private ArmorHider() {}

    public static final String[] MODES = {"Off", "Only mine", "Everyone"};

    private static final Map<Object, Boolean> MINE = Collections.synchronizedMap(new WeakHashMap<>());
    /** How many times each hook has run, so the menu can say whether the hooks are working. */
    public static volatile long armorHits, markHits;

    public static void mark(LivingEntity entity, Object state) {
        markHits++;
        SnipConfig c = SnipClient.config;
        if (c == null || c.armorHide != 1) return;
        MINE.put(state, entity == Minecraft.getInstance().player);
    }

    public static boolean hide(Object state) {
        armorHits++;
        SnipConfig c = SnipClient.config;
        if (c == null) return false;
        if (c.armorHide == 2) return true;
        return c.armorHide == 1 && Boolean.TRUE.equals(MINE.get(state));
    }

    public static String status() {
        if (armorHits == 0) return "Waiting for a player wearing armor to be drawn (hook not triggered yet).";
        return "Armor hook active (" + armorHits + " calls)" + (markHits == 0 ? ", but the 'mine' hook is not active, so use Everyone." : ".");
    }
}
