package dev.snip;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Auto Builder. Builds a plan (a generated shape or an imported schematic) block by block, bottom layer
 * first, placing each block against a neighbouring solid block, within your reach and at the delay you
 * choose. Block states (stair direction, slab half, ...) are not copied: blocks go down in their default state.
 */
public final class Builder {
    private Builder() {}

    public record Raw(int x, int y, int z, Block block) {}
    public record Entry(int x, int y, int z, Block block) {}

    public static final String[] SHAPES = {
        "Platform", "Wall", "Hollow box", "Room (open top)", "Pyramid", "Sphere", "Tower", "Staircase"
    };
    public static final String[] PRESET_BLOCKS = {
        "cobblestone", "stone", "stone_bricks", "oak_planks", "spruce_planks", "bricks",
        "sandstone", "quartz_block", "white_concrete", "glass", "obsidian", "netherrack"
    };

    private static Map<String, Block> byName;
    private static final Map<Block, Integer> COLORS = new HashMap<>();

    private static List<Raw> raw = List.of();
    private static String planName = "";
    private static List<Entry> plan = List.of();
    private static boolean[] done = new boolean[0];
    private static int doneCount, skipped, startIdx, cooldown, ghostTick;
    private static boolean running;
    private static BlockPos origin;
    private static String status = "No plan yet";
    private static List<Entry> ghost = List.of();
    private static String missingText = "";
    private static long missingAt;

    public static boolean running() { return running; }
    public static boolean hasPlan() { return !plan.isEmpty(); }
    public static String status() { return status; }
    public static String planName() { return planName; }
    public static int total() { return plan.size(); }
    public static int doneCount() { return doneCount + skipped; }
    public static List<Entry> ghost() { return ghost; }

    public static void setRunning(boolean r) {
        running = r && !plan.isEmpty();
        if (running) {
            startIdx = 0;
            status = "Building...";
        } else {
            status = plan.isEmpty() ? "No plan yet" : "Stopped";
        }
    }

    public static void clearPlan() {
        running = false;
        raw = List.of();
        plan = List.of();
        done = new boolean[0];
        ghost = List.of();
        doneCount = 0;
        skipped = 0;
        planName = "";
        status = "No plan yet";
    }

    // ---------- blocks ----------

    static Block blockByName(String name) {
        if (byName == null) {
            Map<String, Block> m = new HashMap<>();
            for (Block b : BuiltInRegistries.BLOCK) {
                if (b.defaultBlockState().isAir()) continue;
                String k = BuiltInRegistries.BLOCK.getKey(b).toString();
                m.put(k, b);
                m.put(k.substring(k.indexOf(':') + 1), b);
            }
            for (String skip : new String[]{"minecraft:barrier", "minecraft:light", "minecraft:structure_void",
                "minecraft:structure_block", "minecraft:jigsaw", "minecraft:moving_piston"}) {
                m.remove(skip);
            }
            byName = m;
        }
        String n = name;
        int br = n.indexOf('[');
        if (br >= 0) n = n.substring(0, br);
        return byName.get(n.trim());
    }

    public static int colorOf(Block b) {
        return COLORS.computeIfAbsent(b, bb -> {
            String k = BuiltInRegistries.BLOCK.getKey(bb).toString();
            return Colors.hsv(((k.hashCode() & 0x7FFFFFFF) % 360) / 360f, 0.7f, 1f);
        });
    }

    private static Block chosenBlock(SnipConfig c) {
        if (c.bBlock < PRESET_BLOCKS.length) return blockByName("minecraft:" + PRESET_BLOCKS[c.bBlock]);
        return c.blocks.isEmpty() ? null : blockByName(c.blocks.get(0));
    }

    public static String chosenBlockName(SnipConfig c) {
        if (c.bBlock < PRESET_BLOCKS.length) return PRESET_BLOCKS[c.bBlock];
        return c.blocks.isEmpty() ? "(select one in Blocks)" : "first selected";
    }

    public static int blockChoices() {
        return PRESET_BLOCKS.length + 1;
    }

    // ---------- plan building ----------

    public static void setOrigin(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        Direction d = p.getDirection();
        origin = p.blockPosition().offset(d.getStepX() * 2, 0, d.getStepZ() * 2);
    }

    private static void setRaw(List<Raw> list, String name, Minecraft mc, SnipConfig c) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        for (Raw r : list) {
            minX = Math.min(minX, r.x());
            minY = Math.min(minY, r.y());
            minZ = Math.min(minZ, r.z());
        }
        List<Raw> norm = new ArrayList<>(list.size());
        for (Raw r : list) norm.add(new Raw(r.x() - minX, r.y() - minY, r.z() - minZ, r.block()));
        raw = norm;
        planName = name;
        running = false;
        setOrigin(mc);
        rebuild(mc, c);
        status = "Plan ready: " + plan.size() + " blocks";
    }

    /** Re-apply origin, offset and rotation to the raw plan. */
    public static void rebuild(Minecraft mc, SnipConfig c) {
        if (raw.isEmpty()) {
            plan = List.of();
            done = new boolean[0];
            return;
        }
        if (origin == null) setOrigin(mc);
        if (origin == null) return;

        int rot = Math.floorMod(c.bRot, 4);
        List<Entry> out = new ArrayList<>(raw.size());
        for (Raw r : raw) {
            int x = r.x(), z = r.z();
            int rx, rz;
            if (rot == 1) { rx = -z; rz = x; }
            else if (rot == 2) { rx = -x; rz = -z; }
            else if (rot == 3) { rx = z; rz = -x; }
            else { rx = x; rz = z; }
            out.add(new Entry(origin.getX() + c.bOffX + rx, origin.getY() + c.bOffY + r.y(),
                origin.getZ() + c.bOffZ + rz, r.block()));
        }
        out.sort(Comparator.comparingInt(Entry::y).thenComparingInt(Entry::x).thenComparingInt(Entry::z));
        plan = out;
        done = new boolean[out.size()];
        doneCount = 0;
        skipped = 0;
        startIdx = 0;
    }

    /** Generate one of the built-in shapes. Returns an error message, or null on success. */
    public static String generate(Minecraft mc, SnipConfig c) {
        Block block = chosenBlock(c);
        if (block == null) return "Pick a block: choose a preset, or select one in the Blocks tab.";
        int sx = Math.max(1, c.bSizeX), sy = Math.max(1, c.bSizeY), sz = Math.max(1, c.bSizeZ);
        List<Raw> out = new ArrayList<>();

        switch (Math.floorMod(c.bShape, SHAPES.length)) {
            case 0 -> { // platform
                for (int x = 0; x < sx; x++) for (int z = 0; z < sz; z++) out.add(new Raw(x, 0, z, block));
            }
            case 1 -> { // wall
                for (int x = 0; x < sx; x++) for (int y = 0; y < sy; y++) out.add(new Raw(x, y, 0, block));
            }
            case 2 -> { // hollow box
                for (int x = 0; x < sx; x++) for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) {
                    if (x == 0 || x == sx - 1 || y == 0 || y == sy - 1 || z == 0 || z == sz - 1) out.add(new Raw(x, y, z, block));
                }
            }
            case 3 -> { // room: floor + walls, no roof
                for (int x = 0; x < sx; x++) for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) {
                    if (y == 0 || x == 0 || x == sx - 1 || z == 0 || z == sz - 1) out.add(new Raw(x, y, z, block));
                }
            }
            case 4 -> { // pyramid
                for (int l = 0; l < sy && sx - 2 * l > 0 && sz - 2 * l > 0; l++) {
                    for (int x = l; x < sx - l; x++) for (int z = l; z < sz - l; z++) out.add(new Raw(x, l, z, block));
                }
            }
            case 5 -> { // hollow sphere, diameter = width
                double r = sx / 2.0;
                int d = sx;
                for (int x = 0; x < d; x++) for (int y = 0; y < d; y++) for (int z = 0; z < d; z++) {
                    double dx = x + 0.5 - r, dy = y + 0.5 - r, dz = z + 0.5 - r;
                    if (Math.abs(Math.sqrt(dx * dx + dy * dy + dz * dz) - r) < 0.6) out.add(new Raw(x, y, z, block));
                }
            }
            case 6 -> { // hollow tower, diameter = width, height = height
                double r = sx / 2.0;
                for (int y = 0; y < sy; y++) for (int x = 0; x < sx; x++) for (int z = 0; z < sx; z++) {
                    double dx = x + 0.5 - r, dz = z + 0.5 - r;
                    if (Math.abs(Math.sqrt(dx * dx + dz * dz) - r) < 0.6) out.add(new Raw(x, y, z, block));
                }
            }
            default -> { // staircase going up along x
                for (int i = 0; i < Math.min(sx, sy); i++) {
                    for (int z = 0; z < sz; z++) out.add(new Raw(i, i, z, block));
                }
            }
        }
        if (out.isEmpty()) return "That shape came out empty. Try bigger sizes.";
        setRaw(out, SHAPES[Math.floorMod(c.bShape, SHAPES.length)] + " " + sx + "x" + sy + "x" + sz, mc, c);
        return null;
    }

    // ---------- files ----------

    public static Path dir() throws Exception {
        Path d = FabricLoader.getInstance().getGameDir().resolve("snip-schematics");
        Files.createDirectories(d);
        return d;
    }

    public static List<String> files() {
        try (Stream<Path> s = Files.list(dir())) {
            return s.map(p -> p.getFileName().toString())
                .filter(n -> {
                    String l = n.toLowerCase(Locale.ROOT);
                    return l.endsWith(".litematic") || l.endsWith(".schem") || l.endsWith(".nbt");
                })
                .sorted()
                .toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Load a schematic file. Returns an error message, or null on success. */
    public static String loadFile(Minecraft mc, SnipConfig c, String fileName) {
        try {
            List<Raw> r = Schematics.load(dir().resolve(fileName));
            if (r.isEmpty()) return "No placeable blocks found in that file.";
            setRaw(r, fileName, mc, c);
            return null;
        } catch (Exception e) {
            return "Could not read it: " + e.getMessage();
        } catch (OutOfMemoryError e) {
            return "That schematic is too big.";
        }
    }

    // ---------- progress / materials ----------

    /** "name have/need" for the blocks that are still missing, refreshed once a second. */
    public static String missing(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - missingAt < 1000) return missingText;
        missingAt = now;
        if (plan.isEmpty() || mc.player == null) {
            missingText = "";
            return missingText;
        }

        Map<Block, Integer> need = new HashMap<>();
        for (int i = 0; i < plan.size(); i++) {
            if (!done[i]) need.merge(plan.get(i).block(), 1, Integer::sum);
        }
        Inventory inv = mc.player.getInventory();
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<Block, Integer> e : need.entrySet()) {
            Item item = e.getKey().asItem();
            int have = 0;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.is(item)) have += st.getCount();
            }
            if (have >= e.getValue()) continue;
            if (shown++ >= 3) {
                sb.append(" ...");
                break;
            }
            if (sb.length() > 0) sb.append(", ");
            String key = BuiltInRegistries.BLOCK.getKey(e.getKey()).getPath();
            sb.append(key).append(' ').append(have).append('/').append(e.getValue());
        }
        missingText = sb.toString();
        return missingText;
    }

    // ---------- ticking ----------

    private static Direction supportFor(ClientLevel lvl, BlockPos pos) {
        Direction[] order = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP};
        for (Direction d : order) {
            BlockState st = lvl.getBlockState(pos.relative(d));
            if (!st.isAir() && !st.canBeReplaced()) return d;
        }
        return null;
    }

    public static void tick(Minecraft mc, SnipConfig c) {
        LocalPlayer p = mc.player;
        ClientLevel lvl = mc.level;
        if (p == null || lvl == null || plan.isEmpty()) return;

        if (c.builderGhost && ++ghostTick >= 10) {
            ghostTick = 0;
            updateGhost(p, c);
        }

        if (!running || mc.screen != null || Freecam.active() || mc.gameMode == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        Vec3 eye = p.getEyePosition();
        double reach = c.builderReach / 10.0;
        int n = plan.size();
        int i = startIdx;
        int scanned = 0;
        boolean advancing = true;
        int pick = -1;
        Direction supportDir = null;

        while (i < n && scanned < 3000) {
            if (done[i]) {
                if (advancing) startIdx = i + 1;
                i++;
                continue;
            }
            Entry e = plan.get(i);
            BlockPos pos = new BlockPos(e.x(), e.y(), e.z());
            BlockState cur = lvl.getBlockState(pos);
            if (cur.getBlock() == e.block()) {
                done[i] = true;
                doneCount++;
                if (advancing) startIdx = i + 1;
                i++;
                continue;
            }
            advancing = false;
            scanned++;
            if (!cur.canBeReplaced()) { // something else is already there: leave it
                done[i] = true;
                skipped++;
                i++;
                continue;
            }
            if (e.block().asItem() == Items.AIR) { // cannot be placed from an item
                done[i] = true;
                skipped++;
                i++;
                continue;
            }
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > reach * reach) {
                i++;
                continue;
            }
            if (p.getBoundingBox().intersects(new AABB(pos))) {
                i++;
                continue;
            }
            Direction d = supportFor(lvl, pos);
            if (d == null) {
                i++;
                continue;
            }
            pick = i;
            supportDir = d;
            break;
        }

        if (pick < 0) {
            status = doneCount + skipped >= n ? "Finished!" : "Waiting: move closer to the unbuilt blocks";
            if (doneCount + skipped >= n) running = false;
            return;
        }

        Entry e = plan.get(pick);
        Item item = e.block().asItem();
        Inventory inv = p.getInventory();
        int slot = -1;
        for (int s = 0; s < 9; s++) {
            if (inv.getItem(s).is(item)) {
                slot = s;
                break;
            }
        }
        if (slot < 0) {
            if (p.getAbilities().instabuild) {
                int sel = inv.getSelectedSlot();
                mc.gameMode.handleCreativeModeItemAdd(new ItemStack(item), 36 + sel);
                cooldown = 1;
                return;
            }
            status = "Missing in hotbar: " + BuiltInRegistries.BLOCK.getKey(e.block()).getPath();
            return;
        }
        if (inv.getSelectedSlot() != slot) inv.setSelectedSlot(slot);

        BlockPos target = new BlockPos(e.x(), e.y(), e.z());
        BlockPos support = target.relative(supportDir);
        Direction face = supportDir.getOpposite();
        Vec3 hitPos = Vec3.atCenterOf(support).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hitPos, face, support, false));
        p.swing(InteractionHand.MAIN_HAND);
        cooldown = Math.max(0, c.builderDelay);
        status = "Building... " + (doneCount + skipped) + " / " + n;
    }

    private static void updateGhost(LocalPlayer p, SnipConfig c) {
        record G(Entry e, double d) {}
        List<G> list = new ArrayList<>();
        double px = p.getX(), py = p.getY(), pz = p.getZ();
        double max = 64 * 64;
        for (int i = 0; i < plan.size(); i++) {
            if (done[i]) continue;
            Entry e = plan.get(i);
            double dx = e.x() + 0.5 - px, dy = e.y() + 0.5 - py, dz = e.z() + 0.5 - pz;
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= max) list.add(new G(e, d));
        }
        list.sort(Comparator.comparingDouble(G::d));
        int n = Math.min(list.size(), c.maxDraw);
        List<Entry> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(list.get(i).e());
        ghost = out;
    }
}
