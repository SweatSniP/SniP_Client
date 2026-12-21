package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.Resource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds a real resource pack (resourcepacks/SniP Custom.zip) by recolouring the game's own textures for the
 * blocks you picked in the Blocks tab and for the entities you pick here, then switches it on.
 * Originals are always read from the base game, so rebuilding never stacks effects.
 */
public final class Textures {
    private Textures() {}

    public static final String[] MODES = {"Tint", "Colorize", "Grayscale", "Invert", "Brighten", "Darken", "Solid color", "Rainbow shift"};
    public static final String PACK_FILE = "SniP Custom.zip";
    public static final String PACK_ID = "file/" + PACK_FILE;
    public static String status = "";

    private static final Set<String> BLOCK_SUFFIX = Set.of("top", "side", "bottom", "front", "back", "end", "on", "off", "lit",
        "inner", "outer", "snow", "side_overlay", "overlay", "top_open", "bottom_open", "front_on", "side_on", "top_on", "bottom_on",
        "0", "1", "2", "3", "4", "5", "6", "7", "stage0", "stage1", "stage2", "stage3", "particle", "north", "south", "east", "west");

    private static List<String> entityNames;

    public static List<String> entities(Minecraft mc) {
        if (entityNames == null) {
            TreeSet<String> set = new TreeSet<>();
            try {
                Map<Identifier, Resource> found = mc.getResourceManager().listResources("textures/entity", id -> id.getPath().endsWith(".png"));
                for (Identifier id : found.keySet()) {
                    if (!id.getNamespace().equals("minecraft")) continue;
                    String rest = id.getPath().substring("textures/entity/".length());
                    int slash = rest.indexOf('/');
                    String name = slash >= 0 ? rest.substring(0, slash) : rest.substring(0, rest.length() - 4);
                    if (!name.isEmpty()) set.add(name);
                }
            } catch (Exception ignored) {
                // leave the list empty
            }
            entityNames = new ArrayList<>(set);
        }
        return entityNames;
    }

    private static boolean blockMatches(String file, Set<String> ids) {
        if (ids.contains(file)) return true;
        for (String id : ids) {
            if (file.startsWith(id + "_") && BLOCK_SUFFIX.contains(file.substring(id.length() + 1))) return true;
        }
        return false;
    }

    private static boolean entityMatches(String rest, Set<String> names) {
        for (String n : names) {
            if (rest.equals(n + ".png") || rest.startsWith(n + "/")) return true;
        }
        return false;
    }

    /** Recolour one pixel (argb) according to the mode. */
    static int apply(int argb, int mode, int tr, int tg, int tb, float k, int x, int y) {
        int a = argb >>> 24;
        if (a == 0) return argb;
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        int lum = (r * 299 + g * 587 + b * 114) / 1000;
        int nr, ng, nb;
        switch (mode) {
            case 0 -> { nr = r * tr / 255; ng = g * tg / 255; nb = b * tb / 255; }                   // tint
            case 1 -> { nr = lum * tr / 255; ng = lum * tg / 255; nb = lum * tb / 255; }             // colorize
            case 2 -> { nr = lum; ng = lum; nb = lum; }                                                // grayscale
            case 3 -> { nr = 255 - r; ng = 255 - g; nb = 255 - b; }                                    // invert
            case 4 -> { nr = r + (255 - r) / 2; ng = g + (255 - g) / 2; nb = b + (255 - b) / 2; }      // brighten
            case 5 -> { nr = r / 2; ng = g / 2; nb = b / 2; }                                          // darken
            case 7 -> { nr = g; ng = b; nb = r; }                                                      // rainbow shift
            default -> { nr = tr; ng = tg; nb = tb; }                                                  // solid
        }
        int or = (int) (r + (nr - r) * k), og = (int) (g + (ng - g) * k), ob = (int) (b + (nb - b) * k);
        return (a << 24) | (clamp(or) << 16) | (clamp(og) << 8) | clamp(ob);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    /** Build the pack and switch it on. Returns a message for the status line. */
    public static String build(Minecraft mc, SnipConfig c) {
        try {
            Set<String> blockIds = new TreeSet<>();
            for (String k : c.blocks) blockIds.add(k.contains(":") ? k.substring(k.indexOf(':') + 1) : k);
            Set<String> ents = new TreeSet<>(c.texEnts);
            if (blockIds.isEmpty() && ents.isEmpty()) return "Pick blocks (Blocks tab) or entities (here) first.";

            Path dir = mc.gameDirectory.toPath().resolve("resourcepacks");
            Files.createDirectories(dir);
            Path out = dir.resolve(PACK_FILE);
            float k = Math.max(0, Math.min(100, c.texStrength)) / 100f;
            int files = 0;

            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(out))) {
                zip.putNextEntry(new ZipEntry("pack.mcmeta"));
                zip.write(("{\"pack\":{\"pack_format\":75,\"description\":\"SniP Client custom textures\"}}").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();

                List<Identifier> todo = new ArrayList<>();
                if (!blockIds.isEmpty()) {
                    for (Identifier id : mc.getResourceManager().listResources("textures/block", i -> i.getPath().endsWith(".png")).keySet()) {
                        if (!id.getNamespace().equals("minecraft")) continue;
                        String file = id.getPath().substring("textures/block/".length(), id.getPath().length() - 4);
                        if (blockMatches(file, blockIds)) todo.add(id);
                    }
                }
                if (!ents.isEmpty()) {
                    for (Identifier id : mc.getResourceManager().listResources("textures/entity", i -> i.getPath().endsWith(".png")).keySet()) {
                        if (!id.getNamespace().equals("minecraft")) continue;
                        if (entityMatches(id.getPath().substring("textures/entity/".length()), ents)) todo.add(id);
                    }
                }

                for (Identifier id : todo) {
                    List<Resource> stack = mc.getResourceManager().getResourceStack(id);
                    if (stack.isEmpty()) continue;
                    BufferedImage img;
                    try (InputStream in = stack.get(0).open()) {      // index 0 = the base game's own file
                        img = ImageIO.read(in);
                    }
                    if (img == null) continue;
                    BufferedImage res = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                    for (int y = 0; y < img.getHeight(); y++) {
                        for (int x = 0; x < img.getWidth(); x++) {
                            res.setRGB(x, y, apply(img.getRGB(x, y), c.texMode, c.texR, c.texG, c.texB, k, x, y));
                        }
                    }
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    ImageIO.write(res, "png", bos);
                    zip.putNextEntry(new ZipEntry("assets/minecraft/" + id.getPath()));
                    zip.write(bos.toByteArray());
                    zip.closeEntry();
                    files++;
                }
            }
            if (files == 0) return "No textures matched. Some blocks share textures under other names.";
            String res = enable(mc, true);
            return "Built " + files + " textures. " + res;
        } catch (Throwable t) {
            return "Failed: " + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " " + t.getMessage());
        }
    }

    /** Select (or deselect) the pack and reload the game's resources. */
    public static String enable(Minecraft mc, boolean on) {
        try {
            PackRepository repo = mc.getResourcePackRepository();
            repo.reload();
            List<String> sel = new ArrayList<>(repo.getSelectedIds());
            sel.remove(PACK_ID);
            if (on) {
                if (!repo.getAvailableIds().contains(PACK_ID)) return "Pack saved. Turn it on in Options > Resource Packs.";
                sel.add(PACK_ID);
            }
            repo.setSelected(sel);
            mc.options.updateResourcePacks(repo);
            return on ? "Pack is on." : "Pack is off.";
        } catch (Throwable t) {
            return "Pack saved. Turn it on in Options > Resource Packs.";
        }
    }
}
