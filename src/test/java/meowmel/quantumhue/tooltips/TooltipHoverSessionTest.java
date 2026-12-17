package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.tooltips.text.TooltipTextRenderer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TooltipHoverSessionTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void tickingStoredTimeKeepsHoverSessionAndTypewriterKeyStable() {
        TooltipHoverSessionManager manager = new TooltipHoverSessionManager();
        Object screen = new Object();
        HoverSourceKey slot = HoverSourceKey.containerSlot(12, 12);
        TooltipContentExtractor extractor = new TooltipContentExtractor();

        ItemStack t1 = timeBottleStack(20);
        TooltipHoverSessionManager.SessionResult r1 = manager.resolveHover(screen, slot, t1, null);
        TooltipContent c1 = r1.state.resolveContent(
                Arrays.asList("Time Bottle", "Stored: 00:01"), t1, extractor,
                "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        String clock1 = TooltipTextRenderer.typewriterClockKey(c1);

        ItemStack t2 = timeBottleStack(21);
        TooltipHoverSessionManager.SessionResult r2 = manager.resolveHover(screen, slot, t2, null);
        TooltipContent c2 = r2.state.resolveContent(
                Arrays.asList("Time Bottle", "Stored: 00:02"), t2, extractor,
                "fontA", 225, false, (s, w) -> Collections.singletonList(s));

        assertTrue(r1.newSession);
        assertFalse(r2.newSession);
        assertSame(r1.state, r2.state);
        assertEquals(r1.state.sessionId, r2.state.sessionId);
        assertEquals(clock1, TooltipTextRenderer.typewriterClockKey(c2));
    }

    @Test
    void invalidatesSessionOnSlotChangeAndLeaveHover() {
        TooltipHoverSessionManager manager = new TooltipHoverSessionManager();
        Object screen = new Object();
        ItemStack stack = timeBottleStack(10);

        TooltipHoverSessionManager.SessionResult s1 =
                manager.resolveHover(screen, HoverSourceKey.containerSlot(0, 0), stack, null);
        TooltipHoverSessionManager.SessionResult s2 =
                manager.resolveHover(screen, HoverSourceKey.containerSlot(1, 1), stack, null);
        assertTrue(s2.newSession);
        assertNotEquals(s1.state.sessionId, s2.state.sessionId);

        manager.onLeaveHover();
        TooltipHoverSessionManager.SessionResult s3 =
                manager.resolveHover(screen, HoverSourceKey.containerSlot(1, 1), stack, null);
        assertTrue(s3.newSession);
        assertNotEquals(s2.state.sessionId, s3.state.sessionId);
    }

    @Test
    void invalidatesSessionOnScreenHeiCellEquipmentAndSubtypeChange() {
        TooltipHoverSessionManager manager = new TooltipHoverSessionManager();
        Object screenA = new Object();
        Object screenB = new Object();
        ItemStack stack = timeBottleStack(10);

        TooltipHoverSessionManager.SessionResult s1 =
                manager.resolveHover(screenA, HoverSourceKey.containerSlot(1, 1), stack, null);
        TooltipHoverSessionManager.SessionResult s2 =
                manager.resolveHover(screenB, HoverSourceKey.containerSlot(1, 1), stack, null);
        assertTrue(s2.screenChanged);
        assertTrue(s2.newSession);
        assertNotEquals(s1.state.sessionId, s2.state.sessionId);

        TooltipHoverSessionManager.SessionResult hei1 = manager.resolveHover(
                screenB, HoverSourceKey.heiTarget("list", new Rectangle(10, 10, 18, 18)), stack, null);
        TooltipHoverSessionManager.SessionResult hei2 = manager.resolveHover(
                screenB, HoverSourceKey.heiTarget("list", new Rectangle(28, 10, 18, 18)), stack, null);
        assertTrue(hei2.newSession);
        assertNotEquals(hei1.state.sessionId, hei2.state.sessionId);

        HoverSourceKey mainHand = HoverSourceKey.equipmentSlot(EntityEquipmentSlot.MAINHAND);
        HoverSourceKey offHand = HoverSourceKey.equipmentSlot(EntityEquipmentSlot.OFFHAND);
        assertNotEquals(mainHand, offHand);

        ItemStack differentItem = new ItemStack(Items.COMPASS);
        TooltipHoverSessionManager.SessionResult swapped = manager.resolveHover(
                screenB, HoverSourceKey.heiTarget("list", new Rectangle(28, 10, 18, 18)), differentItem, null);
        assertTrue(swapped.newSession);
        assertNotEquals(hei2.state.sessionId, swapped.state.sessionId);
    }

    @Test
    void invalidatesSessionKeyOnSameSlotTinkerMaterialSwapWhileKeepingDynamicStateStable() {
        TooltipHoverSessionManager manager = new TooltipHoverSessionManager();
        Object screen = new Object();
        HoverSourceKey sameSlot = HoverSourceKey.containerSlot(4, 4);

        ItemStack stoneTick1 = tinkerPartStack("stone", 5, 100);
        ItemStack stoneTick2 = tinkerPartStack("stone", 12, 125);
        ItemStack ironPart = tinkerPartStack("iron", 12, 125);

        TooltipSessionKey stoneKey1 = new TooltipSessionKey(1L, sameSlot, StableItemSubtype.of(stoneTick1));
        TooltipSessionKey stoneKey2 = new TooltipSessionKey(1L, sameSlot, StableItemSubtype.of(stoneTick2));
        TooltipSessionKey ironKey = new TooltipSessionKey(1L, sameSlot, StableItemSubtype.of(ironPart));
        assertEquals(stoneKey1, stoneKey2);
        assertNotEquals(stoneKey1, ironKey);

        TooltipHoverSessionManager.SessionResult r1 = manager.resolveHover(screen, sameSlot, stoneTick1, null);
        TooltipHoverSessionManager.SessionResult r2 = manager.resolveHover(screen, sameSlot, stoneTick2, null);
        TooltipHoverSessionManager.SessionResult r3 = manager.resolveHover(screen, sameSlot, ironPart, null);

        assertTrue(r1.newSession);
        assertFalse(r2.newSession);
        assertSame(r1.state, r2.state);
        assertEquals(r1.state.sessionId, r2.state.sessionId);

        assertTrue(r3.newSession);
        assertNotEquals(r2.state.sessionId, r3.state.sessionId);
    }

    private static ItemStack tinkerPartStack(String material, int durability, int storedTime) {
        ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE, 1, durability);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Material", material);
        tag.setInteger("storedTime", storedTime);
        stack.setTagCompound(tag);
        return stack;
    }

    private static ItemStack timeBottleStack(int storedTime) {
        ItemStack stack = new ItemStack(Items.CLOCK);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("storedTime", storedTime);
        stack.setTagCompound(tag);
        return stack;
    }
}
