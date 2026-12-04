/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.misc;

import meteordevelopment.meteorclient.events.entity.player.InteractBlockEvent;
import meteordevelopment.meteorclient.gui.renderer.HotbarRenderer;
import meteordevelopment.meteorclient.gui.screens.ChestCardScreen;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

public class NewerGui extends Module {
    public final Setting<SettingColor> background = colorSetting("background-color", "The chest card tint and the hotbar tint (26% opacity).", 0xff807d7d);
    public final Setting<SettingColor> outline = colorSetting("outline-color", "The outline color of unselected slots.", 0xffe6e6e6);
    public final Setting<SettingColor> selectedOutline = colorSetting("selected-outline-color", "The outline color of the selected slot.", 0xffedbcb9);

    private BlockPos pendingChest;
    private ClientLevel pendingLevel;
    private long interactionTick;

    public NewerGui() {
        super(Categories.Misc, "newer-GUI", "Styles the hotbar and displays chest storage on the open lid.");
    }

    private Setting<SettingColor> colorSetting(String name, String description, int argb) {
        return settings.getDefaultGroup().add(new ColorSetting.Builder()
            .name(name)
            .description(description)
            .defaultValue(new SettingColor(argb))
            .build()
        );
    }

    @EventHandler
    private void onInteract(InteractBlockEvent event) {
        BlockPos pos = event.result.getBlockPos();
        var block = mc.level.getBlockState(pos).getBlock();
        pendingChest = block instanceof ChestBlock || block instanceof EnderChestBlock ? pos.immutable() : null;
        pendingLevel = mc.level;
        interactionTick = mc.level.getGameTime();
    }

    public Screen openChest(ContainerScreen screen) {
        BlockPos pos = pendingChest;
        pendingChest = null;
        if (pos == null || pendingLevel != mc.level || mc.level == null || mc.player == null
            || mc.level.getGameTime() - interactionTick > 60) return screen;
        var state = mc.level.getBlockState(pos);
        boolean paired = state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE;
        if (!(state.getBlock() instanceof ChestBlock || state.getBlock() instanceof EnderChestBlock)
            || screen.getMenu().getRowCount() != (paired ? 6 : 3)) return screen;
        return new ChestCardScreen(screen.getMenu(), mc.player.getInventory(), screen.getTitle(), pos, this);
    }

    public void queueHotbar(int x, int y, int selectedSlot) {
        HotbarRenderer.queue(x, y, selectedSlot, background.get(), outline.get(), selectedOutline.get());
    }

    @Override
    public void onDeactivate() {
        pendingChest = null;
        pendingLevel = null;
        if (mc.gui.screen() instanceof ChestCardScreen card) card.onClose();
        HotbarRenderer.clear();
    }
}
