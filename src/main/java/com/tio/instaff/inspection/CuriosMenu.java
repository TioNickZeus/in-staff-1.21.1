package com.tio.instaff.inspection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

/**
 * Shared container menu for live (View + Remove) and offline (Read-Only) Curios inspection (/iscurios).
 * Keeps zero references to Curios API types so the mod loads cleanly without Curios installed.
 */
public class CuriosMenu extends AbstractContainerMenu {

    public static final int MAX_CURIOS_SLOTS = 54;
    public static final int MAX_LABEL_LENGTH = 64;

    private static final BiPredicate<Integer, ItemStack> DENY_ALL_PLACE = (slotIndex, stack) -> false;

    private final Container targetContainer;
    private final String targetName;
    private final UUID targetUUID;
    private final boolean readOnly;
    private final int curioSlotCount;
    private final int rows;
    private final List<String> slotLabels;
    private final BiPredicate<Integer, ItemStack> canPlaceValidator;

    /**
     * Client constructor instantiated via IMenuTypeExtension.
     */
    public CuriosMenu(int containerId, Inventory staffInventory, RegistryFriendlyByteBuf extraData) {
        this(ModMenus.CURIOS.get(), containerId, staffInventory, extraData);
    }

    /**
     * Package-private client-buffer constructor enabling JUnit testing with {@code menuType = null}.
     */
    CuriosMenu(@Nullable MenuType<?> menuType, int containerId, Inventory staffInventory, RegistryFriendlyByteBuf extraData) {
        this(menuType, containerId, staffInventory, readExtraData(extraData));
    }

    private CuriosMenu(@Nullable MenuType<?> menuType, int containerId, Inventory staffInventory, ExtraData data) {
        this(
                menuType,
                containerId,
                staffInventory,
                new SimpleContainer(data.slotCount()),
                data.targetName(),
                data.targetUUID(),
                data.readOnly(),
                data.slotLabels(),
                DENY_ALL_PLACE
        );
    }

    /**
     * Server constructor with configurable insertion validator hook.
     */
    public CuriosMenu(
            int containerId,
            Inventory staffInventory,
            Container targetContainer,
            String targetName,
            UUID targetUUID,
            boolean readOnly,
            List<String> slotLabels,
            @Nullable BiPredicate<Integer, ItemStack> canPlaceValidator
    ) {
        this(
                ModMenus.CURIOS.get(),
                containerId,
                staffInventory,
                targetContainer,
                targetName,
                targetUUID,
                readOnly,
                slotLabels,
                canPlaceValidator
        );
    }

    /**
     * Server constructor defaulting to View + Remove (no insertion into curio slots).
     */
    public CuriosMenu(
            int containerId,
            Inventory staffInventory,
            Container targetContainer,
            String targetName,
            UUID targetUUID,
            boolean readOnly,
            List<String> slotLabels
    ) {
        this(containerId, staffInventory, targetContainer, targetName, targetUUID, readOnly, slotLabels, null);
    }

    @SuppressWarnings("this-escape")
    CuriosMenu(
            @Nullable MenuType<?> menuType,
            int containerId,
            Inventory staffInventory,
            Container targetContainer,
            String targetName,
            UUID targetUUID,
            boolean readOnly,
            @Nullable List<String> slotLabels,
            @Nullable BiPredicate<Integer, ItemStack> canPlaceValidator
    ) {
        super(menuType, containerId);
        this.targetContainer = targetContainer;
        this.targetName = truncate(targetName, MAX_LABEL_LENGTH);
        this.targetUUID = targetUUID;
        this.readOnly = readOnly;
        this.curioSlotCount = Math.max(0, Math.min(MAX_CURIOS_SLOTS, targetContainer.getContainerSize()));
        this.rows = calculateRows(this.curioSlotCount);
        this.slotLabels = normalizeSlotLabels(slotLabels, this.curioSlotCount);
        this.canPlaceValidator = canPlaceValidator != null ? canPlaceValidator : DENY_ALL_PLACE;

        targetContainer.startOpen(staffInventory.player);

        // 1. Target Curio Slots (dynamic 9-column grid, 1-6 rows)
        for (int i = 0; i < this.curioSlotCount; i++) {
            int x = 8 + (i % 9) * 18;
            int y = 18 + (i / 9) * 18;
            this.addSlot(new CurioInspectionSlot(targetContainer, i, x, y, this.readOnly, this.canPlaceValidator));
        }

        // 2. Staff Player Main Inventory (3 rows of 9)
        int staffInvYStart = 31 + this.rows * 18;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(staffInventory, 9 + col + (row * 9), 8 + (col * 18), staffInvYStart + (row * 18)));
            }
        }

        // 3. Staff Player Hotbar (1 row of 9)
        int staffHotbarYStart = staffInvYStart + 58;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(staffInventory, col, 8 + (col * 18), staffHotbarYStart));
        }
    }

    public static int calculateRows(int slotCount) {
        int clamped = Math.max(0, Math.min(MAX_CURIOS_SLOTS, slotCount));
        return Math.max(1, (clamped + 8) / 9);
    }

    public static void writeExtraData(
            @NotNull RegistryFriendlyByteBuf buf,
            @NotNull String targetName,
            @NotNull UUID targetUUID,
            boolean readOnly,
            int slotCount,
            @NotNull List<String> slotLabels
    ) {
        buf.writeUtf(truncate(targetName, MAX_LABEL_LENGTH), MAX_LABEL_LENGTH);
        buf.writeUUID(targetUUID);
        buf.writeBoolean(readOnly);
        int safeCount = Math.max(0, Math.min(MAX_CURIOS_SLOTS, slotCount));
        buf.writeVarInt(safeCount);
        for (int i = 0; i < safeCount; i++) {
            String raw = i < slotLabels.size() ? slotLabels.get(i) : "";
            buf.writeUtf(truncate(raw, MAX_LABEL_LENGTH), MAX_LABEL_LENGTH);
        }
    }

    static ExtraData readExtraData(@NotNull RegistryFriendlyByteBuf buf) {
        String targetName = buf.readUtf(MAX_LABEL_LENGTH);
        UUID targetUUID = buf.readUUID();
        boolean readOnly = buf.readBoolean();
        int rawSlotCount = buf.readVarInt();
        int slotCount = Math.max(0, Math.min(MAX_CURIOS_SLOTS, rawSlotCount));
        List<String> readLabels = new ArrayList<>(slotCount);
        for (int i = 0; i < slotCount && buf.isReadable(); i++) {
            readLabels.add(buf.readUtf(MAX_LABEL_LENGTH));
        }
        return new ExtraData(targetName, targetUUID, readOnly, slotCount, normalizeSlotLabels(readLabels, slotCount));
    }

    private static List<String> normalizeSlotLabels(@Nullable List<String> rawLabels, int slotCount) {
        List<String> normalized = new ArrayList<>(slotCount);
        for (int i = 0; i < slotCount; i++) {
            String raw = (rawLabels != null && i < rawLabels.size()) ? rawLabels.get(i) : "";
            normalized.add(truncate(raw, MAX_LABEL_LENGTH));
        }
        return Collections.unmodifiableList(normalized);
    }

    private static String truncate(@Nullable String value, int maxLen) {
        if (value == null) {
            return "";
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        MinecraftServer server = player.getServer();
        return isStillValid(player.isAlive(), () -> server == null || server.getPlayerList().getPlayer(this.targetUUID) != null);
    }

    boolean isStillValid(boolean playerAlive, BooleanSupplier targetPresent) {
        if (!playerAlive) {
            return false;
        }
        if (this.readOnly) {
            return true;
        }
        return targetPresent.getAsBoolean();
    }

    @Override
    public boolean canTakeItemForPickAll(@NotNull ItemStack stack, @NotNull Slot slot) {
        return !(this.readOnly && slot instanceof CurioInspectionSlot);
    }

    @Override
    public boolean canDragTo(@NotNull Slot slot) {
        return !(this.readOnly && slot instanceof CurioInspectionSlot);
    }

    @Override
    public void removed(@NotNull Player player) {
        super.removed(player);
        this.targetContainer.stopOpen(player);
    }

    @NotNull
    @Override
    public ItemStack quickMoveStack(@NotNull Player player, int index) {
        if (this.readOnly || index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }

        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stackInSlot = slot.getItem();
        ItemStack copy = stackInSlot.copy();

        if (index < this.curioSlotCount) {
            // Online confiscation: Curio slot -> Staff inventory
            if (!this.moveItemStackTo(stackInSlot, this.curioSlotCount, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // Staff inventory -> Curio slot: check mayPlace per slot to prevent stackable merge bypasses
            boolean moved = false;
            for (int i = 0; i < this.curioSlotCount && !stackInSlot.isEmpty(); i++) {
                Slot curioSlot = this.slots.get(i);
                if (curioSlot.mayPlace(stackInSlot) && this.moveItemStackTo(stackInSlot, i, i + 1, false)) {
                    moved = true;
                }
            }
            if (!moved) {
                return ItemStack.EMPTY;
            }
        }

        if (stackInSlot.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else if (index < this.curioSlotCount) {
            // Persist partial stack shrinks back to live Curios handler so tick diffing triggers sync
            slot.set(stackInSlot);
        } else {
            slot.setChanged();
        }

        return copy;
    }

    public String getTargetName() {
        return targetName;
    }

    public UUID getTargetUUID() {
        return targetUUID;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public int getCurioSlotCount() {
        return curioSlotCount;
    }

    public int getRows() {
        return rows;
    }

    public List<String> getSlotLabels() {
        return slotLabels;
    }

    public String getSlotLabel(int curioIndex) {
        if (curioIndex < 0 || curioIndex >= this.slotLabels.size()) {
            return "";
        }
        return this.slotLabels.get(curioIndex);
    }

    record ExtraData(String targetName, UUID targetUUID, boolean readOnly, int slotCount, List<String> slotLabels) {
    }

    /**
     * Slot wrapper enforcing read-only offline protection and optional online insertion validation.
     */
    public static class CurioInspectionSlot extends Slot {

        private final int curioIndex;
        private final boolean readOnly;
        private final BiPredicate<Integer, ItemStack> canPlaceValidator;

        public CurioInspectionSlot(
                Container container,
                int slot,
                int x,
                int y,
                boolean readOnly,
                BiPredicate<Integer, ItemStack> canPlaceValidator
        ) {
            super(container, slot, x, y);
            this.curioIndex = slot;
            this.readOnly = readOnly;
            this.canPlaceValidator = canPlaceValidator;
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return !this.readOnly && this.canPlaceValidator.test(this.curioIndex, stack);
        }

        @Override
        public boolean mayPickup(@NotNull Player player) {
            return !this.readOnly;
        }

        public int getCurioIndex() {
            return curioIndex;
        }
    }
}
