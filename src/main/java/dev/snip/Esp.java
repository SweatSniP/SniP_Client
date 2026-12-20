package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.List;

/** Exact per-block outlines for storage and other interesting block entities. Refreshes once a second. */
public final class Esp {
    private Esp() {}

    public enum Cat {
        CHESTS("Chests", 255, 170, 0),
        BARRELS("Barrels", 200, 140, 60),
        SHULKERS("Shulker boxes", 200, 80, 255),
        ENDER("Ender chests", 150, 0, 200),
        FURNACES("Furnaces", 255, 120, 60),
        HOPPERS("Hoppers/dispensers", 160, 160, 170),
        SPAWNERS("Spawners", 255, 50, 50),
        BEDS("Beds", 255, 90, 150),
        SIGNS("Signs", 240, 230, 140),
        WORKSTATIONS("Enchant/brew/beacon", 80, 220, 255);

        public final String label;
        public final int r, g, b;

        Cat(String label, int r, int g, int b) {
            this.label = label;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    public record Entry(int x, int y, int z, int r, int g, int b) {}

    private static final int MAX_ENTRIES = 1200;
    private static volatile List<Entry> entries = List.of();

    public static List<Entry> entries() { return entries; }
    public static void clear() { entries = List.of(); }

    private static Cat classify(String id) {
        if (id.equals("chest") || id.equals("trapped_chest")) return Cat.CHESTS;
        if (id.equals("barrel")) return Cat.BARRELS;
        if (id.endsWith("shulker_box")) return Cat.SHULKERS;
        if (id.equals("ender_chest")) return Cat.ENDER;
        if (id.equals("furnace") || id.equals("blast_furnace") || id.equals("smoker")) return Cat.FURNACES;
        if (id.equals("hopper") || id.equals("dispenser") || id.equals("dropper")) return Cat.HOPPERS;
        if (id.equals("spawner") || id.equals("trial_spawner")) return Cat.SPAWNERS;
        if (id.endsWith("_bed")) return Cat.BEDS;
        if (id.endsWith("_sign")) return Cat.SIGNS;
        if (id.equals("enchanting_table") || id.equals("brewing_stand") || id.equals("beacon")) return Cat.WORKSTATIONS;
        return null;
    }

    public static void update(Minecraft mc, SnipConfig cfg) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            clear();
            return;
        }

        int pcx = player.blockPosition().getX() >> 4;
        int pcz = player.blockPosition().getZ() >> 4;
        int rad = Math.min((cfg.espRange + 15) / 16, mc.options.renderDistance().get());
        double maxSq = (double) cfg.espRange * cfg.espRange;

        List<Entry> out = new ArrayList<>();
        outer:
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                ChunkAccess chunk = level.getChunk(pcx + dx, pcz + dz, ChunkStatus.FULL, false);
                if (!(chunk instanceof LevelChunk levelChunk)) continue;
                for (BlockEntity be : levelChunk.getBlockEntities().values()) {
                    String id = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
                    Cat cat = classify(id);
                    if (cat == null || !cfg.espOn(cat)) continue;
                    BlockPos p = be.getBlockPos();
                    if (player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > maxSq) continue;
                    out.add(new Entry(p.getX(), p.getY(), p.getZ(), cat.r, cat.g, cat.b));
                    if (out.size() >= MAX_ENTRIES) break outer;
                }
            }
        }
        entries = out;
    }
}
