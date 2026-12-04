/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.screens;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.renderer.ChestCardMaterial;
import meteordevelopment.meteorclient.mixin.FontAccessor;
import meteordevelopment.meteorclient.mixin.GuiGraphicsExtractorAccessor;
import meteordevelopment.meteorclient.systems.modules.misc.NewerGui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static meteordevelopment.meteorclient.gui.renderer.ChestCardMaterial.*;

public final class ChestCardScreen extends ContainerScreen {
    private static final Identifier TRANSFER_ICON = MeteorClient.identifier("chest/transfer_right");
    private static final Component TRANSFER_HINT = Component.translatable("gui.meteor-client.chest.transfer-all");
    private static final int TRANSFER_WIDTH = 24, TRANSFER_HEIGHT = 20;
    private static final int TRANSFER_X = WIDTH - GRID_X - TRANSFER_WIDTH, TRANSFER_Y = 3;
    private final BlockPos pos;
    private final NewerGui style;
    private final ChestLidProjection projection = new ChestLidProjection();
    private final ChestCardMaterial material = new ChestCardMaterial();
    private final List<SlotWidget> visibleSlots = new ArrayList<>();
    private final Font cardFont;
    private boolean visible, transferPressed;
    private Vector2f actionPoint;
    private int hovered = -1;

    public ChestCardScreen(ChestMenu menu, Inventory inventory, Component title, BlockPos pos, NewerGui style) {
        super(menu, inventory, title);
        this.pos = pos;
        this.style = style;
        var provider = ((FontAccessor) minecraft.font).meteor$getProvider();
        var face = new FontDescription.Resource(MeteorClient.identifier("google_sans"));
        cardFont = new Font(new Font.Provider() {
            public GlyphSource glyphs(FontDescription requested) {
                return provider.glyphs(FontDescription.DEFAULT.equals(requested) ? face : requested);
            }
            public EffectGlyph effect() { return provider.effect(); }
        });
    }

    private static final float HEADING_SCALE = 1.35f;

    private int spreadHeight() { return ChestCardMaterial.height(Math.max(4, menu.getRowCount())); }

    @Override
    protected void init() { updateSlotWidgets(); }

    @Override
    protected void updateSlotWidgets() {
        visibleSlots.clear();
        int chestSlots = menu.getRowCount() * 9;
        for (int i = 0; i < menu.slots.size(); i++) {
            var widget = new SlotWidget(menu.getSlot(i), minecraft, WIDTH, 0, 0, SlotWidget.defaultTooltip(minecraft)) {
                @Override
                protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
                    graphics.pose().pushMatrix().mul(projection.tangentAt(getX() + 9, getY() + 9));
                    try { super.extractWidgetRenderState(graphics); }
                    finally { graphics.pose().popMatrix(); }
                }

                @Override
                protected void extractSlotHighlight(GuiGraphicsExtractor graphics, Identifier sprite) { }
            };
            int index = i < chestSlots ? i : i - chestSlots;
            int left = i < chestSlots ? 0 : INVENTORY_X;
            widget.setPosition(left + GRID_X + index % 9 * PITCH, GRID_Y + index / 9 * PITCH);
            visibleSlots.add(widget);
        }
        setSlotWidgets(visibleSlots);
    }

    @Override
    public void updateScreenPositions() { /* Slots stay in card-local coordinates. */ }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        visible = false;
        if (minecraft.level == null || !(minecraft.level.getBlockEntity(pos) instanceof LidBlockEntity lid)) return;
        var state = minecraft.level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock || state.getBlock() instanceof EnderChestBlock)) return;
        boolean paired = menu.getRowCount() == 6;
        Direction facing = state.getValue(state.getBlock() instanceof EnderChestBlock ? EnderChestBlock.FACING : ChestBlock.FACING);
        Vec3 center = Vec3.atBottomCenterOf(pos);
        if (paired && state.getBlock() instanceof ChestBlock) center = center.add(Vec3.atLowerCornerOf(ChestBlock.getConnectedDirection(state).getUnitVec3i()).scale(0.5));
        visible = projection.update(minecraft.gameRenderer.mainCamera(), center, facing, paired,
            lid.getOpenNess(graphics.deltaTracker().getGameTimeDeltaPartialTick(false)), width, height, SPREAD_WIDTH, spreadHeight());
    }

    public void renderMaterial(GpuTextureView backdrop) {
        if (visible) material.render(projection.plane, menu.getRowCount(), hovered, style, backdrop);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        if (!visible) return;
        var point = projection.local(graphics.mouseX(), graphics.mouseY());
        SlotWidget slot = slotAt(point);
        hovered = visibleSlots.indexOf(slot);
        var state = ((GuiGraphicsExtractorAccessor) graphics).getGuiRenderState();
        var local = cardGraphics(state, (int) Math.floor(point.x), (int) Math.floor(point.y));
        drawHeading(local, title, GRID_X, TRANSFER_X - GRID_X - 5);
        drawHeading(local, playerInventoryTitle, INVENTORY_X + GRID_X, WIDTH - 2 * GRID_X);
        boolean overTransfer = overTransfer(point);
        local.pose().pushMatrix().mul(projection.tangentAt(TRANSFER_X + TRANSFER_WIDTH / 2, TRANSFER_Y + TRANSFER_HEIGHT / 2));
        local.blitSprite(GuiPipeline.TEXTURED, TRANSFER_ICON, TRANSFER_X, TRANSFER_Y, TRANSFER_WIDTH, TRANSFER_HEIGHT,
            overTransfer ? style.selectedOutline.get().getPacked() : 0xffffffff);
        local.pose().popMatrix();
        extractSlots(local);
        extractCarriedItem(cardGraphics(state, graphics.mouseX(), graphics.mouseY()));
        if (overTransfer) {
            graphics.setTooltipForNextFrame(cardFont, TRANSFER_HINT, graphics.mouseX(), graphics.mouseY());
        } else if (slot != null && slot.slot().hasItem() && menu.getCarried().isEmpty()) {
            graphics.setTooltipForNextFrame(cardFont, slot.slot().getItem(), graphics.mouseX(), graphics.mouseY());
        }
    }

    private GuiGraphicsExtractor cardGraphics(GuiRenderState state, int mouseX, int mouseY) {
        return new GuiGraphicsExtractor(minecraft, state, mouseX, mouseY) {
            @Override
            public void itemDecorations(Font font, ItemStack stack, int x, int y, String count) {
                super.itemDecorations(cardFont, stack, x, y, count);
            }
        };
    }

    private void drawHeading(GuiGraphicsExtractor graphics, Component label, int x, int maxWidth) {
        String text = cardFont.plainSubstrByWidth(label.getString(), (int) (maxWidth / HEADING_SCALE));
        graphics.pose().pushMatrix().mul(projection.tangentAt(x + cardFont.width(text) * HEADING_SCALE / 2, 14));
        graphics.pose().translate(x + 2, 7).scale(HEADING_SCALE);
        graphics.text(cardFont, text, 0, 0, 0xffffffff, true);
        graphics.pose().popMatrix();
    }

    private static boolean overTransfer(Vector2f point) {
        return point.x >= TRANSFER_X && point.x < TRANSFER_X + TRANSFER_WIDTH
            && point.y >= TRANSFER_Y && point.y < TRANSFER_Y + TRANSFER_HEIGHT;
    }

    private void transferAll() {
        var player = minecraft.player;
        if (player == null || player.containerMenu != menu || player.isSpectator()) return;
        for (int i = 0; i < menu.getRowCount() * 9; i++) {
            var slot = menu.getSlot(i);
            if (slot.hasItem() && slot.mayPickup(player)) slotClicked(visibleSlots.get(i), i, 0, ContainerInput.QUICK_MOVE);
        }
    }

    private SlotWidget slotAt(Vector2f point) {
        for (var slot : visibleSlots) if (slot.isMouseOver(point.x, point.y)) return slot;
        return null;
    }

    @Override
    protected SlotWidget getHoveredSlot() {
        if (!visible) return null;
        if (actionPoint != null) return slotAt(actionPoint);
        var window = minecraft.getWindow();
        return slotAt(projection.local(minecraft.mouseHandler.getScaledXPos(window), minecraft.mouseHandler.getScaledYPos(window)));
    }

    @Override
    protected boolean hasClickedOutside(double x, double y) {
        return x < 0 || y < 0 || x >= SPREAD_WIDTH || y >= spreadHeight();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!visible) return true;
        actionPoint = projection.local(event.x(), event.y());
        try {
            if (event.isLeftMouse() && overTransfer(actionPoint)) {
                transferPressed = true;
                return true;
            }
            return super.mouseClicked(new MouseButtonEvent(actionPoint.x, actionPoint.y, event.buttonInfo()), doubleClick);
        } finally { actionPoint = null; }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.isLeftMouse() && transferPressed) {
            transferPressed = false;
            if (visible && overTransfer(projection.local(event.x(), event.y()))) transferAll();
            return true;
        }
        if (!visible) return true;
        actionPoint = projection.local(event.x(), event.y());
        try {
            return super.mouseReleased(new MouseButtonEvent(actionPoint.x, actionPoint.y, event.buttonInfo()));
        } finally { actionPoint = null; }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!visible || transferPressed) return true;
        actionPoint = projection.local(event.x(), event.y());
        var previous = projection.local(event.x() - dx, event.y() - dy);
        try {
            return super.mouseDragged(new MouseButtonEvent(actionPoint.x, actionPoint.y, event.buttonInfo()), actionPoint.x - previous.x, actionPoint.y - previous.y);
        } finally { actionPoint = null; }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!visible) return false;
        var point = projection.local(x, y);
        return super.mouseScrolled(point.x, point.y, dx, dy);
    }

}
