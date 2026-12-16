package meowmel.quantumhue.igi;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import meowmel.quantumhue.igi.BloodMagicCompat.ReflectionBridge;
import meowmel.quantumhue.igi.BloodMagicCompat.SoulNetworkSnapshot;
import meowmel.quantumhue.network.BloodMagicDataResponse;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.storage.WorldSavedData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloodMagicSyncEdgeTest {

    private static final UUID PLAYER = new UUID(91L, 92L);

    @AfterEach
    void cleanup() {
        BloodMagicDataCache.reset();
    }

    @Test
    void responsePacketRoundTripsStatusLpAndOrbTier() {
        BloodMagicDataResponse original = new BloodMagicDataResponse(BloodMagicCompat.STATUS_VALID, 123_456, 5);
        ByteBuf buf = Unpooled.buffer();
        try {
            original.toBytes(buf);
            BloodMagicDataResponse decoded = new BloodMagicDataResponse();
            decoded.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(BloodMagicCompat.STATUS_VALID, decoded.getStatus());
            assertEquals(123_456, decoded.getLp());
            assertEquals(5, decoded.getOrbTier());
        } finally {
            buf.release();
        }
    }

    @Test
    void scheduledUpdateFromPreviousServerDoesNotOverwriteNewServer() {
        Object serverA = new Object();
        Object serverB = new Object();
        long t0 = 100_000L;

        assertTrue(BloodMagicDataCache.applyScheduledUpdate(
                serverB, serverB, BloodMagicCompat.STATUS_VALID, 9_000, 3, t0, t0 + 1_000L));
        assertFalse(BloodMagicDataCache.applyScheduledUpdate(
                serverA, serverB, BloodMagicCompat.STATUS_VALID, 111, 1, t0 + 500L, t0 + 2_000L));

        assertTrue(BloodMagicDataCache.hasValidData(serverB, t0 + 2_000L));
        assertEquals(9_000, BloodMagicDataCache.getLp());
        assertEquals(3, BloodMagicDataCache.getOrbTier());
    }

    @Test
    void scheduledUpdateDelayedBeyondFiveSecondsIsRejected() {
        Object serverA = new Object();
        long received = 200_000L;
        long executed = received + BloodMagicDataCache.STALE_NANOS + 1L;

        assertFalse(BloodMagicDataCache.applyScheduledUpdate(
                serverA, serverA, BloodMagicCompat.STATUS_VALID, 500, 2, received, executed));
        assertFalse(BloodMagicDataCache.hasValidData(serverA, executed));
    }

    @Test
    void delayedDisconnectFromPreviousServerLeavesCurrentServerValid() {
        Object serverA = new Object();
        Object serverB = new Object();
        long t0 = 300_000L;

        assertTrue(BloodMagicDataCache.applyScheduledUpdate(
                serverA, serverA, BloodMagicCompat.STATUS_VALID, 1_000, 1, t0, t0 + 50L));
        assertTrue(BloodMagicDataCache.applyScheduledUpdate(
                serverB, serverB, BloodMagicCompat.STATUS_VALID, 4_200, 4, t0 + 60L, t0 + 100L));

        BloodMagicDataCache.resetForConnection(null);
        assertTrue(BloodMagicDataCache.hasValidData(serverB, t0 + 150L));

        BloodMagicDataCache.resetForConnection(serverA);
        assertTrue(BloodMagicDataCache.hasValidData(serverB, t0 + 200L));
        assertEquals(4_200, BloodMagicDataCache.getLp());

        assertFalse(BloodMagicDataCache.hasValidData(serverA, t0 + 250L));
        assertFalse(BloodMagicDataCache.hasValidData(serverB, t0 + 300L));
    }

    @Test
    void transientInvocationExceptionDoesNotPermanentlyDisableBridge() {
        ReflectionBridge bridge = ReflectionBridge.resolve(
                BloodMagicSyncEdgeTest.class.getClassLoader(),
                FlakyBMData.class.getName(),
                FlakySoulNetwork.class.getName());
        assertFalse(bridge.incompatible);

        FlakyBMData data = new FlakyBMData();
        FlakySoulNetwork network = new FlakySoulNetwork();
        data.soulNetworks.put(PLAYER, network);

        SoulNetworkSnapshot first = bridge.readFromData(data, PLAYER);
        assertEquals(BloodMagicCompat.STATUS_UNAVAILABLE, first.status);
        assertFalse(bridge.incompatible);

        SoulNetworkSnapshot second = bridge.readFromData(data, PLAYER);
        assertEquals(BloodMagicCompat.STATUS_VALID, second.status);
        assertEquals(4_200, second.lp);
        assertEquals(3, second.orbTier);
    }

    public static final class FlakyBMData extends WorldSavedData {
        public static final String ID = "Flaky-BM";
        final Map<UUID, FlakySoulNetwork> soulNetworks = new HashMap<>();

        public FlakyBMData() {
            super(ID);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {}

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound compound) {
            return compound;
        }
    }

    public static final class FlakySoulNetwork {
        private boolean failOnce = true;

        public int getCurrentEssence() {
            if (failOnce) {
                failOnce = false;
                throw new IllegalStateException("transient failure");
            }
            return 4_200;
        }

        public int getOrbTier() {
            return 3;
        }
    }
}
