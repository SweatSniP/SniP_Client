package dev.snip;

import java.util.Set;

/** Block-id helpers. Ids are the registry path, e.g. "chest" or "red_bed". */
public final class Ids {
    private Ids() {}

    private static final Set<String> REDSTONE = Set.of(
        "repeater", "comparator", "observer", "piston", "sticky_piston", "redstone_lamp",
        "redstone_wire", "redstone_torch", "redstone_wall_torch", "lever", "target",
        "daylight_detector", "note_block", "slime_block", "honey_block", "dispenser", "dropper"
    );
    private static final Set<String> WORKSTATION = Set.of(
        "crafting_table", "enchanting_table", "anvil", "chipped_anvil", "damaged_anvil",
        "brewing_stand", "smithing_table", "grindstone", "stonecutter", "beacon"
    );
    private static final Set<String> BUILDING = Set.of(
        "bricks", "quartz_block", "smooth_quartz", "quartz_pillar", "smooth_stone",
        "polished_andesite", "polished_diorite", "polished_granite"
    );

    public static boolean storage(String id) {
        return id.equals("chest") || id.equals("trapped_chest") || id.equals("barrel")
            || id.equals("ender_chest") || id.endsWith("shulker_box");
    }
    public static boolean smelter(String id) {
        return id.equals("furnace") || id.equals("blast_furnace") || id.equals("smoker") || id.equals("hopper");
    }
    public static boolean bed(String id) { return id.endsWith("_bed"); }
    public static boolean sign(String id) { return id.endsWith("_sign"); }
    public static boolean glass(String id) { return id.endsWith("glass") || id.endsWith("glass_pane"); }
    public static boolean wool(String id) { return id.endsWith("_wool"); }
    public static boolean concrete(String id) { return id.endsWith("_concrete"); }
    public static boolean building(String id) { return BUILDING.contains(id); }
    public static boolean redstone(String id) { return REDSTONE.contains(id); }
    public static boolean workstation(String id) { return WORKSTATION.contains(id); }
    public static boolean portal(String id) { return id.equals("nether_portal"); }
    public static boolean obsidian(String id) { return id.equals("obsidian"); }
    public static boolean farm(String id) {
        return id.equals("farmland") || id.equals("composter") || id.equals("hay_block")
            || id.equals("wheat") || id.equals("carrots") || id.equals("potatoes") || id.equals("beetroots");
    }
    public static boolean light(String id) {
        return id.equals("lantern") || id.equals("soul_lantern") || id.equals("glowstone")
            || id.equals("sea_lantern") || id.equals("jack_o_lantern") || id.equals("torch")
            || id.equals("wall_torch") || id.equals("soul_torch");
    }
}
