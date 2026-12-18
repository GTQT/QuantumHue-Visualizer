package meowmel.quantumhue.tooltips;

import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Tracks the exact {@link RenderTooltipEvent.PostText} instance dispatched by QuantumHue
 * so ScalingGUIs only skips its unmatched {@code popMatrix()} for QuantumHue-taken tooltips.
 */
@SideOnly(Side.CLIENT)
public final class TooltipEventDispatchGuard {

    private static RenderTooltipEvent.PostText activePostText;

    private TooltipEventDispatchGuard() {
    }

    public static void dispatch(RenderTooltipEvent.PostText event, Runnable dispatcher) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        if (dispatcher == null) {
            throw new IllegalArgumentException("dispatcher must not be null");
        }
        RenderTooltipEvent.PostText previous = activePostText;
        activePostText = event;
        try {
            dispatcher.run();
        } finally {
            activePostText = previous;
        }
    }

    public static boolean isQuantumHueDispatched(RenderTooltipEvent.PostText event) {
        return event != null && event == activePostText;
    }
}
