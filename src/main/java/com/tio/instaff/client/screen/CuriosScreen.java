package com.tio.instaff.client.screen;

import com.tio.instaff.inspection.CuriosMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Client-side GUI screen for /iscurios inspection.
 * Renders a dynamic 1-6 row container over generic_54.png with per-slot type tooltips.
 * This class is strictly CLIENT-side and must never be loaded on dedicated servers.
 */
public class CuriosScreen extends AbstractContainerScreen<CuriosMenu> {

    private static final ResourceLocation CONTAINER_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    private final int rows;
    private final int topHeight;

    public CuriosScreen(CuriosMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.rows = menu.getRows();
        this.imageWidth = 176;
        this.topHeight = this.rows * 18 + 17;
        this.imageHeight = 114 + this.rows * 18;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;
    }

    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;

        guiGraphics.blit(CONTAINER_TEXTURE, x, y, 0, 0, this.imageWidth, this.topHeight);
        guiGraphics.blit(CONTAINER_TEXTURE, x, y + this.topHeight, 0, 126, this.imageWidth, 96);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0x404040, false);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0x404040, false);
    }

    @Override
    protected void renderTooltip(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot instanceof CuriosMenu.CurioInspectionSlot curioSlot) {
            String slotLabel = this.menu.getSlotLabel(curioSlot.getCurioIndex());
            Component slotTypeLine = Component.translatableWithFallback(
                    "instaff.screen.curios.slot_type", "§7Curio Slot: §f%s", slotLabel);
            Component readOnlyLine = this.menu.isReadOnly()
                    ? Component.translatableWithFallback(
                            "instaff.screen.curios.read_only_hint", "§8Read-only (offline inspection)")
                    : null;

            if (curioSlot.hasItem()) {
                ItemStack stack = curioSlot.getItem();
                List<Component> tooltipLines = new ArrayList<>(this.getTooltipFromContainerItem(stack));
                tooltipLines.add(slotTypeLine);
                if (readOnlyLine != null) {
                    tooltipLines.add(readOnlyLine);
                }
                guiGraphics.renderTooltip(this.font, tooltipLines, stack.getTooltipImage(), stack, mouseX, mouseY);
            } else {
                List<Component> tooltipLines = new ArrayList<>(2);
                tooltipLines.add(slotTypeLine);
                if (readOnlyLine != null) {
                    tooltipLines.add(readOnlyLine);
                }
                guiGraphics.renderTooltip(this.font, tooltipLines, Optional.empty(), mouseX, mouseY);
            }
            return;
        }

        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }
}
