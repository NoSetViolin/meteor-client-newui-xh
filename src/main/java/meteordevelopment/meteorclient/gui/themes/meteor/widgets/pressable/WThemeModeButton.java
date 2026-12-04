/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable;

import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Vector sun/moon icons share the menu's scale, palette and animation preference. */
public final class WThemeModeButton extends WPressable {
    private double light;

    @Override
    public void init() {
        light = NeverloseUi.isLight(theme) ? 1 : 0;
    }

    @Override
    protected void onCalculateSize() {
        width = height = theme.scale(34);
    }

    @Override
    protected void onPressed(int button) {
        if (button == MOUSE_BUTTON_LEFT && mouseOver && mc.gui.screen() instanceof WidgetScreen screen) {
            screen.toggleTheme(this);
        }
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        boolean isLight = NeverloseUi.isLight(theme);
        tooltip = isLight ? "Switch to dark mode" : "Switch to light mode";
        light = NeverloseUi.animate(theme, light, isLight ? 1 : 0, delta);
        Color fill = pressed ? NeverloseUi.buttonActive(theme)
            : mouseOver ? NeverloseUi.buttonHover(theme) : NeverloseUi.button(theme);
        NeverloseUi.control(renderer, theme, x, y, width, height, fill, mouseOver, height / 2);

        double cx = x + width / 2, cy = y + height / 2;
        Color base = NeverloseUi.text(theme);
        if (light > 0) {
            Color sun = new Color(base.r, base.g, base.b, (int) Math.round(255 * light));
            double radius = theme.scale(3.3);
            renderer.roundedOutline(cx - radius, cy - radius, radius * 2, radius * 2, radius, theme.scale(1.2), sun);
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4 + (1 - light) * Math.PI / 3;
                renderer.line(cx + Math.cos(angle) * theme.scale(5.3), cy + Math.sin(angle) * theme.scale(5.3),
                    cx + Math.cos(angle) * theme.scale(7.5), cy + Math.sin(angle) * theme.scale(7.5), sun);
            }
        }
        if (light < 1) {
            Color moon = new Color(base.r, base.g, base.b, (int) Math.round(255 * (1 - light)));
            double outerAngle = Math.acos(11.0 / 21);
            arc(renderer, cx, cy, 0, 7, outerAngle, 2 * Math.PI - outerAngle, light * Math.PI / 3, moon);
            double innerAngle = Math.acos(1.0 / 9);
            arc(renderer, cx, cy, 3, 6, -innerAngle, -2 * Math.PI + innerAngle, light * Math.PI / 3, moon);
        }
    }

    private void arc(GuiRenderer renderer, double cx, double cy, double offset, double radius,
                     double start, double end, double rotation, Color color) {
        double lastX = 0, lastY = 0;
        double scale = theme.scale(1);
        double cos = Math.cos(rotation), sin = Math.sin(rotation);
        for (int i = 0; i <= 28; i++) {
            double angle = start + (end - start) * i / 28;
            double px = scale * (offset + Math.cos(angle) * radius);
            double py = scale * Math.sin(angle) * radius;
            double nextX = cx + px * cos - py * sin;
            double nextY = cy + px * sin + py * cos;
            if (i > 0) renderer.line(lastX, lastY, nextX, nextY, color);
            lastX = nextX;
            lastY = nextY;
        }
    }
}
