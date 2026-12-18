package meowmel.quantumhue.mixins.scalingguis;

import meowmel.quantumhue.tooltips.TooltipEventDispatchGuard;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents ScalingGUIs from calling an unmatched {@code GlStateManager.popMatrix()}
 * when QuantumHue canceled {@link RenderTooltipEvent.Pre} and manually posted {@link RenderTooltipEvent.PostText}.
 */
@SideOnly(Side.CLIENT)
@Pseudo
@Mixin(targets = "spazley.scalingguis.handlers.ClientEventHandler", remap = false)
public abstract class ClientEventHandlerMixin {

    @Inject(
            method = "onPostRenderTooltip(Lnet/minecraftforge/client/event/RenderTooltipEvent$PostText;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void quantumhue$skipUnmatchedPop(RenderTooltipEvent.PostText event, CallbackInfo ci) {
        if (TooltipEventDispatchGuard.isQuantumHueDispatched(event)) {
            ci.cancel();
        }
    }
}
