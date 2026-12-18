package meowmel.quantumhue.tooltips;

import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderTooltipEvent;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TooltipEventDispatchGuardTest {

    @Test
    void singleDispatchMatchesOnlyActiveInstance() {
        RenderTooltipEvent.PostText active = postText("item");
        RenderTooltipEvent.PostText twin = postText("item");
        AtomicBoolean ran = new AtomicBoolean(false);

        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(active));
        TooltipEventDispatchGuard.dispatch(active, () -> {
            ran.set(true);
            assertTrue(TooltipEventDispatchGuard.isQuantumHueDispatched(active));
            assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(twin));
            assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(null));
        });

        assertTrue(ran.get());
        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(active));
    }

    @Test
    void nestedDispatchRestoresOuterInstanceAfterInnerCompletes() {
        RenderTooltipEvent.PostText outer = postText("outer");
        RenderTooltipEvent.PostText inner = postText("inner");
        RenderTooltipEvent.PostText foreign = postText("vanilla");

        TooltipEventDispatchGuard.dispatch(outer, () -> {
            assertTrue(TooltipEventDispatchGuard.isQuantumHueDispatched(outer));
            assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(inner));

            TooltipEventDispatchGuard.dispatch(inner, () -> {
                assertTrue(TooltipEventDispatchGuard.isQuantumHueDispatched(inner));
                assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(outer));
                assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(foreign));
            });

            assertTrue(TooltipEventDispatchGuard.isQuantumHueDispatched(outer));
            assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(inner));
            assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(foreign));
        });

        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(outer));
        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(inner));
    }

    @Test
    void nonQuantumHueEventPassesThroughWhenIdle() {
        RenderTooltipEvent.PostText vanilla = postText("vanilla");

        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(vanilla));
        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(null));
    }

    @Test
    void exceptionInsideDispatchRestoresPreviousState() {
        RenderTooltipEvent.PostText top = postText("top");
        assertThrows(IllegalStateException.class, () ->
                TooltipEventDispatchGuard.dispatch(top, () -> {
                    assertTrue(TooltipEventDispatchGuard.isQuantumHueDispatched(top));
                    throw new IllegalStateException("listener failed");
                }));
        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(top));

        RenderTooltipEvent.PostText outer = postText("outer");
        RenderTooltipEvent.PostText inner = postText("inner");
        TooltipEventDispatchGuard.dispatch(outer, () -> {
            assertThrows(IllegalStateException.class, () ->
                    TooltipEventDispatchGuard.dispatch(inner, () -> {
                        assertTrue(TooltipEventDispatchGuard.isQuantumHueDispatched(inner));
                        throw new IllegalStateException("inner listener failed");
                    }));
            assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(inner));
            assertTrue(TooltipEventDispatchGuard.isQuantumHueDispatched(outer));
        });
        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(outer));
    }

    @Test
    void rejectsNullDispatchArguments() {
        RenderTooltipEvent.PostText event = postText("item");

        assertThrows(IllegalArgumentException.class, () -> TooltipEventDispatchGuard.dispatch(null, () -> {}));
        assertThrows(IllegalArgumentException.class, () -> TooltipEventDispatchGuard.dispatch(event, null));
        assertFalse(TooltipEventDispatchGuard.isQuantumHueDispatched(event));
    }

    private static RenderTooltipEvent.PostText postText(String label) {
        return new RenderTooltipEvent.PostText(
                ItemStack.EMPTY,
                Collections.singletonList(label),
                10,
                20,
                null,
                100,
                30);
    }
}
