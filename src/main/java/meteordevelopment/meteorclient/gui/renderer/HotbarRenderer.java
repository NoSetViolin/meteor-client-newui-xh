/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.world.entity.player.Inventory;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public final class HotbarRenderer {
    private static final UiBackdrop backdrop = new UiBackdrop(4);
    private static final Color tint = new Color(), outline = new Color(), highlight = new Color();
    private static UiShapeRenderer shapes;
    private static int x, y, selectedSlot = -1;

    private HotbarRenderer() {}

    // Extract the same position and selection as the vanilla items for this frame.
    public static void queue(int left, int top, int selected, Color background, Color border, Color selectedBorder) {
        x = left;
        y = top;
        selectedSlot = selected;
        tint.set(background).a(Math.round(background.a * 0.26f));
        outline.set(border);
        highlight.set(selectedBorder);
    }

    // The world target is complete here, before the GUI pass submits any item icons.
    public static GpuTextureView renderQueued(boolean needsBackdrop) {
        if (selectedSlot < 0 && !needsBackdrop) return null;
        int selected = selectedSlot;
        selectedSlot = -1;
        int scale = mc.getWindow().getGuiScale();
        Utils.unscaledProjection();
        try {
            backdrop.capture(0.70);
            if (selected < 0) return backdrop.texture();
            if (shapes == null) shapes = new UiShapeRenderer();
            shapes.begin();
            for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
                double left = (x + 1.5 + slot * 20) * scale;
                double top = (y + 1.5) * scale;
                boolean isSelected = slot == selected;
                shapes.material(left, top, 19 * scale, 19 * scale, 4 * scale, isSelected ? 4.0 : 1.0,
                    tint, isSelected ? highlight : outline, 1.0);
            }
            shapes.end();
            shapes.render(backdrop.texture(), null, true);
            return backdrop.texture();
        } finally {
            Utils.scaledProjection();
        }
    }

    public static void clear() {
        selectedSlot = -1;
        backdrop.close();
    }
}
