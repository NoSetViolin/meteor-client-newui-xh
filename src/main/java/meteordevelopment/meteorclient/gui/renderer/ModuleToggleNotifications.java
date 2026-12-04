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
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Transient module feedback, drawn above both the game HUD and open menus. */
public final class ModuleToggleNotifications {
    private static final long DURATION = 1_500_000_000L;
    private static final long ENTER = 180_000_000L;
    private static final long EXIT = 220_000_000L;
    private static final double RADIUS = 18;
    private static final int MAX_ENTRIES = 32;
    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final Color ENABLED = new Color(113, 232, 211);
    private static final Color DISABLED = new Color(255, 222, 132);
    private static final Color BACKGROUND = new Color(23, 25, 30, 198);
    private static final Color TEXT = new Color(238, 240, 243);
    private static final Color SECONDARY = new Color(186, 190, 197);
    private static final Color TRACK = new Color(255, 255, 255, 22);
    private static final Color SHADOW = new Color(0, 0, 0, 110);
    private static final Color INK = new Color(32, 47, 47);
    private static final Color LIGHT_BACKGROUND = new Color(246, 246, 246, 198);
    private static final Color LIGHT_SHADOW = new Color(0, 0, 0, 55);
    private static final Color LIGHT_ENABLED = new Color(23, 137, 119);
    private static final Color LIGHT_DISABLED = new Color(176, 124, 28);

    // Created only when there is something to draw, after the renderer has initialized.
    private static GuiRenderer renderer;
    private static UiBackdrop backdrop;

    private ModuleToggleNotifications() {}

    public static boolean hasPending() {
        return !ENTRIES.isEmpty() || backdrop != null;
    }

    public static void show(String title, boolean enabled) {
        if (!mc.isSameThread()) {
            mc.execute(() -> show(title, enabled));
            return;
        }
        long now = System.nanoTime();
        ENTRIES.removeIf(entry -> now - entry.created >= DURATION);
        if (ENTRIES.size() >= MAX_ENTRIES) ENTRIES.removeFirst();
        ENTRIES.add(new Entry(title + (enabled ? " Enabled" : " Disabled"), enabled, now));
    }

    /** The caller supplies an unscaled projection and renders any vanilla fallback text afterwards. */
    public static boolean render(GuiGraphicsExtractor graphics) {
        long now = System.nanoTime();
        ENTRIES.removeIf(entry -> now - entry.created >= DURATION);
        if (ENTRIES.isEmpty()) {
            releaseBackdrop();
            return false;
        }
        if (Utils.isLoading() || mc.gui.overlay() != null
            || (mc.level != null && mc.gameRenderer.gameRenderState().guiRenderState.isHudHidden)) return false;

        var theme = GuiThemes.get();
        if (theme == null) return false;
        int windowWidth = mc.getWindow().getWidth();
        int windowHeight = mc.getWindow().getHeight();
        if (windowWidth < 80 || windowHeight < 80) return false;

        double scale = Math.max(1, windowHeight / 1080.0)
            * (theme instanceof MeteorGuiTheme meteor ? meteor.uiSize.get().menuScale : 1);
        boolean light = NeverloseUi.isLight(theme);
        Color background = light ? LIGHT_BACKGROUND : BACKGROUND;
        Color text = light ? NeverloseUi.text(theme) : TEXT;
        Color secondary = light ? NeverloseUi.muted(theme) : SECONDARY;
        Color track = light ? NeverloseUi.border(theme) : TRACK;
        Color shadow = light ? LIGHT_SHADOW : SHADOW;
        Color enabledColor = light ? LIGHT_ENABLED : ENABLED;
        Color disabledColor = light ? LIGHT_DISABLED : DISABLED;
        double margin = 18 * scale;
        double height = 58 * scale;
        double gap = 8 * scale;
        double maxWidth = Math.min(320 * scale, windowWidth - margin * 2);
        int capacity = Math.max(1, (int) ((windowHeight - margin * 2 + gap) / (height + gap)));
        while (ENTRIES.size() > capacity) ENTRIES.removeFirst();

        boolean animate = !(theme instanceof MeteorGuiTheme meteor) || meteor.uiAnimations.get();
        TextRenderer font = Fonts.uiRenderer();
        font.setAlpha(1);
        // Measure from a known base scale; the shared font may have just drawn a menu.
        font.begin(graphics, 1, true, false);
        double baseHeight;
        try {
            baseHeight = font.getHeight(false);
        } finally {
            font.end();
        }
        double bodyScale = 14 * scale / baseHeight;
        font.begin(graphics, bodyScale, true, false);
        try {
            double bottom = windowHeight - margin;
            for (int i = ENTRIES.size() - 1; i >= 0; i--) {
                Entry entry = ENTRIES.get(i);
                long age = Math.max(0, now - entry.created);
                double entering = animate ? easeOut(age / (double) ENTER) : 1;
                double leaving = animate ? smoothstep((DURATION - age) / (double) EXIT) : 1;
                entry.opacity = entering * leaving;
                entry.remaining = Math.clamp(1 - age / (double) DURATION, 0, 1);
                entry.label = ellipsize(entry.message, font, maxWidth - 58 * scale);
                entry.width = Math.min(maxWidth, Math.max(180 * scale, font.getWidth(entry.label) + 58 * scale));
                entry.x = windowWidth - margin - entry.width + (1 - entry.opacity) * (entry.width + margin);
                entry.y = bottom - height;
                // A new card opens its slot smoothly, pushing all older cards upward.
                bottom -= (height + gap) * entry.opacity;
            }
        } finally {
            font.end();
        }

        if (renderer == null) renderer = new GuiRenderer();
        boolean effects = !(theme instanceof MeteorGuiTheme meteor) || meteor.uiEffects.get() != MeteorGuiTheme.UiEffects.Off;
        if (effects) {
            if (backdrop == null) backdrop = new UiBackdrop(4);
            backdrop.capture(0.70);
        } else {
            releaseBackdrop();
        }

        renderer.theme = theme;
        renderer.begin(graphics, false);
        try {
            for (Entry entry : ENTRIES) {
                renderer.setAlpha(entry.opacity);
                double x = entry.x, y = entry.y;
                Color accent = entry.enabled ? enabledColor : disabledColor;
                if (effects) {
                    renderer.roundedShadow(x, y + 2 * scale, entry.width, height, RADIUS * scale, 7 * scale, shadow);
                    renderer.roundedBackdrop(x, y, entry.width, height, RADIUS * scale, backdrop.texture(), Color.WHITE);
                }
                renderer.roundedQuad(x, y, entry.width, height, RADIUS * scale, background);
                drawIcon(x + 25 * scale, y + height / 2, scale, accent, light ? Color.WHITE : INK, entry.enabled, effects);

                double trackX = x + 48 * scale;
                double trackY = y + 46 * scale;
                double trackWidth = entry.width - 60 * scale;
                renderer.roundedQuad(trackX, trackY, trackWidth, 2 * scale, scale, track);
                renderer.roundedQuad(trackX, trackY, trackWidth * entry.remaining, 2 * scale, scale, accent);
            }
        } finally {
            renderer.setAlpha(1);
            renderer.end();
        }

        // Custom glyphs use the unscaled projection directly, but vanilla fallback
        // text is extracted through the GUI pose and needs the same pixel coordinates.
        graphics.pose().pushMatrix();
        graphics.pose().scale(1.0f / mc.getWindow().getGuiScale());
        try {
            font.begin(graphics, 16 * scale / baseHeight);
            try {
                for (Entry entry : ENTRIES) {
                    font.setAlpha(entry.opacity);
                    font.render("Module", entry.x + 48 * scale, entry.y + 10 * scale, text, false);
                }
            } finally {
                font.end();
                font.setAlpha(1);
            }
            font.begin(graphics, bodyScale);
            try {
                for (Entry entry : ENTRIES) {
                    font.setAlpha(entry.opacity);
                    font.render(entry.label, entry.x + 48 * scale, entry.y + 28 * scale, secondary, false);
                }
            } finally {
                font.end();
                font.setAlpha(1);
            }
        } finally {
            graphics.pose().popMatrix();
        }
        return true;
    }

    private static void drawIcon(double cx, double cy, double scale, Color accent, Color ink, boolean enabled, boolean effects) {
        Color glow = new Color(accent.r, accent.g, accent.b, 45);
        if (effects) renderer.roundedShadow(cx - 11 * scale, cy - 11 * scale, 22 * scale, 22 * scale, 11 * scale, 5 * scale, glow);
        renderer.roundedQuad(cx - 14 * scale, cy - 14 * scale, 28 * scale, 28 * scale, 14 * scale, glow);
        if (enabled) {
            renderer.roundedQuad(cx - 8 * scale, cy - 8 * scale, 16 * scale, 16 * scale, 8 * scale, accent);
            stroke(cx - 4 * scale, cy, cx - scale, cy + 3 * scale, 1.4 * scale, ink);
            stroke(cx - scale, cy + 3 * scale, cx + 4.5 * scale, cy - 3 * scale, 1.4 * scale, ink);
        } else {
            renderer.triangle(cx, cy - 9 * scale, cx - 8.5 * scale, cy + 7 * scale, cx + 8.5 * scale, cy + 7 * scale, accent);
            renderer.roundedQuad(cx - 0.7 * scale, cy - 4 * scale, 1.4 * scale, 5.5 * scale, 0.7 * scale, ink);
            renderer.roundedQuad(cx - 0.8 * scale, cy + 3 * scale, 1.6 * scale, 1.6 * scale, 0.8 * scale, ink);
        }
    }

    private static void stroke(double x1, double y1, double x2, double y2, double width, Color color) {
        double length = Math.hypot(x2 - x1, y2 - y1);
        double dx = (y2 - y1) / length * width / 2;
        double dy = (x1 - x2) / length * width / 2;
        renderer.triangle(x1 + dx, y1 + dy, x1 - dx, y1 - dy, x2 - dx, y2 - dy, color);
        renderer.triangle(x1 + dx, y1 + dy, x2 - dx, y2 - dy, x2 + dx, y2 + dy, color);
    }

    private static String ellipsize(String value, TextRenderer font, double maxWidth) {
        if (font.getWidth(value) <= maxWidth) return value;
        int end = value.length();
        while (end > 0 && font.getWidth(value.substring(0, end) + "...") > maxWidth) {
            end = value.offsetByCodePoints(end, -1);
        }
        return value.substring(0, end) + "...";
    }

    private static double easeOut(double value) {
        double t = 1 - Math.clamp(value, 0, 1);
        return 1 - t * t * t;
    }

    private static double smoothstep(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static void clear() {
        ENTRIES.clear();
        releaseBackdrop();
    }

    private static void releaseBackdrop() {
        if (backdrop != null) {
            backdrop.close();
            backdrop = null;
        }
    }

    private static final class Entry {
        final String message;
        final boolean enabled;
        final long created;
        String label;
        double x, y, width, opacity, remaining;

        Entry(String message, boolean enabled, long created) {
            this.message = message;
            this.enabled = enabled;
            this.created = created;
        }
    }
}
