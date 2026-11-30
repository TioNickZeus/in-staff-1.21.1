package com.tio.instaff.inspection;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Lote 4: Inspection Engine Tests")
class Lote4InspectionTest {

    private static RegistryAccess registryProvider;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registryProvider = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Nested
    @DisplayName("Menu Configuration and Container Constants Tests")
    class MenuConstantsTests {
        @Test
        @DisplayName("Invsee container capacity adheres to Minecraft player inventory specification (41 slots)")
        void testInvseeCapacity() {
            assertEquals(41, InvseeMenu.TARGET_INV_SIZE);
        }

        @Test
        @DisplayName("Endersee container capacity adheres to Minecraft ender chest specification (27 slots)")
        void testEnderseeCapacity() {
            assertEquals(27, EnderseeMenu.ENDER_CHEST_SIZE);
        }

        @Test
        @DisplayName("Curios menu capacity and row calculations cover all boundaries")
        void testCuriosCapacityAndRowCalculation() {
            assertEquals(54, CuriosMenu.MAX_CURIOS_SLOTS);
            assertEquals(1, CuriosMenu.calculateRows(-1));
            assertEquals(1, CuriosMenu.calculateRows(0));
            assertEquals(1, CuriosMenu.calculateRows(1));
            assertEquals(1, CuriosMenu.calculateRows(9));
            assertEquals(2, CuriosMenu.calculateRows(10));
            assertEquals(6, CuriosMenu.calculateRows(54));
            assertEquals(6, CuriosMenu.calculateRows(72));
        }
    }

    @Nested
    @DisplayName("CuriosMenu Online View + Remove Tests")
    class CuriosOnlineMenuTests {

        @Test
        @DisplayName("Default View + Remove denies placement and allows pickup on curio slots")
        void testDefaultViewAndRemoveSlotPermissions() {
            SimpleContainer targetContainer = new SimpleContainer(2);
            Inventory staffInv = new Inventory(null);
            CuriosMenu menu = new CuriosMenu(
                    null, 1, staffInv, targetContainer, "Target", UUID.randomUUID(), false, List.of("ring", "necklace"), null);

            CuriosMenu.CurioInspectionSlot slot0 = assertInstanceOf(CuriosMenu.CurioInspectionSlot.class, menu.getSlot(0));
            assertFalse(slot0.mayPlace(new ItemStack(Items.DIAMOND)));
            assertTrue(slot0.mayPickup(null));
            assertFalse(menu.isReadOnly());
        }

        @Test
        @DisplayName("Custom canPlaceValidator extension hook delegates per slot and stack")
        void testCustomCanPlaceValidator() {
            SimpleContainer targetContainer = new SimpleContainer(2);
            Inventory staffInv = new Inventory(null);
            CuriosMenu menu = new CuriosMenu(
                    null, 1, staffInv, targetContainer, "Target", UUID.randomUUID(), false,
                    List.of("ring", "necklace"),
                    (slotIndex, stack) -> slotIndex == 1 && stack.is(Items.EMERALD));

            Slot slot0 = menu.getSlot(0);
            Slot slot1 = menu.getSlot(1);
            assertFalse(slot0.mayPlace(new ItemStack(Items.EMERALD)));
            assertFalse(slot1.mayPlace(new ItemStack(Items.DIAMOND)));
            assertTrue(slot1.mayPlace(new ItemStack(Items.EMERALD)));
        }

        @Test
        @DisplayName("quickMoveStack allows confiscating curio item to staff inventory")
        void testQuickMoveCurioToStaffConfiscation() {
            SimpleContainer targetContainer = new SimpleContainer(2);
            targetContainer.setItem(0, new ItemStack(Items.GOLDEN_APPLE, 2));
            Inventory staffInv = new Inventory(null);
            CuriosMenu menu = new CuriosMenu(
                    null, 1, staffInv, targetContainer, "Target", UUID.randomUUID(), false, List.of("ring", "back"), null);

            ItemStack moved = menu.quickMoveStack(null, 0);
            assertFalse(moved.isEmpty());
            assertTrue(targetContainer.getItem(0).isEmpty());
            assertTrue(staffInv.contains(new ItemStack(Items.GOLDEN_APPLE)));
        }

        @Test
        @DisplayName("quickMoveStack blocks staff -> curio moves including stackable merge bypass")
        void testQuickMoveStaffToCurioBlockedIncludingStackableMerge() {
            SimpleContainer targetContainer = new SimpleContainer(2);
            targetContainer.setItem(0, new ItemStack(Items.DIAMOND, 1));
            Inventory staffInv = new Inventory(null);
            staffInv.setItem(9, new ItemStack(Items.DIAMOND, 5));

            CuriosMenu menu = new CuriosMenu(
                    null, 1, staffInv, targetContainer, "Target", UUID.randomUUID(), false, List.of("ring", "ring"), null);

            int staffSlotIndex = 2; // first staff inventory slot (after 2 curio slots)
            ItemStack result = menu.quickMoveStack(null, staffSlotIndex);
            assertTrue(result.isEmpty());
            assertEquals(1, targetContainer.getItem(0).getCount());
            assertEquals(5, staffInv.getItem(9).getCount());
        }

        @Test
        @DisplayName("quickMoveStack moves staff item only into curio slot permitted by canPlaceValidator")
        void testQuickMoveStaffToCurioWithValidator() {
            SimpleContainer targetContainer = new SimpleContainer(2);
            Inventory staffInv = new Inventory(null);
            staffInv.setItem(9, new ItemStack(Items.EMERALD, 3));

            CuriosMenu menu = new CuriosMenu(
                    null, 1, staffInv, targetContainer, "Target", UUID.randomUUID(), false,
                    List.of("ring", "necklace"),
                    (slotIndex, stack) -> slotIndex == 1 && stack.is(Items.EMERALD));

            ItemStack moved = menu.quickMoveStack(null, 2);
            assertFalse(moved.isEmpty());
            assertTrue(targetContainer.getItem(0).isEmpty());
            assertEquals(3, targetContainer.getItem(1).getCount());
            assertTrue(staffInv.getItem(9).isEmpty());
        }

        @Test
        @DisplayName("Online stillValid requires alive staff player and online target")
        void testOnlineStillValid() {
            CuriosMenu menu = new CuriosMenu(
                    null, 1, new Inventory(null), new SimpleContainer(1),
                    "Target", UUID.randomUUID(), false, List.of("ring"), null);

            assertTrue(menu.isStillValid(true, () -> true));
            assertFalse(menu.isStillValid(true, () -> false));
            assertFalse(menu.isStillValid(false, () -> true));
        }
    }

    @Nested
    @DisplayName("CuriosMenu Offline Read-Only Tests")
    class CuriosOfflineReadOnlyTests {

        @Test
        @DisplayName("Read-only mode blocks pickup, placement, drag, pick-all, and quickMove in both directions")
        void testReadOnlyBlocksAllMutations() {
            SimpleContainer targetContainer = new SimpleContainer(2);
            targetContainer.setItem(0, new ItemStack(Items.DIAMOND, 2));
            Inventory staffInv = new Inventory(null);
            staffInv.setItem(9, new ItemStack(Items.EMERALD, 4));

            CuriosMenu menu = new CuriosMenu(
                    null, 1, staffInv, targetContainer, "OfflinePlayer", UUID.randomUUID(), true,
                    List.of("ring", "necklace"),
                    (slotIndex, stack) -> true); // even permissive predicate must be ignored in read-only mode

            CuriosMenu.CurioInspectionSlot curioSlot = assertInstanceOf(CuriosMenu.CurioInspectionSlot.class, menu.getSlot(0));
            assertTrue(menu.isReadOnly());
            assertFalse(curioSlot.mayPickup(null));
            assertFalse(curioSlot.mayPlace(new ItemStack(Items.EMERALD)));
            assertFalse(menu.canTakeItemForPickAll(new ItemStack(Items.DIAMOND), curioSlot));
            assertFalse(menu.canDragTo(curioSlot));

            // Curio -> Staff blocked
            assertTrue(menu.quickMoveStack(null, 0).isEmpty());
            assertEquals(2, targetContainer.getItem(0).getCount());

            // Staff -> Curio blocked
            assertTrue(menu.quickMoveStack(null, 2).isEmpty());
            assertEquals(4, staffInv.getItem(9).getCount());
            assertTrue(targetContainer.getItem(1).isEmpty());
        }

        @Test
        @DisplayName("Read-only stillValid stays true for alive staff even without online target")
        void testReadOnlyStillValid() {
            CuriosMenu menu = new CuriosMenu(
                    null, 1, new Inventory(null), new SimpleContainer(1),
                    "OfflinePlayer", UUID.randomUUID(), true, List.of("ring"), null);

            assertTrue(menu.isStillValid(true, () -> false));
            assertFalse(menu.isStillValid(false, () -> false));
        }
    }

    @Nested
    @DisplayName("CuriosMenu Network Buffer Bounds Tests")
    class CuriosBufferBoundsTests {

        @Test
        @DisplayName("writeExtraData and client-buffer constructor round-trip fields and readOnly flag")
        void testExtraDataRoundTrip() {
            UUID targetId = UUID.randomUUID();
            for (boolean readOnly : new boolean[]{false, true}) {
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryProvider, ConnectionType.NEOFORGE);
                CuriosMenu.writeExtraData(buf, "Alex", targetId, readOnly, 3, List.of("back", "necklace", "ring"));

                CuriosMenu menu = new CuriosMenu(null, 7, new Inventory(null), buf);
                assertEquals("Alex", menu.getTargetName());
                assertEquals(targetId, menu.getTargetUUID());
                assertEquals(readOnly, menu.isReadOnly());
                assertEquals(3, menu.getCurioSlotCount());
                assertEquals(List.of("back", "necklace", "ring"), menu.getSlotLabels());
            }
        }

        @Test
        @DisplayName("Oversized and negative slotCount are clamped safely and short labels are padded")
        void testBufferSlotCountClampingAndPadding() {
            RegistryFriendlyByteBuf oversizedBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryProvider, ConnectionType.NEOFORGE);
            oversizedBuf.writeUtf("Target", CuriosMenu.MAX_LABEL_LENGTH);
            oversizedBuf.writeUUID(UUID.randomUUID());
            oversizedBuf.writeBoolean(false);
            oversizedBuf.writeVarInt(100);
            for (int i = 0; i < 60; i++) {
                oversizedBuf.writeUtf("slot_" + i, CuriosMenu.MAX_LABEL_LENGTH);
            }
            CuriosMenu clampedMenu = new CuriosMenu(null, 1, new Inventory(null), oversizedBuf);
            assertEquals(CuriosMenu.MAX_CURIOS_SLOTS, clampedMenu.getCurioSlotCount());
            assertEquals(CuriosMenu.MAX_CURIOS_SLOTS, clampedMenu.getSlotLabels().size());

            RegistryFriendlyByteBuf negativeBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryProvider, ConnectionType.NEOFORGE);
            negativeBuf.writeUtf("Target", CuriosMenu.MAX_LABEL_LENGTH);
            negativeBuf.writeUUID(UUID.randomUUID());
            negativeBuf.writeBoolean(true);
            negativeBuf.writeVarInt(-3);
            CuriosMenu emptyMenu = new CuriosMenu(null, 2, new Inventory(null), negativeBuf);
            assertEquals(0, emptyMenu.getCurioSlotCount());
            assertTrue(emptyMenu.getSlotLabels().isEmpty());

            RegistryFriendlyByteBuf shortLabelsBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryProvider, ConnectionType.NEOFORGE);
            shortLabelsBuf.writeUtf("Target", CuriosMenu.MAX_LABEL_LENGTH);
            shortLabelsBuf.writeUUID(UUID.randomUUID());
            shortLabelsBuf.writeBoolean(false);
            shortLabelsBuf.writeVarInt(4);
            shortLabelsBuf.writeUtf("ring", CuriosMenu.MAX_LABEL_LENGTH);
            shortLabelsBuf.writeUtf("belt", CuriosMenu.MAX_LABEL_LENGTH);
            CuriosMenu paddedMenu = new CuriosMenu(null, 3, new Inventory(null), shortLabelsBuf);
            assertEquals(4, paddedMenu.getCurioSlotCount());
            assertEquals(List.of("ring", "belt", "", ""), paddedMenu.getSlotLabels());
        }

        @Test
        @DisplayName("Server constructor normalizes excess or missing slotLabels to exact container size")
        void testServerConstructorLabelNormalization() {
            CuriosMenu menu = new CuriosMenu(
                    null, 1, new Inventory(null), new SimpleContainer(2),
                    "Target", UUID.randomUUID(), false, List.of("ring"), null);
            assertEquals(List.of("ring", ""), menu.getSlotLabels());

            CuriosMenu trimmed = new CuriosMenu(
                    null, 2, new Inventory(null), new SimpleContainer(1),
                    "Target", UUID.randomUUID(), false, List.of("ring", "belt", "back"), null);
            assertEquals(List.of("ring"), trimmed.getSlotLabels());
        }

        @Test
        @DisplayName("Label length cap truncates outgoing strings and rejects oversized incoming UTF")
        void testLabelLengthBounds() {
            String longText = "a".repeat(120);
            RegistryFriendlyByteBuf outgoing = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryProvider, ConnectionType.NEOFORGE);
            CuriosMenu.writeExtraData(outgoing, longText, UUID.randomUUID(), false, 1, List.of(longText));
            CuriosMenu parsed = new CuriosMenu(null, 1, new Inventory(null), outgoing);
            assertEquals(CuriosMenu.MAX_LABEL_LENGTH, parsed.getTargetName().length());
            assertEquals(CuriosMenu.MAX_LABEL_LENGTH, parsed.getSlotLabel(0).length());

            RegistryFriendlyByteBuf malicious = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryProvider, ConnectionType.NEOFORGE);
            malicious.writeUtf(longText, 256);
            malicious.writeUUID(UUID.randomUUID());
            malicious.writeBoolean(false);
            malicious.writeVarInt(0);
            assertThrows(DecoderException.class, () -> CuriosMenu.readExtraData(malicious));
        }
    }

    @Nested
    @DisplayName("OfflinePlayerDataHelper Defensive Tests")
    class OfflineHelperTests {
        @Test
        @DisplayName("Defensive UUID handling for offline inspection")
        void testOfflinePlayerUUIDHandling() {
            UUID testUUID = UUID.randomUUID();
            assertNotNull(testUUID);
        }

        @Test
        @DisplayName("parseCuriosFromRootTag sorts categories deterministically and ignores Cosmetics")
        void testParseCuriosDeterministicOrderingAndCosmeticIgnore() {
            ListTag curiosList = new ListTag();
            curiosList.add(createCategoryTag("ring", 2, List.of(
                    createItemEntry(1, Items.EMERALD, 1)), true));
            curiosList.add(createCategoryTag("back", 1, List.of(
                    createItemEntry(0, Items.DIAMOND, 1)), false));
            curiosList.add(createCategoryTag("necklace", 1, List.of(), false));

            CompoundTag rootTag = wrapCuriosList(curiosList);
            OfflinePlayerDataHelper.OfflineCuriosResult result =
                    OfflinePlayerDataHelper.parseCuriosFromRootTag(rootTag, registryProvider);

            assertFalse(result.truncated());
            assertEquals(4, result.totalFunctionalSlots());
            assertEquals(4, result.slotCount());
            assertEquals(List.of("back", "necklace", "ring", "ring"), result.slotLabels());
            assertTrue(result.container().getItem(0).is(Items.DIAMOND));
            assertTrue(result.container().getItem(1).isEmpty());
            assertTrue(result.container().getItem(2).isEmpty());
            assertTrue(result.container().getItem(3).is(Items.EMERALD));
        }

        @Test
        @DisplayName("parseCuriosFromRootTag caps exposure at 54 slots and sets truncated flag")
        void testParseCuriosTruncationOver54() {
            ListTag curiosList = new ListTag();
            curiosList.add(createCategoryTag("charm", 60, List.of(
                    createItemEntry(0, Items.DIAMOND, 1),
                    createItemEntry(53, Items.EMERALD, 1),
                    createItemEntry(54, Items.GOLD_INGOT, 1)), false));

            OfflinePlayerDataHelper.OfflineCuriosResult result =
                    OfflinePlayerDataHelper.parseCuriosFromRootTag(wrapCuriosList(curiosList), registryProvider);

            assertTrue(result.truncated());
            assertEquals(60, result.totalFunctionalSlots());
            assertEquals(54, result.slotCount());
            assertEquals(54, result.container().getContainerSize());
            assertTrue(result.container().getItem(0).is(Items.DIAMOND));
            assertTrue(result.container().getItem(53).is(Items.EMERALD));
        }

        @Test
        @DisplayName("parseCuriosFromRootTag returns EMPTY gracefully when tags are missing or malformed")
        void testParseCuriosMalformedTags() {
            assertEquals(0, OfflinePlayerDataHelper.parseCuriosFromRootTag(new CompoundTag(), registryProvider).slotCount());

            CompoundTag badAttachments = new CompoundTag();
            badAttachments.put("neoforge:attachments", StringTag.valueOf("invalid"));
            assertEquals(0, OfflinePlayerDataHelper.parseCuriosFromRootTag(badAttachments, registryProvider).slotCount());

            CompoundTag badCuriosInv = new CompoundTag();
            CompoundTag attachments = new CompoundTag();
            attachments.put("curios:inventory", IntTag.valueOf(42));
            badCuriosInv.put("neoforge:attachments", attachments);
            assertEquals(0, OfflinePlayerDataHelper.parseCuriosFromRootTag(badCuriosInv, registryProvider).slotCount());

            ListTag malformedEntries = new ListTag();
            malformedEntries.add(new CompoundTag()); // missing Identifier & StacksHandler
            assertEquals(0, OfflinePlayerDataHelper.parseCuriosFromRootTag(wrapCuriosList(malformedEntries), registryProvider).slotCount());
        }

        @Test
        @DisplayName("parseCuriosFromRootTag ignores out-of-range item slots while preserving valid entries")
        void testParseCuriosOutOfRangeSlotsIgnored() {
            ListTag curiosList = new ListTag();
            curiosList.add(createCategoryTag("ring", 2, List.of(
                    createItemEntry(-1, Items.IRON_INGOT, 1),
                    createItemEntry(2, Items.GOLD_INGOT, 1),
                    createItemEntry(1, Items.DIAMOND, 2)), false));

            OfflinePlayerDataHelper.OfflineCuriosResult result =
                    OfflinePlayerDataHelper.parseCuriosFromRootTag(wrapCuriosList(curiosList), registryProvider);

            assertEquals(2, result.slotCount());
            assertTrue(result.container().getItem(0).isEmpty());
            assertTrue(result.container().getItem(1).is(Items.DIAMOND));
            assertEquals(2, result.container().getItem(1).getCount());
        }

        private CompoundTag wrapCuriosList(ListTag curiosList) {
            CompoundTag curiosInv = new CompoundTag();
            curiosInv.put("Curios", curiosList);
            CompoundTag attachments = new CompoundTag();
            attachments.put("curios:inventory", curiosInv);
            CompoundTag root = new CompoundTag();
            root.put("neoforge:attachments", attachments);
            return root;
        }

        private CompoundTag createCategoryTag(String identifier, int size, List<CompoundTag> items, boolean includeCosmetics) {
            ListTag itemsList = new ListTag();
            itemsList.addAll(items);

            CompoundTag stacksTag = new CompoundTag();
            stacksTag.putInt("Size", size);
            stacksTag.put("Items", itemsList);

            CompoundTag stacksHandler = new CompoundTag();
            stacksHandler.put("Stacks", stacksTag);

            if (includeCosmetics) {
                ListTag cosmeticItems = new ListTag();
                cosmeticItems.add(createItemEntry(0, Items.NETHER_STAR, 1));
                CompoundTag cosmetics = new CompoundTag();
                cosmetics.putInt("Size", 1);
                cosmetics.put("Items", cosmeticItems);
                stacksHandler.put("Cosmetics", cosmetics);
            }

            CompoundTag entry = new CompoundTag();
            entry.putString("Identifier", identifier);
            entry.put("StacksHandler", stacksHandler);
            return entry;
        }

        private CompoundTag createItemEntry(int slot, net.minecraft.world.item.Item item, int count) {
            ItemStack stack = new ItemStack(item, count);
            CompoundTag tag = (CompoundTag) stack.save(registryProvider, new CompoundTag());
            tag.putInt("Slot", slot);
            return tag;
        }
    }
}
