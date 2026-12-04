/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Theme-aware active module cards in window pixels, with a fixed two-pixel gap. */
public final class ActiveModulesOverlay implements AutoCloseable {
    private static final double GAP = 2;
    private static final Color MARKER = new Color(255, 155, 195);
    private static final Color MARKER_GLOW = new Color(255, 127, 179, 80);
    private static final long TRANSITION_NANOS = 280_000_000L;
    private static final Comparator<Entry> ORDER = Comparator.comparingDouble((Entry e) -> e.width).thenComparing(e -> e.title);

    private final GuiRenderer renderer = new GuiRenderer();
    private final UiBackdrop backdrop = new UiBackdrop(4);
    private final HudBorderRenderer border = new HudBorderRenderer();
    private final Map<Module, Entry> cards = new IdentityHashMap<>();
    private final List<Entry> entries = new ArrayList<>();

    public void render(GuiGraphicsExtractor graphics) {
        if (mc.level == null || mc.player == null || Utils.isLoading()
            || mc.gameRenderer.gameRenderState().guiRenderState.isHudHidden || mc.debugEntries.isOverlayVisible()) return;

        var theme = GuiThemes.get();
        if (theme == null || (mc.gui.screen() != null && theme.hideHUD())) return;

        double displayScale = Math.max(1, mc.getWindow().getHeight() / 1080.0);
        double scale = displayScale * (theme instanceof MeteorGuiTheme meteor ? meteor.uiSize.get().statusBarScale : 0.8);
        double height = 26 * scale;
        double padding = 9 * scale;
        double radius = 6 * scale;
        double top = 12 * displayScale;
        Color tint = NeverloseUi.cardSurface(theme);
        tint.a = (int) Math.round(255 * 0.15);
        Color text = NeverloseUi.text(theme);
        var font = theme.textRenderer();
        double fontScale = 16 * scale / font.getHeight(false);
        font.setAlpha(1);

        font.begin(graphics, fontScale);
        try {
            boolean animate = !(theme instanceof MeteorGuiTheme meteor) || meteor.uiAnimations.get();
            long now = System.nanoTime();
            var active = Modules.get().getActive();
            for (Module module : active) cards.computeIfAbsent(module, key -> new Entry(key.title, now));

            entries.clear();
            for (var it = cards.entrySet().iterator(); it.hasNext();) {
                var card = it.next();
                Entry entry = card.getValue();
                entry.update(now, active.contains(card.getKey()), animate);
                if (entry.progress == 0 && !entry.entering) {
                    it.remove();
                    continue;
                }
                entry.width = font.getWidth(entry.title);
                entries.add(entry);
            }
            entries.sort(ORDER);

            double nextY = top;
            for (Entry entry : entries) {
                // Open the slot slightly ahead of the slide so the label clears its neighbors.
                double expansion = smoothstep(entry.progress / 0.75);
                double slide = smoothstep((entry.progress - 0.45) / 0.55);
                entry.cardWidth = entry.width + padding * 2;
                entry.x = (slide - 1) * entry.cardWidth;
                entry.y = nextY;
                entry.height = height * expansion;
                nextY += (height + GAP) * expansion;
            }
            if (nextY == top) return;

            double textHeight = font.getHeight(false);
            // Match the visible capitals of the HUD font, excluding the line's leading.
            double markerHeight = textHeight * 0.58;
            double markerWidth = Math.max(1, 1.6 * scale);
            backdrop.capture(0.70);
            renderer.theme = theme;
            renderer.begin(graphics, false);
            try {
                for (Entry entry : entries) {
                    renderer.rightGlassMaterial(entry.x, entry.y, entry.cardWidth, entry.height, radius, backdrop.texture(), tint);
                }
                for (Entry entry : entries) {
                    double x = entry.x + 2.5 * scale;
                    double y = entry.y + (entry.height - markerHeight) / 2 - 0.5 * scale;
                    renderer.roundedShadow(x, y, markerWidth, markerHeight, markerWidth / 2, 1.1 * scale, MARKER_GLOW);
                    renderer.roundedQuad(x, y, markerWidth, markerHeight, markerWidth / 2, MARKER);
                }
            } finally {
                renderer.end();
            }

            border.begin();
            for (Entry entry : entries) {
                border.card(entry.x, entry.y, entry.cardWidth, entry.height, radius, Math.max(1.25, 1.8 * scale));
            }
            border.end();

            for (Entry entry : entries) {
                font.render(entry.title, entry.x + padding, entry.y + (entry.height - textHeight) / 2, text, false);
            }
        } finally {
            font.end();
        }
    }

    @Override
    public void close() {
        backdrop.close();
        border.close();
        cards.clear();
        entries.clear();
    }

    private static double smoothstep(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static final class Entry {
        final String title;
        boolean entering = true;
        long lastUpdate;
        double progress;
        double width, cardWidth, x, y, height;

        Entry(String title, long now) {
            this.title = title;
            lastUpdate = now;
        }

        void update(long now, boolean active, boolean animate) {
            double step = (now - lastUpdate) / (double) TRANSITION_NANOS;
            // Finish the elapsed interval in its original direction before retargeting.
            progress = Math.clamp(progress + (entering ? step : -step), 0, 1);
            entering = active;
            if (!animate) progress = active ? 1 : 0;
            lastUpdate = now;
        }
    }
}
