/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor;

import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.screens.ModulesScreen;
import meteordevelopment.meteorclient.gui.screens.settings.ColorSettingScreen;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public final class ModernWidgetStyle {
    private ModernWidgetStyle() {
    }

    public static boolean isModuleDetails() {
        return mc.gui.screen() instanceof ModuleScreen || mc.gui.screen() instanceof ColorSettingScreen;
    }

    public static boolean isModernScreen() {
        return isModuleDetails() || mc.gui.screen() instanceof ModulesScreen;
    }

    public static void renderPill(GuiRenderer renderer, double x, double y, double width, double height, Color color) {
        if (isModernScreen()) NeverloseUi.glass(renderer, renderer.theme, x, y, width, height, height / 2,
            new Color(color.r, color.g, color.b, Math.min(color.a, 220)));
        else renderer.roundedQuad(x, y, width, height, height / 2, color);
    }
}
