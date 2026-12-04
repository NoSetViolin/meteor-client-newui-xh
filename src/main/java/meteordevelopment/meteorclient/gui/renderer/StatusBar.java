/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.renderer.Fonts;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.world.TickRate;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Top-right in-world status capsule, independent of the editable HUD. */
public final class StatusBar {
    private static final double HEIGHT = 32;
    private static final double MARGIN = 12;
    private static final Color BACKGROUND = new Color(0, 0, 0, 179);
    private static final Color LIGHT_BACKGROUND = new Color(246, 246, 246, 198);
    private static final Color ICON = new Color(82, 136, 222);
    private static final Color LIGHT_ICON = new Color(36, 85, 166);
    private static final Color SHADOW = new Color(0, 0, 0, 85);
    private static final Color LIGHT_SHADOW = new Color(0, 0, 0, 40);
    private static final GuiRenderer RENDERER = new GuiRenderer();
    private static final UiBackdrop BACKDROP = new UiBackdrop();

    private StatusBar() {}

    public static String[] values() {
        var connection = mc.getConnection();
        var playerInfo = connection == null || mc.player == null ? null : connection.getPlayerInfo(mc.player.getUUID());
        var server = mc.getCurrentServer();
        float tps = TickRate.INSTANCE.getTickRate();
        return new String[] {
            mc.getUser().getName(),
            mc.getFps() + " FPS",
            mc.hasSingleplayerServer() ? "Singleplayer" : server == null ? "--" : server.ip,
            SharedConstants.getCurrentVersion().id(),
            playerInfo == null ? "-- ms" : Math.max(0, playerInfo.getLatency()) + " ms",
            Float.isFinite(tps) && tps > 0 ? String.format(Locale.ROOT, "%.1f TPS", tps) : "-- TPS"
        };
    }

    /** Called by the 2D rendering hook while the unscaled projection is active. */
    public static void render(GuiGraphicsExtractor graphics) {
        if (mc.level == null || mc.player == null || mc.gameRenderer.gameRenderState().guiRenderState.isHudHidden || Utils.isLoading()) return;
        int windowWidth = mc.getWindow().getWidth();
        int windowHeight = mc.getWindow().getHeight();
        if (windowWidth < 8 || windowHeight < 8) return;

        var theme = GuiThemes.get();
        boolean light = NeverloseUi.isLight(theme);
        Color text = NeverloseUi.text(theme);
        double displayScale = Math.max(1, windowHeight / 1080.0);
        double scale = displayScale * (theme instanceof MeteorGuiTheme meteor ? meteor.uiSize.get().statusBarScale : 0.8);
        String[] values = values();
        TextRenderer font = Fonts.statusRenderer();
        font.setAlpha(1);
        double fontScale = 18.5 / font.getHeight(false);
        double[] widths = new double[values.length];
        double width = 12 + 25 + 12 + 12;
        font.begin(graphics, fontScale, true, false);
        try {
            values[2] = ellipsize(values[2], font, Math.min(224, windowWidth * 0.30 / scale));
            for (int i = 0; i < values.length; i++) {
                widths[i] = font.getWidth(values[i]);
                if (i == 1) widths[i] = Math.max(widths[i], font.getWidth("999 FPS"));
                if (i == 4) widths[i] = Math.max(widths[i], font.getWidth("999 ms"));
                if (i == 5) widths[i] = Math.max(widths[i], font.getWidth("20.0 TPS"));
                width += 16 + 5 + widths[i] + (i == values.length - 1 ? 0 : 12);
            }
        } finally {
            font.end();
        }

        double margin = Math.min(MARGIN * displayScale, windowWidth / 4.0);
        scale = Math.min(scale, (windowWidth - margin * 2) / width);
        double x = windowWidth - margin - width * scale;
        double y = margin;
        double height = HEIGHT * scale;

        BACKDROP.capture(0.70);
        RENDERER.theme = theme;
        RENDERER.begin(graphics, false);
        try {
            RENDERER.roundedShadow(x, y + scale, width * scale, height, height / 2, 3 * scale, light ? LIGHT_SHADOW : SHADOW);
            RENDERER.roundedBackdrop(x, y, width * scale, height, height / 2, BACKDROP.texture(), Color.WHITE);
            RENDERER.roundedQuad(x, y, width * scale, height, height / 2, light ? LIGHT_BACKGROUND : BACKGROUND);
            double cursor = x + 12 * scale;
            RENDERER.quad(cursor, y + 9 * scale, 25 * scale, 14 * scale, GuiRenderer.STATUS_LOGO, light ? text : Color.WHITE);
            cursor += 37 * scale;
            for (int i = 0; i < values.length; i++) {
                RENDERER.quad(cursor, y + 8 * scale, 16 * scale, 16 * scale, GuiRenderer.STATUS_ICONS[i], light ? LIGHT_ICON : ICON);
                cursor += (16 + 5 + widths[i] + 12) * scale;
            }
        } finally {
            RENDERER.end();
        }

        font.begin(graphics, fontScale * scale);
        try {
            double cursor = x + (12 + 25 + 12 + 16 + 5) * scale;
            double textY = y + (height - font.getHeight(false)) / 2 - 0.5 * scale;
            for (int i = 0; i < values.length; i++) {
                font.render(values[i], cursor, textY, text, false);
                cursor += (widths[i] + 12 + 16 + 5) * scale;
            }
        } finally {
            font.end();
        }
    }

    private static String ellipsize(String value, TextRenderer font, double maxWidth) {
        if (font.getWidth(value) <= maxWidth) return value;
        int end = value.length();
        while (end > 0 && font.getWidth(value.substring(0, end) + "...") > maxWidth) {
            end = value.offsetByCodePoints(end, -1);
        }
        return value.substring(0, end) + "...";
    }
}
