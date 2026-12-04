/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.screens;

import meteordevelopment.meteorclient.events.meteor.ModuleBindChangedEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.MenuWindowPosition;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable.WThemeModeButton;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WKeybind;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.Settings;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.NbtUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.nbt.CompoundTag;

import java.util.BitSet;
import java.util.Optional;
import java.util.function.Supplier;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

public class ModuleScreen extends WidgetScreen {
    private static final Color DARK_MICA = new Color(0, 0, 0, 255);
    private static final Color DARK_HEADER = new Color(0, 0, 0, 118);
    private static final Color DARK_TEXT = new Color(242, 244, 252);
    private static final Color DARK_MUTED = new Color(149, 158, 183);
    private static final Color DARK_BUTTON = new Color(18, 18, 18, 255);
    private static final Color LIGHT_MICA = new Color(238, 241, 248, 255);
    private static final Color LIGHT_HEADER = new Color(250, 251, 254, 112);
    private static final Color LIGHT_TEXT = new Color(28, 31, 42);
    private static final Color LIGHT_MUTED = new Color(92, 99, 119);
    private static final Color LIGHT_BUTTON = new Color(255, 255, 255, 255);
    private static final Color DARK_ACCENT_SOFT = new Color(0, 245, 255, 42);
    private static final Color LIGHT_ACCENT_SOFT = new Color(0, 155, 170, 30);

    private final Module module;
    private WModulePanel panel;
    private WKeybind keybind;

    public ModuleScreen(GuiTheme theme, Module module) {
        super(theme, module.title);
        this.module = module;
    }

    @Override
    public void initWidgets() {
        if (theme instanceof MeteorGuiTheme meteorTheme) meteorTheme.applyModernPalette();
        panel = add(new WModulePanel()).widget();
    }

    @Override
    public void tick() {
        super.tick();
        if (panel != null && panel.visibilityChanged()) panel.refreshContent();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !Modules.get().isBinding();
    }

    @EventHandler
    private void onModuleBindChanged(ModuleBindChangedEvent event) {
        if (keybind != null) keybind.reset();
    }

    @Override
    public boolean toClipboard() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", module.name);
        CompoundTag settingsTag = module.settings.toTag();
        if (!settingsTag.isEmpty()) tag.put("settings", settingsTag);
        return NbtUtils.toClipboard(tag);
    }

    @Override
    public boolean fromClipboard() {
        CompoundTag tag = NbtUtils.fromClipboard();
        if (tag == null || !tag.getStringOr("name", "").equals(module.name)) return false;

        Optional<CompoundTag> settings = tag.getCompound("settings");
        if (settings.isPresent()) module.settings.fromTag(settings.get());
        else module.settings.reset();

        if (parent instanceof WidgetScreen widgetScreen) widgetScreen.reload();
        if (panel != null) panel.refreshContent();
        return true;
    }

    private Color text() { return NeverloseUi.text(theme); }
    private Color muted() { return NeverloseUi.muted(theme); }
    private Color buttonColor() { return NeverloseUi.button(theme); }
    private Color accentSoft() { return NeverloseUi.activeSurface(theme); }

    public double materialSettingLabelWidth() {
        return 112;
    }

    private final class WModulePanel extends WContainer {
        private WView view;
        private WBackButton back;
        private WIconButton favorite;
        private WThemeModeButton mode;
        private WActiveButton active;
        private static final int CONTENT_WIDTH = 590;

        private double plannedWidth;
        private double plannedHeight;
        private boolean dragging;
        private double dragOffsetX;
        private double dragOffsetY;

        @Override
        public void init() {
            back = add(new WBackButton()).widget();
            favorite = add(new WIconButton(() -> module.favorite ? "★" : "☆", "Toggle favorite",
                () -> module.favorite = !module.favorite, () -> module.favorite)).widget();
            mode = add(new WThemeModeButton()).widget();
            active = add(new WActiveButton()).widget();
            view = add(theme.view()).widget();
            view.scrollOnlyWhenMouseOver = true;
            view.hasScrollBar = true;
            view.spacing = 0;
            refreshContent();
        }

        private void refreshContent() {
            if (view == null) return;
            view.clear();

            WDetailGroups groups = view.add(new WDetailGroups()).expandX().widget();
            for (SettingGroup group : module.settings.groups) {
                boolean visible = false;
                for (Setting<?> setting : group) {
                    setting.lastWasVisible = setting.isVisible();
                    visible |= setting.lastWasVisible;
                }
                if (!visible) continue;

                Settings singleGroup = new Settings();
                singleGroup.groups.add(group);
                groups.add(theme.settings(singleGroup)).expandX();
            }

            WSection moduleSection = groups.add(theme.section("Module", true)).expandX().widget();
            var rows = moduleSection.add(theme.verticalList()).expandX().widget();
            rows.spacing = 4;
            WHorizontalList bind = moduleRow(rows, "Bind");
            keybind = bind.add(theme.keybind(module.keybind)).widget();
            keybind.actionOnSet = () -> Modules.get().setModuleToBind(module);
            WButton reset = bind.add(theme.button(GuiRenderer.RESET)).widget();
            reset.tooltip = "Reset";
            reset.action = keybind::resetBind;

            WCheckbox releaseToggle = moduleRow(rows, "Toggle on release").add(theme.checkbox(module.toggleOnBindRelease)).widget();
            releaseToggle.action = () -> module.toggleOnBindRelease = releaseToggle.checked;

            WCheckbox feedbackToggle = moduleRow(rows, "Toggle notifications").add(theme.checkbox(module.chatFeedback)).widget();
            feedbackToggle.action = () -> module.chatFeedback = feedbackToggle.checked;

            WHorizontalList sharing = moduleRow(rows, "Configuration");
            WButton copy = sharing.add(theme.button("Copy")).widget();
            copy.action = ModuleScreen.this::toClipboard;
            WButton paste = sharing.add(theme.button("Paste")).widget();
            paste.action = ModuleScreen.this::fromClipboard;

            WWidget custom = module.getWidget(theme);
            if (custom != null) view.add(custom).expandX().padTop(12);
            invalidate();
        }

        private WHorizontalList moduleRow(WContainer rows, String title) {
            WHorizontalList row = rows.add(theme.horizontalList()).expandX().widget();
            row.spacing = 6;
            row.add(theme.label(title)).expandCellX().padVertical(7);
            return row;
        }

        private final class WDetailGroups extends WContainer {
            private final BitSet pairedRows = new BitSet();

            @Override
            protected void onCalculateSize() {
                // Reserve the scrollbar gutter before WView decides whether this layout needs it.
                width = theme.scale(CONTENT_WIDTH - 12);
                double gap = theme.scale(12);
                double half = (width - gap) / 2;
                height = 0;
                pairedRows.clear();
                for (int i = 0; i < cells.size(); i++) {
                    Cell<?> first = cells.get(i);
                    Cell<?> next = i + 1 < cells.size() ? cells.get(i + 1) : null;
                    double rowHeight = first.widget().height;
                    if (i > 0 && next != null && first.widget().width <= half && next.widget().width <= half) {
                        pairedRows.set(i);
                        rowHeight = Math.max(rowHeight, next.widget().height);
                        i++;
                    }
                    height += rowHeight;
                    if (i + 1 < cells.size()) height += gap;
                }
            }

            @Override
            protected void onCalculateWidgetPositions() {
                double gap = theme.scale(12);
                double half = (width - gap) / 2;
                double top = y;
                for (int i = 0; i < cells.size(); i++) {
                    boolean pair = pairedRows.get(i);
                    double rowHeight = place(cells.get(i), x, top, pair ? half : width);
                    if (pair) rowHeight = Math.max(rowHeight, place(cells.get(++i), x + half + gap, top, half));
                    top += rowHeight + gap;
                }
            }

            private double place(Cell<?> cell, double left, double top, double columnWidth) {
                cell.x = left;
                cell.y = top;
                cell.width = columnWidth;
                cell.height = cell.widget().height;
                cell.alignWidget();
                return cell.height;
            }
        }

        private boolean visibilityChanged() {
            for (SettingGroup group : module.settings.groups) {
                for (Setting<?> setting : group) {
                    if (setting.isVisible() != setting.lastWasVisible) return true;
                }
            }
            return false;
        }

        @Override
        public void calculateSize() {
            plannedWidth = theme.scale(NeverloseUi.DESIGN_WIDTH);
            plannedHeight = theme.scale(NeverloseUi.DESIGN_HEIGHT);
            if (view != null) view.maxHeight = theme.scale(444);
            super.calculateSize();
            width = plannedWidth;
            height = plannedHeight;
        }

        @Override
        protected void onCalculateSize() {
            width = plannedWidth;
            height = plannedHeight;
        }

        @Override
        protected void onCalculateWidgetPositions() {
            var position = MenuWindowPosition.place(width, height);
            x = position.x();
            y = position.y();

            back.x = x + theme.scale(12);
            active.x = x + theme.scale(604);
            active.y = y + theme.scale(29);
            favorite.x = x + theme.scale(765);
            favorite.y = y + theme.scale(29);
            mode.x = x + theme.scale(717);
            mode.y = y + theme.scale(29);
            view.x = x + theme.scale(216);
            view.y = y + theme.scale(112);
            view.width = theme.scale(CONTENT_WIDTH);
            back.y = view.y + theme.scale(6) + (theme.textHeight() - back.height) / 2;
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            NeverloseUi.window(renderer, theme, x, y, width, height);
            renderer.quad(x + theme.scale(192), y, theme.scale(1), height, NeverloseUi.separator(theme));
            renderer.quad(x + theme.scale(216), y + theme.scale(94), width - theme.scale(240),
                theme.scale(1), NeverloseUi.separator(theme));
            renderer.quad(x + theme.scale(20), y + theme.scale(518), theme.scale(152), theme.scale(1), NeverloseUi.separator(theme));
            NeverloseUi.brand(renderer, theme, x, y);
            NeverloseUi.profile(renderer, theme, x, y, "Editing settings");

            renderer.textScaled(NeverloseUi.fit(theme, module.title, theme.scale(370), 1.5),
                x + theme.scale(216), y + theme.scale(24), text(), 1.5);
            renderer.textScaled(NeverloseUi.fit(theme, module.description, theme.scale(488), 0.78),
                x + theme.scale(216), y + theme.scale(58), muted(), 0.78);
        }

        private void renderRounded(GuiRenderer renderer, double rx, double ry, double rw, double rh, double radius, Color color) {
            renderer.roundedQuad(rx, ry, rw, rh, radius, color);
        }

        private void renderRoundedTop(GuiRenderer renderer, double rx, double ry, double rw, double rh, double radius, Color color) {
            renderer.roundedTopQuad(rx, ry, rw, rh, radius, color);
        }

        @Override
        public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
            if (!doubled && click.button() == MOUSE_BUTTON_LEFT && click.x() >= x && click.x() <= x + width
                && click.y() >= y && click.y() <= y + theme.scale(70)) {
                dragging = true;
                dragOffsetX = click.x() - x;
                dragOffsetY = click.y() - y;
                return true;
            }
            return false;
        }

        @Override
        public boolean onMouseReleased(MouseButtonEvent click) {
            if (dragging && click.button() == MOUSE_BUTTON_LEFT) {
                dragging = false;
                return true;
            }
            return false;
        }

        @Override
        public void onMouseMoved(double mouseX, double mouseY, double lastMouseX, double lastMouseY) {
            if (!dragging) return;
            double nextX = Math.clamp(mouseX - dragOffsetX, 0, Math.max(0, getWindowWidth() - width));
            double nextY = Math.clamp(mouseY - dragOffsetY, 0, Math.max(0, getWindowHeight() - height));
            move(nextX - x, nextY - y);
            MenuWindowPosition.moved(x, y);
        }

    }

    private final class WBackButton extends WPressable {
        @Override
        protected void onCalculateSize() {
            width = theme.scale(168);
            height = theme.scale(36);
        }

        @Override
        protected void onPressed(int button) {
            if (button == MOUSE_BUTTON_LEFT) mc.gui.setScreen(ModuleScreen.this.parent);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            if (mouseOver) NeverloseUi.glass(renderer, theme, x, y, width, height, theme.scale(5), NeverloseUi.cardSurface(theme));
            double cy = y + height / 2;
            Color color = mouseOver ? text() : muted();
            renderer.line(x + theme.scale(26), cy - theme.scale(5), x + theme.scale(20), cy, color);
            renderer.line(x + theme.scale(20), cy, x + theme.scale(26), cy + theme.scale(5), color);
            renderer.text("Back", x + theme.scale(48), cy - theme.textHeight() / 2, color, false);
        }
    }

    private final class WIconButton extends WPressable {
        private final Supplier<String> label;
        private final String hint;
        private final Runnable action;
        private final Supplier<Boolean> highlighted;

        private WIconButton(Supplier<String> label, String hint, Runnable action, Supplier<Boolean> highlighted) {
            this.label = label;
            this.hint = hint;
            this.action = action;
            this.highlighted = highlighted;
            tooltip = hint;
        }

        @Override
        protected void onCalculateSize() {
            width = theme.scale(40);
            height = theme.scale(30);
        }

        @Override
        protected void onPressed(int button) {
            if (button == MOUSE_BUTTON_LEFT) action.run();
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            renderControl(renderer, this, highlighted.get() ? accentSoft() : buttonColor());
            if (hint.contains("favorite")) NeverloseUi.icon(renderer, "Favorites", x + width / 2 - theme.scale(8),
                y + height / 2 - theme.scale(8), theme.scale(16), highlighted.get() ? text() : muted());
            else renderer.textScaled(NeverloseUi.isLight(theme) ? "Light" : "Dark", x + width / 2
                - theme.textWidth(NeverloseUi.isLight(theme) ? "Light" : "Dark") * 0.75 / 2,
                y + height / 2 - theme.textHeight() * 0.75 / 2, text(), 0.75);
        }
    }

    private final class WActiveButton extends WPressable {
        @Override
        protected void onCalculateSize() {
            width = theme.scale(100);
            height = theme.scale(30);
        }

        @Override
        protected void onPressed(int button) {
            if (button == MOUSE_BUTTON_LEFT) {
                module.toggle();
                module.sendToggledMsg();
            }
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            renderControl(renderer, this, module.isActive() ? NeverloseUi.activeSurface(theme) : buttonColor());
            String label = module.isActive() ? "Enabled" : "Disabled";
            renderer.text(label, x + width / 2 - theme.textWidth(label) / 2,
                y + height / 2 - theme.textHeight() / 2, text(), false);
        }
    }

    private void renderControl(GuiRenderer renderer, WWidget widget, Color color) {
        NeverloseUi.control(renderer, theme, widget.x, widget.y, widget.width, widget.height, color, widget.mouseOver);
    }
}
