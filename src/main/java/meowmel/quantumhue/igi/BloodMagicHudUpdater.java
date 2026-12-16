package meowmel.quantumhue.igi;

import meowmel.quantumhue.network.BloodMagicDataRequest;
import meowmel.quantumhue.network.PacketHandler;
import net.minecraft.client.Minecraft;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.ref.WeakReference;

@SideOnly(Side.CLIENT)
public class BloodMagicHudUpdater {

    private static final long REQUEST_INTERVAL_NANOS = 1_000_000_000L;

    private long lastRequestNanos;
    private boolean hasRequested;
    private WeakReference<Object> lastPolledConnection = new WeakReference<>(null);
    private volatile boolean pendingReset;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (pendingReset) {
            pendingReset = false;
            hasRequested = false;
            lastRequestNanos = 0L;
        }
        if (!IGI.usesBloodMagic()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            lastPolledConnection = new WeakReference<>(null);
            return;
        }
        Object activeConnection = mc.getConnection();
        if (activeConnection != lastPolledConnection.get()) {
            lastPolledConnection = new WeakReference<>(activeConnection);
            hasRequested = false;
            lastRequestNanos = 0L;
        }
        long now = System.nanoTime();
        if (!hasRequested || now - lastRequestNanos >= REQUEST_INTERVAL_NANOS) {
            hasRequested = true;
            lastRequestNanos = now;
            PacketHandler.sendToServer(new BloodMagicDataRequest());
        }
    }

    @SubscribeEvent
    public void onClientDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Object disconnected = event.getHandler();
        pendingReset = true;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && disconnected != null) {
            mc.addScheduledTask(() -> BloodMagicDataCache.resetForConnection(disconnected));
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld() != null && event.getWorld().isRemote) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.world == event.getWorld()) {
                BloodMagicDataCache.resetForConnection(mc.getConnection());
                pendingReset = true;
            }
        }
    }
}
