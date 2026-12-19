package dev.snip;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SnipScreen extends Screen {
    private static final int ROW = 22;
    private int left;
    private int top;

    public SnipScreen() {
        super(Component.literal("SniP Client"));
    }

    private static Component toggleLabel(Finder f) {
        return Component.literal(f.title + ": " + (f.enabled ? "\u00a7aON" : "\u00a7cOFF"));
    }

    private static Component chatLabel() {
        return Component.literal("Chat alerts: " + (SnipClient.config.chatAlerts ? "\u00a7aON" : "\u00a7cOFF"));
    }

    @Override
    protected void init() {
        left = width / 2 - 180;
        top = Math.max(30, height / 2 - (Finders.ALL.size() * ROW + 40) / 2);

        int y = top;
        for (Finder f : Finders.ALL) {
            addRenderableWidget(Button.builder(toggleLabel(f), btn -> {
                    f.enabled = !f.enabled;
                    btn.setMessage(toggleLabel(f));
                })
                .bounds(left, y, 166, 20)
                .tooltip(Tooltip.create(Component.literal(f.description)))
                .build());

            addRenderableWidget(Button.builder(Component.literal("-"), btn ->
                    f.threshold = Math.max(1, f.threshold - (f.threshold > 20 ? 5 : 1)))
                .bounds(left + 172, y, 20, 20).build());

            addRenderableWidget(Button.builder(Component.literal("+"), btn ->
                    f.threshold = Math.min(500, f.threshold + (f.threshold >= 20 ? 5 : 1)))
                .bounds(left + 232, y, 20, 20).build());
            y += ROW;
        }

        y += 8;
        addRenderableWidget(Button.builder(chatLabel(), btn -> {
                SnipClient.config.chatAlerts = !SnipClient.config.chatAlerts;
                btn.setMessage(chatLabel());
            }).bounds(left, y, 116, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Clear finds"), btn ->
                Finders.ALL.forEach(Finder::clear))
            .bounds(left + 122, y, 116, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Done"), btn -> onClose())
            .bounds(left + 244, y, 116, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);

        g.drawCenteredString(font, Component.literal("SniP Client"), width / 2, top - 18, 0xFFFFFFFF);

        int y = top;
        for (Finder f : Finders.ALL) {
            g.drawCenteredString(font, Component.literal(String.valueOf(f.threshold)), left + 212, y + 6, 0xFFFFFFFF);
            g.drawString(font, "found: " + f.hits.size(), left + 262, y + 6, f.hits.isEmpty() ? 0xFFAAAAAA : 0xFF55FF55);
            y += ROW;
        }

        g.drawCenteredString(font,
            Component.literal("Number = threshold (lower finds more). Hover a finder for details."),
            width / 2, y + 36, 0xFF999999);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        SnipClient.config.save();
    }
}
