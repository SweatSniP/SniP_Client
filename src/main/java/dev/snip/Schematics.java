package dev.snip;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads .litematic (Litematica), .schem (Sponge v2/v3) and .nbt (vanilla structure) files. */
final class Schematics {
    private Schematics() {}

    private static final int MAX_BLOCKS = 600_000;

    static List<Builder.Raw> load(Path p) throws Exception {
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        Map<String, Object> root = Nbt.readRoot(Files.readAllBytes(p));
        if (n.endsWith(".litematic")) return litematic(root);
        if (n.endsWith(".schem")) return sponge(root);
        if (n.endsWith(".nbt")) return structure(root);
        throw new Exception("unsupported file type");
    }

    // ---- vanilla structure (.nbt) ----
    private static List<Builder.Raw> structure(Map<String, Object> root) throws Exception {
        List<Object> palette = Nbt.list(root.get("palette"));
        List<Object> blocks = Nbt.list(root.get("blocks"));
        if (palette.isEmpty() || blocks.isEmpty()) throw new Exception("not a structure file");

        net.minecraft.world.level.block.Block[] resolved = new net.minecraft.world.level.block.Block[palette.size()];
        for (int i = 0; i < resolved.length; i++) {
            resolved[i] = Builder.blockByName(Nbt.str(Nbt.map(palette.get(i)).get("Name")));
        }
        List<Builder.Raw> out = new ArrayList<>();
        for (Object bo : blocks) {
            Map<String, Object> b = Nbt.map(bo);
            int state = Nbt.asInt(b.get("state"));
            if (state < 0 || state >= resolved.length || resolved[state] == null) continue;
            List<Object> pos = Nbt.list(b.get("pos"));
            if (pos.size() < 3) continue;
            out.add(new Builder.Raw(Nbt.asInt(pos.get(0)), Nbt.asInt(pos.get(1)), Nbt.asInt(pos.get(2)), resolved[state]));
            if (out.size() > MAX_BLOCKS) throw new Exception("too many blocks");
        }
        return out;
    }

    // ---- Sponge (.schem) ----
    private static List<Builder.Raw> sponge(Map<String, Object> root) throws Exception {
        Map<String, Object> s = root.containsKey("Schematic") ? Nbt.map(root.get("Schematic")) : root;
        int w = Nbt.asInt(s.get("Width")), h = Nbt.asInt(s.get("Height")), l = Nbt.asInt(s.get("Length"));
        Map<String, Object> palette;
        byte[] data;
        if (s.containsKey("Blocks")) {
            Map<String, Object> blocks = Nbt.map(s.get("Blocks"));
            palette = Nbt.map(blocks.get("Palette"));
            data = blocks.get("Data") instanceof byte[] d ? d : new byte[0];
        } else {
            palette = Nbt.map(s.get("Palette"));
            data = s.get("BlockData") instanceof byte[] d ? d : new byte[0];
        }
        if (w <= 0 || h <= 0 || l <= 0 || data.length == 0) throw new Exception("not a .schem file");

        int max = 0;
        for (Object v : palette.values()) max = Math.max(max, Nbt.asInt(v));
        net.minecraft.world.level.block.Block[] resolved = new net.minecraft.world.level.block.Block[max + 1];
        for (Map.Entry<String, Object> e : palette.entrySet()) {
            resolved[Nbt.asInt(e.getValue())] = Builder.blockByName(e.getKey());
        }

        List<Builder.Raw> out = new ArrayList<>();
        int pos = 0, idx = 0;
        while (pos < data.length) {
            int val = 0, shift = 0;
            byte b;
            do {
                b = data[pos++];
                val |= (b & 0x7F) << shift;
                shift += 7;
            } while ((b & 0x80) != 0 && pos < data.length);

            if (val >= 0 && val < resolved.length && resolved[val] != null) {
                int x = idx % w;
                int z = (idx / w) % l;
                int y = idx / (w * l);
                out.add(new Builder.Raw(x, y, z, resolved[val]));
                if (out.size() > MAX_BLOCKS) throw new Exception("too many blocks");
            }
            idx++;
        }
        return out;
    }

    // ---- Litematica (.litematic) ----
    private static List<Builder.Raw> litematic(Map<String, Object> root) throws Exception {
        Map<String, Object> regions = Nbt.map(root.get("Regions"));
        if (regions.isEmpty()) throw new Exception("not a .litematic file");
        List<Builder.Raw> out = new ArrayList<>();

        for (Object ro : regions.values()) {
            Map<String, Object> r = Nbt.map(ro);
            Map<String, Object> pos = Nbt.map(r.get("Position"));
            Map<String, Object> size = Nbt.map(r.get("Size"));
            int sx = Nbt.asInt(size.get("x")), sy = Nbt.asInt(size.get("y")), sz = Nbt.asInt(size.get("z"));
            int ax = Math.abs(sx), ay = Math.abs(sy), az = Math.abs(sz);
            int minX = Nbt.asInt(pos.get("x")) + (sx < 0 ? sx + 1 : 0);
            int minY = Nbt.asInt(pos.get("y")) + (sy < 0 ? sy + 1 : 0);
            int minZ = Nbt.asInt(pos.get("z")) + (sz < 0 ? sz + 1 : 0);

            List<Object> palette = Nbt.list(r.get("BlockStatePalette"));
            if (palette.isEmpty() || !(r.get("BlockStates") instanceof long[] states)) continue;
            net.minecraft.world.level.block.Block[] resolved = new net.minecraft.world.level.block.Block[palette.size()];
            for (int i = 0; i < resolved.length; i++) {
                resolved[i] = Builder.blockByName(Nbt.str(Nbt.map(palette.get(i)).get("Name")));
            }

            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, palette.size() - 1)));
            long mask = (1L << bits) - 1;
            long total = (long) ax * ay * az;
            for (long idx = 0; idx < total; idx++) {
                long bit = idx * bits;
                int li = (int) (bit >>> 6);
                int off = (int) (bit & 63);
                if (li >= states.length) break;
                long v = states[li] >>> off;
                if (off + bits > 64 && li + 1 < states.length) v |= states[li + 1] << (64 - off);
                int pi = (int) (v & mask);
                if (pi >= resolved.length || resolved[pi] == null) continue;

                int x = (int) (idx % ax);
                int z = (int) ((idx / ax) % az);
                int y = (int) (idx / ((long) ax * az));
                out.add(new Builder.Raw(minX + x, minY + y, minZ + z, resolved[pi]));
                if (out.size() > MAX_BLOCKS) throw new Exception("too many blocks");
            }
        }
        return out;
    }
}
