/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.renderer.Fonts;
import meteordevelopment.meteorclient.renderer.text.FontInfo;
import meteordevelopment.meteorclient.utils.render.color.Color;

/** Brand typography from the NeoForge UI design, sized independently of controls. */
public final class UiBrand {
    private UiBrand() {}

    public static void render(GuiRenderer renderer, GuiTheme theme, double x, double y) {
        var bold = Fonts.uiBoldRenderer();
        renderer.roundedImage(x + theme.scale(20), y + theme.scale(25), theme.scale(30), theme.scale(30),
            theme.scale(7), GuiRenderer.BRAND_LOGO, Color.WHITE);

        double size = 22 / (bold.getHeight(false) * theme.textScale());
        double subtitleSize = 9 / (bold.getHeight(false) * theme.textScale());
        double labelX = x + theme.scale(60);
        double top = y + theme.scale(25.5);
        renderer.brandText("XiaohSense", bold, labelX, top, NeverloseUi.text(theme), size, 0.9);
        if (bold.fontFace.info.type() != FontInfo.Type.Bold) {
            renderer.brandText("XiaohSense", bold, labelX + theme.scale(0.5), top, NeverloseUi.text(theme), size, 0.9);
        }
        renderer.brandText("KENNYZ.CN", bold, labelX, top + theme.scale(24), NeverloseUi.muted(theme), subtitleSize, 1);
    }
}
