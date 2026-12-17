package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.tooltips.text.TooltipTextRenderer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TooltipContentAndVisualCacheTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void resolveContentPreservesPageAndKeyStateAndClampsWhenLinesShrink() {
        ItemStack stack = new ItemStack(Items.CLOCK);
        TooltipSessionKey key = new TooltipSessionKey(
                1L, HoverSourceKey.containerSlot(3, 3), StableItemSubtype.of(stack));
        TooltipState state = new TooltipState("qh-session-7", key);
        TooltipContentExtractor extractor = new TooltipContentExtractor();
        PaginationHandler pagination = new PaginationHandler();

        TooltipContent first = state.resolveContent(
                buildLines("Time Bottle", 24), stack, extractor,
                "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        pagination.calculatePagination(first, 180, state.keyState, true, true, false, 1000L);
        pagination.calculatePagination(first, 180, state.keyState, true, false, false, 1050L);
        pagination.calculatePagination(first, 180, state.keyState, true, true, false, 1400L);
        assertEquals(2, first.getCurrentPage());
        assertEquals(1400L, state.keyState.lastSwitchTime);
        assertEquals("qh-session-7\u00002", TooltipTextRenderer.typewriterClockKey(first));

        List<String> updatedSameLen = buildLines("Time Bottle", 24);
        updatedSameLen.set(1, "Tick: 2");
        TooltipContent second = state.resolveContent(
                updatedSameLen, stack, extractor, "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        assertEquals(2, second.getCurrentPage());
        assertEquals(1400L, state.keyState.lastSwitchTime);

        int maxPerPage = second.maxLinesPerPage;
        TooltipContent shrunkTwoPages = state.resolveContent(
                buildLines("Time Bottle", maxPerPage + 2), stack, extractor,
                "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        assertEquals(1, shrunkTwoPages.getCurrentPage());

        TooltipContent shrunkEmpty = state.resolveContent(
                Collections.singletonList("Time Bottle"), stack, extractor,
                "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        assertEquals(0, shrunkEmpty.getCurrentPage());
    }

    @Test
    void refreshesVisualMetadataAndExplicitlyClearsStaleAspectsWithoutResettingSession() {
        TooltipHoverSessionManager manager = new TooltipHoverSessionManager();
        Object screen = new Object();
        HoverSourceKey slot = HoverSourceKey.containerSlot(4, 4);
        StubMetadataProvider metadata = new StubMetadataProvider();
        TooltipContentExtractor extractor = new TooltipContentExtractor();

        ItemStack withAspect = aspectTaggedApple(5);
        TooltipHoverSessionManager.SessionResult r1 = manager.resolveHover(screen, slot, withAspect, metadata);
        TooltipContent content = r1.state.resolveContent(
                Arrays.asList("Apple", "Tasty"), withAspect, extractor,
                "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        r1.state.applyVisualMetadata(content, true, true);
        assertEquals("ASPECT:5", r1.state.getAspects());
        assertEquals("ASPECT:5", content.aspects);
        assertTrue(content.shouldShowAspects());
        assertEquals(1, metadata.calls.get());

        TooltipHoverSessionManager.SessionResult r2 = manager.resolveHover(screen, slot, withAspect, metadata);
        assertFalse(r2.newSession);
        assertFalse(r2.visualMetadataRefreshed);
        assertEquals(1, metadata.calls.get());

        ItemStack emptyAspect = aspectTaggedApple(0);
        TooltipHoverSessionManager.SessionResult r3 = manager.resolveHover(screen, slot, emptyAspect, metadata);
        r3.state.applyVisualMetadata(content, true, true);
        assertFalse(r3.newSession);
        assertTrue(r3.visualMetadataRefreshed);
        assertSame(r1.state, r3.state);
        assertEquals(r1.state.sessionId, r3.state.sessionId);
        assertNull(r3.state.getAspects());
        assertNull(content.aspects);
        assertFalse(content.shouldShowAspects());
        assertEquals("FOOD:0", content.foodInfo);
        assertEquals(2, metadata.calls.get());
    }

    @Test
    void contentCacheInvalidatesWhenFontOrWidthConstraintChanges() {
        ItemStack stack = new ItemStack(Items.CLOCK);
        TooltipSessionKey key = new TooltipSessionKey(
                1L, HoverSourceKey.containerSlot(0, 0), StableItemSubtype.of(stack));
        TooltipState state = new TooltipState("qh-session-9", key);
        TooltipContentExtractor extractor = new TooltipContentExtractor();
        List<String> lines = Arrays.asList("Clock", "Description");

        TooltipContent c1 = state.resolveContent(
                lines, stack, extractor, "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        TooltipContent c2 = state.resolveContent(
                lines, stack, extractor, "fontA", 225, false, (s, w) -> Collections.singletonList(s));
        TooltipContent c3 = state.resolveContent(
                lines, stack, extractor, "fontB", 225, false, (s, w) -> Collections.singletonList(s));
        TooltipContent c4 = state.resolveContent(
                lines, stack, extractor, "fontB", 180, false, (s, w) -> Collections.singletonList(s));

        assertSame(c1, c2);
        assertTrue(c2 != c3);
        assertTrue(c3 != c4);
    }

    private static ItemStack aspectTaggedApple(int aspects) {
        ItemStack stack = new ItemStack(Items.APPLE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("storedAspects", aspects);
        stack.setTagCompound(tag);
        return stack;
    }

    private static List<String> buildLines(String title, int bodyCount) {
        List<String> lines = new ArrayList<>(bodyCount + 1);
        lines.add(title);
        for (int i = 0; i < bodyCount; i++) {
            lines.add("Body line " + i);
        }
        return lines;
    }

    private static final class StubMetadataProvider implements TooltipState.VisualMetadataProvider {
        final AtomicInteger calls = new AtomicInteger();

        @Override
        public TooltipColors resolveColors(ItemStack stack) {
            calls.incrementAndGet();
            int count = stack.hasTagCompound() ? stack.getTagCompound().getInteger("storedAspects") : 0;
            return new TooltipColors(0xF0100010, 0xFF000000 + count, 0xFF000000 + count);
        }

        @Override
        public Object resolveAspects(ItemStack stack) {
            int count = stack.hasTagCompound() ? stack.getTagCompound().getInteger("storedAspects") : 0;
            return count > 0 ? "ASPECT:" + count : null;
        }

        @Override
        public Object resolveFoodInfo(ItemStack stack) {
            int count = stack.hasTagCompound() ? stack.getTagCompound().getInteger("storedAspects") : 0;
            return "FOOD:" + count;
        }
    }
}
