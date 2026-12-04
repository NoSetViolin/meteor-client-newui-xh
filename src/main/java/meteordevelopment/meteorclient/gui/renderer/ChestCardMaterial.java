/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.systems.modules.misc.NewerGui;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public final class ChestCardMaterial {
    public static final int PITCH = 20, GRID_X = 9, GRID_Y = 26, WIDTH = 2 * GRID_X + 9 * PITCH;
    public static final int INVENTORY_X = WIDTH + 12, SPREAD_WIDTH = INVENTORY_X + WIDTH;
    // Tint dominates the sampled scene; item wells keep a little more contrast.
    private static final int PANEL_TINT_ALPHA = 224, SLOT_TINT_ALPHA = 239;
    private final UiShapeRenderer shapes = new UiShapeRenderer();
    private final Color tint = new Color();
    private final Color cell = new Color();
    private final Color highlight = new Color();
    private final Color edge = new Color();
    private final Matrix4f transform = new Matrix4f();

    public static int height(int rows) {
        return GRID_Y + PITCH * rows + GRID_X;
    }

    public void render(Matrix3f pose, int rows, int hovered, NewerGui style, GpuTextureView backdrop) {
        int scale = mc.getWindow().getGuiScale();
        transform.set(pose.m00 * scale, pose.m01 * scale, 0, pose.m02,
            pose.m10 * scale, pose.m11 * scale, 0, pose.m12,
            0, 0, 1, 0, pose.m20 * scale, pose.m21 * scale, 0, pose.m22);
        double stroke = 1 / (scale * Math.sqrt(Math.abs(pose.determinant())));
        tint.set(style.background.get()).a(PANEL_TINT_ALPHA);
        cell.set(tint.r * 4 / 5, tint.g * 4 / 5, tint.b * 4 / 5, SLOT_TINT_ALPHA);
        edge.set(style.outline.get()).a(255);
        highlight.set(style.selectedOutline.get()).a(255);
        Utils.unscaledProjection();
        try {
            shapes.begin();
            card(0, rows, hovered, stroke);
            card(INVENTORY_X, 4, hovered - rows * 9, stroke);
            shapes.end();
            shapes.renderProjectedMaterial(backdrop, transform);
        } finally {
            Utils.scaledProjection();
        }
    }

    private void card(int left, int rows, int hovered, double stroke) {
        shapes.material(left, 0, WIDTH, height(rows), 13, stroke, tint, edge, 1);
        for (int i = 0; i < rows * 9; i++) {
            int x = left + GRID_X + i % 9 * PITCH, y = GRID_Y + i / 9 * PITCH;
            Color border = i == hovered ? highlight : edge;
            shapes.material(x, y, 18, 18, 4, stroke, cell, border, 1);
        }
    }
}
