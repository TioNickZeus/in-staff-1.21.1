package com.tio.instaff.inspection.compat;

import com.tio.instaff.InStaff;
import com.tio.instaff.inspection.CuriosMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Isolated soft-dependency bridge to the Curios API.
 * This is the ONLY class in In-Staff permitted to import {@code top.theillusivec4.curios.*}.
 * All calls into this class must be gated behind {@code ModList.get().isLoaded("curios")}.
 */
public final class CuriosCompat {

    private CuriosCompat() {
    }

    /**
     * Side-neutral inspection session descriptor containing only vanilla and Java standard types.
     */
    public record CuriosInspectionSession(
            @NotNull Container container,
            @NotNull List<String> slotLabels,
            int totalFunctionalSlots,
            boolean truncated
    ) {
        public CuriosInspectionSession {
            slotLabels = List.copyOf(slotLabels);
        }

        public int slotCount() {
            return slotLabels.size();
        }
    }

    /**
     * Opens a live, shrink-safe {@link Container} view over an online player's functional Curios slots.
     * Cosmetic slots are intentionally excluded in v1.
     */
    @Nullable
    public static CuriosInspectionSession openOnlineCurios(@NotNull ServerPlayer target) {
        Optional<ICuriosItemHandler> handlerOpt;
        try {
            handlerOpt = CuriosApi.getCuriosInventory(target);
        } catch (RuntimeException e) {
            InStaff.LOGGER.warn("Failed to query Curios inventory for player {}", target.getGameProfile().getName(), e);
            return null;
        }

        if (handlerOpt.isEmpty()) {
            return null;
        }

        ICuriosItemHandler curiosHandler = handlerOpt.get();
        Map<String, ICurioStacksHandler> curiosMap;
        try {
            curiosMap = curiosHandler.getCurios();
        } catch (RuntimeException e) {
            InStaff.LOGGER.warn("Failed to read Curios slot map for player {}", target.getGameProfile().getName(), e);
            return null;
        }

        if (curiosMap == null || curiosMap.isEmpty()) {
            return new CuriosInspectionSession(new SimpleContainer(0), List.of(), 0, false);
        }

        List<Map.Entry<String, ICurioStacksHandler>> sortedEntries = curiosMap.entrySet().stream()
                .filter(entry -> entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null)
                .sorted(Map.Entry.comparingByKey())
                .toList();

        List<SlotRef> slotRefs = new ArrayList<>();
        List<String> slotLabels = new ArrayList<>();
        int totalFunctionalSlots = 0;

        for (Map.Entry<String, ICurioStacksHandler> entry : sortedEntries) {
            String identifier = entry.getKey();
            ICurioStacksHandler stacksHandler = entry.getValue();
            try {
                IDynamicStackHandler stacks = stacksHandler.getStacks();
                if (stacks == null) {
                    continue;
                }
                int slots = Math.max(0, stacks.getSlots());
                totalFunctionalSlots = (int) Math.min(Integer.MAX_VALUE, (long) totalFunctionalSlots + slots);
                for (int localIndex = 0; localIndex < slots && slotRefs.size() < CuriosMenu.MAX_CURIOS_SLOTS; localIndex++) {
                    slotRefs.add(new SlotRef(stacks, localIndex, identifier));
                    slotLabels.add(identifier);
                }
            } catch (RuntimeException e) {
                InStaff.LOGGER.warn("Failed to inspect Curios slot category '{}' for player {}",
                        identifier, target.getGameProfile().getName(), e);
            }
        }

        boolean truncated = totalFunctionalSlots > CuriosMenu.MAX_CURIOS_SLOTS;
        if (truncated) {
            InStaff.LOGGER.warn("Player {} has {} functional Curios slots; truncating inspection view to {} slots",
                    target.getGameProfile().getName(), totalFunctionalSlots, CuriosMenu.MAX_CURIOS_SLOTS);
        }

        return new CuriosInspectionSession(new LiveCuriosContainer(slotRefs), slotLabels, totalFunctionalSlots, truncated);
    }

    private record SlotRef(IDynamicStackHandler handler, int localIndex, String identifier) {
    }

    /**
     * Live Container adapter over Curios {@link IDynamicStackHandler} instances.
     * Guards against dynamic slot shrinking and returns live {@link ItemStack} references.
     */
    private static final class LiveCuriosContainer implements Container {

        private final List<SlotRef> refs;

        private LiveCuriosContainer(List<SlotRef> refs) {
            this.refs = List.copyOf(refs);
        }

        @Override
        public int getContainerSize() {
            return this.refs.size();
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < this.refs.size(); i++) {
                if (!getItem(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @NotNull
        @Override
        public ItemStack getItem(int index) {
            if (index < 0 || index >= this.refs.size()) {
                return ItemStack.EMPTY;
            }
            SlotRef ref = this.refs.get(index);
            try {
                if (ref.localIndex() < 0 || ref.localIndex() >= ref.handler().getSlots()) {
                    return ItemStack.EMPTY;
                }
                ItemStack stack = ref.handler().getStackInSlot(ref.localIndex());
                return stack != null ? stack : ItemStack.EMPTY;
            } catch (RuntimeException e) {
                InStaff.LOGGER.warn("Failed to read Curios slot '{}' index {}", ref.identifier(), ref.localIndex(), e);
                return ItemStack.EMPTY;
            }
        }

        @NotNull
        @Override
        public ItemStack removeItem(int index, int count) {
            if (count <= 0 || index < 0 || index >= this.refs.size()) {
                return ItemStack.EMPTY;
            }
            SlotRef ref = this.refs.get(index);
            try {
                if (ref.localIndex() < 0 || ref.localIndex() >= ref.handler().getSlots()) {
                    return ItemStack.EMPTY;
                }
                ItemStack current = ref.handler().getStackInSlot(ref.localIndex());
                if (current == null || current.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                ItemStack working = current.copy();
                ItemStack split = working.split(count);
                ref.handler().setStackInSlot(ref.localIndex(), working.isEmpty() ? ItemStack.EMPTY : working);
                return split;
            } catch (RuntimeException e) {
                InStaff.LOGGER.warn("Failed to remove from Curios slot '{}' index {}", ref.identifier(), ref.localIndex(), e);
                return ItemStack.EMPTY;
            }
        }

        @NotNull
        @Override
        public ItemStack removeItemNoUpdate(int index) {
            if (index < 0 || index >= this.refs.size()) {
                return ItemStack.EMPTY;
            }
            SlotRef ref = this.refs.get(index);
            try {
                if (ref.localIndex() < 0 || ref.localIndex() >= ref.handler().getSlots()) {
                    return ItemStack.EMPTY;
                }
                ItemStack current = ref.handler().getStackInSlot(ref.localIndex());
                if (current == null || current.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                ItemStack removed = current.copy();
                ref.handler().setStackInSlot(ref.localIndex(), ItemStack.EMPTY);
                return removed;
            } catch (RuntimeException e) {
                InStaff.LOGGER.warn("Failed to clear Curios slot '{}' index {}", ref.identifier(), ref.localIndex(), e);
                return ItemStack.EMPTY;
            }
        }

        @Override
        public void setItem(int index, @NotNull ItemStack stack) {
            if (index < 0 || index >= this.refs.size()) {
                return;
            }
            SlotRef ref = this.refs.get(index);
            try {
                if (ref.localIndex() < 0 || ref.localIndex() >= ref.handler().getSlots()) {
                    return;
                }
                ItemStack toWrite = stack.isEmpty() ? ItemStack.EMPTY : stack;
                ref.handler().setStackInSlot(ref.localIndex(), toWrite);
            } catch (RuntimeException e) {
                InStaff.LOGGER.warn("Failed to write Curios slot '{}' index {}", ref.identifier(), ref.localIndex(), e);
            }
        }

        @Override
        public void setChanged() {
            // Writes persist immediately via setStackInSlot; Curios server tick diffing handles sync.
        }

        @Override
        public boolean stillValid(@NotNull Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < this.refs.size(); i++) {
                setItem(i, ItemStack.EMPTY);
            }
        }
    }
}
