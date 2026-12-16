package meowmel.quantumhue.network;

import io.netty.buffer.ByteBuf;
import meowmel.quantumhue.igi.BloodMagicCompat;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.Map;
import java.util.WeakHashMap;

public class BloodMagicDataRequest implements IMessage {

    public BloodMagicDataRequest() {}

    @Override
    public void fromBytes(ByteBuf buf) {}

    @Override
    public void toBytes(ByteBuf buf) {}

    public static final class RequestThrottle {

        public static final long MIN_INTERVAL_NANOS = 500_000_000L;
        private final Map<Object, Slot> slots = new WeakHashMap<>();

        public synchronized boolean tryAcquire(Object key, long nowNanos) {
            if (key == null) {
                return false;
            }
            Slot slot = slots.get(key);
            if (slot == null) {
                slot = new Slot(nowNanos);
                slots.put(key, slot);
                return true;
            }
            if (slot.inFlight) {
                return false;
            }
            if (nowNanos - slot.lastAcceptedNanos < MIN_INTERVAL_NANOS) {
                return false;
            }
            slot.lastAcceptedNanos = nowNanos;
            slot.inFlight = true;
            return true;
        }

        public synchronized void release(Object key) {
            if (key == null) {
                return;
            }
            Slot slot = slots.get(key);
            if (slot != null) {
                slot.inFlight = false;
            }
        }

        public synchronized void forget(Object key) {
            if (key != null) {
                slots.remove(key);
            }
        }

        private static final class Slot {
            long lastAcceptedNanos;
            boolean inFlight;

            Slot(long lastAcceptedNanos) {
                this.lastAcceptedNanos = lastAcceptedNanos;
                this.inFlight = true;
            }
        }
    }

    public static class Handler implements IMessageHandler<BloodMagicDataRequest, IMessage> {

        private static final RequestThrottle THROTTLE = new RequestThrottle();

        @Override
        public IMessage onMessage(BloodMagicDataRequest message, MessageContext ctx) {
            if (!Loader.isModLoaded("bloodmagic")) {
                return null;
            }
            NetHandlerPlayServer connection = ctx.getServerHandler();
            if (connection == null) {
                return null;
            }
            EntityPlayerMP player = connection.player;
            if (player == null || player.server == null) {
                return null;
            }
            if (!THROTTLE.tryAcquire(connection, System.nanoTime())) {
                return null;
            }
            boolean scheduled = false;
            try {
                player.server.addScheduledTask(() -> {
                    try {
                        EntityPlayerMP current = connection.player;
                        if (current == null
                                || current.connection != connection
                                || !connection.getNetworkManager().isChannelOpen()
                                || current.hasDisconnected()) {
                            THROTTLE.forget(connection);
                            return;
                        }
                        BloodMagicCompat.SoulNetworkSnapshot snapshot = BloodMagicCompat.queryReadOnly(current);
                        PacketHandler.sendTo(
                                new BloodMagicDataResponse(snapshot.status, snapshot.lp, snapshot.orbTier), current);
                    } finally {
                        THROTTLE.release(connection);
                    }
                });
                scheduled = true;
            } finally {
                if (!scheduled) {
                    THROTTLE.release(connection);
                }
            }
            return null;
        }
    }
}
