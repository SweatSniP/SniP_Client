package dev.snip;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class SnipClient implements ClientModInitializer {
    public static SnipConfig config;
    private static KeyMapping openKey;

    @Override
    public void onInitializeClient() {
        config = SnipConfig.load();
        Finders.applyConfig(config);

        KeyMapping.Category category = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("snip", "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.snip.gui", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                client.setScreen(new SnipScreen());
            }
            if (client.level == null || client.player == null) return;

            // Finders share one small time budget per tick, nearest chunks first.
            int enabled = 0;
            for (Finder f : Finders.ALL) {
                if (f.enabled) enabled++;
            }
            if (enabled > 0) {
                long per = Math.max(300_000L, config.budgetMs * 1_000_000L / enabled);
                for (Finder f : Finders.ALL) {
                    if (f.enabled) f.tick(client, config, per);
                }
            }

            if (config.espEnabled) {
                if (client.player.tickCount % 20 == 0) Esp.update(client, config);
            } else {
                Esp.clear();
            }
        });

        BoxRenderer.register();

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("snip", "nearest"), SnipClient::renderHud);

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("snip")
                .executes(c -> list(c.getSource()))
                .then(ClientCommandManager.literal("list").executes(c -> list(c.getSource())))
                .then(ClientCommandManager.literal("clear").executes(c -> {
                    Finders.ALL.forEach(Finder::clear);
                    c.getSource().sendFeedback(Component.literal("[SniP] Cleared all finds."));
                    return Command.SINGLE_SUCCESS;
                }))));
    }

    /** Small HUD line pointing at the closest find. */
    private static void renderHud(GuiGraphics graphics, DeltaTracker tickCounter) {
        Minecraft mc = Minecraft.getInstance();
        if (!config.hud || mc.player == null || mc.options.hideGui || mc.screen != null) return;

        Finder bestFinder = null;
        Finder.Hit best = null;
        double bestDist = Double.MAX_VALUE;
        for (Finder f : Finders.ALL) {
            if (!f.enabled) continue;
            for (Finder.Hit h : f.shown()) {
                double d = mc.player.distanceToSqr(h.cx(), h.cy(), h.cz());
                if (d < bestDist) {
                    bestDist = d;
                    best = h;
                    bestFinder = f;
                }
            }
        }
        if (best == null) return;

        String line = String.format("SniP: nearest %s  %dm  (%d, %d, %d)",
            bestFinder.title, (int) Math.sqrt(bestDist), (int) best.cx(), (int) best.cy(), (int) best.cz());
        graphics.drawString(mc.font, line, 6, 6, 0xFFFFAA33);
    }

    private static int list(FabricClientCommandSource source) {
        int total = 0;
        for (Finder f : Finders.ALL) {
            if (f.shown().isEmpty()) continue;
            source.sendFeedback(Component.literal("[SniP] " + f.title + ":"));
            for (Finder.Hit h : f.shown()) {
                source.sendFeedback(Component.literal(String.format("  score %d at %d, %d, %d",
                    h.score(), (int) h.cx(), (int) h.cy(), (int) h.cz())));
                total++;
            }
        }
        if (total == 0) {
            source.sendFeedback(Component.literal("[SniP] Nothing found yet. Press Right Shift and enable a finder."));
        }
        return Command.SINGLE_SUCCESS;
    }
}
