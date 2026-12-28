package com.example.giantessmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** The popup shown after defeating a monster girl: pick which attribute to steal. */
public class StealScreen extends Screen {
    private final String girlName, specialty;
    private final boolean giant;

    public StealScreen(String girlName, String specialty, boolean giant) {
        super(Component.literal("Steal an attribute"));
        this.girlName = girlName;
        this.specialty = specialty;
        this.giant = giant;
    }

    @Override
    protected void init() {
        StealHandler.Stat[] stats = StealHandler.Stat.values();
        int cols = 2, bw = 150, bh = 20, gap = 6;
        int rows = (stats.length + cols - 1) / cols;
        int startX = width / 2 - (bw * cols + gap * (cols - 1)) / 2;
        int startY = height / 2 - (rows * (bh + gap)) / 2 + 12;

        for (int i = 0; i < stats.length; i++) {
            StealHandler.Stat s = stats[i];
            boolean star = s.key.equals(specialty);
            int x = startX + (i % cols) * (bw + gap);
            int y = startY + (i / cols) * (bh + gap);
            addRenderableWidget(Button.builder(
                            Component.literal((star ? "\u2605 " : "") + s.label + (star ? " (x2)" : "")),
                            b -> choose(s))
                    .bounds(x, y, bw, bh)
                    .tooltip(Tooltip.create(Component.literal(s.description)))
                    .build());
        }
    }

    private void choose(StealHandler.Stat s) {
        PacketDistributor.sendToServer(new StealChoicePayload(s.key));
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Don't call renderBackground yourself: Screen.render already does (calling it twice crashes in 1.21).
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font,
                Component.literal("You defeated " + girlName + (giant ? " (Giantess!)" : "") + "!"),
                width / 2, height / 2 - 84, 0xFFFFFF);
        g.drawCenteredString(font, Component.literal("Choose an attribute to steal"),
                width / 2, height / 2 - 70, 0xFFC0F0);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
