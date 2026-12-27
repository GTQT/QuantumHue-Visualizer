package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.tooltips.text.TooltipTextLine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaginationHandlerTest {
    private final PaginationHandler pagination = new PaginationHandler();
    private final KeyState keys = new KeyState();
    private final TooltipContent content = tooltip(12);

    private static TooltipContent tooltip(int size) {
        List<TooltipTextLine> lines = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            lines.add(TooltipTextLine.plain(Integer.toString(i)));
        }
        return new TooltipContent("Item", null, lines, null, null);
    }

    private void frame(int height, boolean ctrl, boolean c, boolean z, long time) {
        pagination.calculatePagination(content, height, keys, ctrl, c, z, time);
    }

    @ParameterizedTest
    @ValueSource(ints = {Keyboard.KEY_LCONTROL, Keyboard.KEY_RCONTROL})
    void nextAtLastPageDoesNotSwallowPreviousAfterRelease(int control) {
        boolean ctrl = PaginationHandler.isControlDown(key -> key == control);
        frame(140, ctrl, true, false, 1000);
        assertEquals(2, content.totalPages);
        assertEquals(1, content.getCurrentPage());
        frame(140, ctrl, false, false, 1010);
        frame(140, ctrl, true, false, 1300);
        assertEquals(1, content.getCurrentPage());
        assertEquals(1000, keys.lastSwitchTime);
        frame(140, ctrl, false, false, 1310);
        frame(140, ctrl, false, true, 1320);
        assertEquals(0, content.getCurrentPage());
        assertEquals(1320, keys.lastSwitchTime);
    }

    @Test
    void previousAtFirstPageLeavesNextAvailableImmediately() {
        frame(140, true, false, true, 1000);
        assertEquals(0, content.getCurrentPage());
        assertEquals(0, keys.lastSwitchTime);
        frame(140, false, false, false, 1010);
        assertFalse(keys.wasCtrlPressed);
        assertFalse(keys.wasZPressed);
        frame(140, true, true, false, 1020);
        assertEquals(1, content.getCurrentPage());
        assertEquals(1020, keys.lastSwitchTime);
    }

    @Test
    void realTransitionBlocksAt200ButAllowsANewPressAt201Milliseconds() {
        frame(140, true, true, false, 1000);
        frame(140, true, false, false, 1010);
        frame(140, true, false, true, 1200);
        assertEquals(1, content.getCurrentPage());
        assertEquals(1000, keys.lastSwitchTime);
        frame(140, true, false, false, 1200);
        frame(140, true, false, true, 1201);
        assertEquals(0, content.getCurrentPage());
        assertEquals(1201, keys.lastSwitchTime);
    }

    @ParameterizedTest
    @ValueSource(ints = {240, 60})
    void releaseWhilePaginationIsInactiveAllowsTheNextPress(int height) {
        frame(140, true, true, false, 1000);
        assertTrue(keys.wasCPressed);
        frame(height, false, false, false, 1100);
        assertFalse(content.needsPagination);
        assertFalse(keys.wasCtrlPressed);
        assertFalse(keys.wasCPressed);
        assertEquals(0, content.getCurrentPage());
        assertEquals(1000, keys.lastSwitchTime);
        frame(140, true, true, false, 1300);
        assertEquals(1, content.getCurrentPage());
    }

    @Test
    void heldKeysDoNotRepeatOrTurnIntoFreshPressesAfterResizing() {
        frame(112, true, true, false, 1000);
        frame(112, true, true, false, 1300);
        assertEquals(1, content.getCurrentPage());
        assertEquals(1000, keys.lastSwitchTime);
        frame(112, true, false, false, 1310);
        frame(112, true, true, false, 1320);
        assertEquals(2, content.getCurrentPage());
        frame(140, true, true, false, 1600);
        assertEquals(1, content.getCurrentPage());
        assertEquals("6", content.currentPageLines.get(0).text);
        assertEquals(1320, keys.lastSwitchTime);
        frame(112, true, true, false, 1610);
        assertEquals(1, content.getCurrentPage());
    }

    @Test
    void resizingOntoTheLastPageDoesNotChargeForANewNextPress() {
        frame(112, true, true, false, 1000);
        frame(112, true, false, false, 1010);
        frame(112, true, true, false, 1300);
        assertEquals(2, content.getCurrentPage());
        frame(112, true, false, false, 1310);
        frame(140, true, true, false, 1600);
        assertEquals(1, content.getCurrentPage());
        assertEquals(1300, keys.lastSwitchTime);
        frame(140, true, false, false, 1610);
        frame(140, true, false, true, 1620);
        assertEquals(0, content.getCurrentPage());
        assertEquals(1620, keys.lastSwitchTime);
    }

    @Test
    void modifierAloneAndConflictingChordsDoNotTriggerTransitions() {
        boolean noCtrl = PaginationHandler.isControlDown(key -> key == Keyboard.KEY_C);
        frame(112, noCtrl, true, false, 1000);
        frame(112, true, true, false, 1250);
        frame(112, true, false, false, 1300);
        frame(112, true, true, true, 1550);
        frame(112, true, true, false, 1800);
        assertEquals(0, content.getCurrentPage());
        assertEquals(0, keys.lastSwitchTime);
    }
}
