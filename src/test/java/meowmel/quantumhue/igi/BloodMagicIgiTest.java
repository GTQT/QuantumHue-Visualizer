package meowmel.quantumhue.igi;

import meowmel.quantumhue.igi.BloodMagicCompat.ReflectionBridge;
import meowmel.quantumhue.igi.BloodMagicCompat.SoulNetworkSnapshot;
import meowmel.quantumhue.igi.info.BloodMagicLpInfo;
import meowmel.quantumhue.igi.info.BloodMagicOrbTierInfo;
import meowmel.quantumhue.network.BloodMagicDataRequest.RequestThrottle;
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

class BloodMagicIgiTest {

    private static final UUID PLAYER_A = new UUID(10L, 20L);
    private static final UUID PLAYER_B = new UUID(30L, 40L);

    @AfterEach
    void cleanupState() {
        BloodMagicDataCache.reset();
        IGI.clearAll();
    }

    @Test
    void reflectionBridgeReadsWithoutMutatingAbsentNetwork() {
        ReflectionBridge bridge = ReflectionBridge.resolve(
                BloodMagicIgiTest.class.getClassLoader(),
                FakeBMWorldSavedData.class.getName(),
                FakeSoulNetwork.class.getName());
        assertFalse(bridge.incompatible);
        assertEquals("Fake-BM-Networks", bridge.dataId);

        assertEquals(BloodMagicCompat.STATUS_NO_NETWORK, bridge.readFromData(null, PLAYER_A).status);

        FakeBMWorldSavedData data = new FakeBMWorldSavedData();
        data.putNetwork(PLAYER_A, new FakeSoulNetwork(0, 1));
        data.setDirty(false);

        SoulNetworkSnapshot absent = bridge.readFromData(data, PLAYER_B);
        assertEquals(BloodMagicCompat.STATUS_NO_NETWORK, absent.status);
        assertEquals(1, data.size());
        assertFalse(data.isDirty());

        SoulNetworkSnapshot present = bridge.readFromData(data, PLAYER_A);
        assertEquals(BloodMagicCompat.STATUS_VALID, present.status);
        assertEquals(0, present.lp);
        assertEquals(1, present.orbTier);
    }

    @Test
    void reflectionBridgeDisablesOnIncompatibleClass() {
        ReflectionBridge badField = ReflectionBridge.resolve(
                BloodMagicIgiTest.class.getClassLoader(),
                IncompatibleWorldSavedData.class.getName(),
                FakeSoulNetwork.class.getName());
        assertTrue(badField.incompatible);
        assertEquals(BloodMagicCompat.STATUS_UNAVAILABLE, badField.readFromData(null, PLAYER_A).status);
    }

    @Test
    void throttleDropsRapidAndInFlightRequestsUntilReleasedAndIntervalMet() {
        RequestThrottle throttle = new RequestThrottle();
        Object conn1 = new Object();
        Object conn2 = new Object();

        assertTrue(throttle.tryAcquire(conn1, 1_000L));
        assertFalse(throttle.tryAcquire(conn1, 2_000_000_000L));
        assertTrue(throttle.tryAcquire(conn2, 1_000L));

        throttle.release(conn1);
        assertFalse(throttle.tryAcquire(conn1, 1_000L + RequestThrottle.MIN_INTERVAL_NANOS - 1L));
        assertTrue(throttle.tryAcquire(conn1, 1_000L + RequestThrottle.MIN_INTERVAL_NANOS));
        throttle.release(conn1);
        throttle.release(conn2);
    }

    @Test
    void clientCacheResetsOnConnectionSwitchAndExpiresAfterFiveSeconds() {
        Object conn1 = new Object();
        Object conn2 = new Object();
        long start = 10_000L;

        BloodMagicDataCache.update(conn1, BloodMagicCompat.STATUS_VALID, 500, 2, start);
        assertTrue(BloodMagicDataCache.hasValidData(conn1, start + BloodMagicDataCache.STALE_NANOS));
        assertFalse(BloodMagicDataCache.hasValidData(conn1, start + BloodMagicDataCache.STALE_NANOS + 1L));

        BloodMagicDataCache.update(conn1, BloodMagicCompat.STATUS_VALID, 500, 2, start);
        assertFalse(BloodMagicDataCache.hasValidData(conn2, start + 1_000L));
        assertFalse(BloodMagicDataCache.hasValidData(conn1, start + 2_000L));
    }

    @Test
    void igiLineHidesOnNoNetworkAndShowsZeroOnValidNetwork() {
        Object conn = new Object();
        long now = 50_000L;
        BloodMagicLpInfo lpInfo = new BloodMagicLpInfo(
                () -> BloodMagicDataCache.hasValidData(conn, now), BloodMagicDataCache::getLp);
        BloodMagicOrbTierInfo tierInfo = new BloodMagicOrbTierInfo(
                () -> BloodMagicDataCache.hasValidData(conn, now), BloodMagicDataCache::getOrbTier);

        HudGroup group = IGI.register()
                .info("FPS: 60")
                .infoConditional(() -> BloodMagicDataCache.hasValidData(conn, now), true,
                        "血魔法: LP: ", lpInfo, " 宝珠阶数: ", tierInfo)
                .builder();

        assertTrue(IGI.usesBloodMagic());

        BloodMagicDataCache.update(conn, BloodMagicCompat.STATUS_NO_NETWORK, 0, 0, now);
        assertEquals(1, group.visibleLineCount());
        assertFalse(group.getLines().get(1).isVisible());

        BloodMagicDataCache.update(conn, BloodMagicCompat.STATUS_VALID, 0, 1, now);
        assertEquals(2, group.visibleLineCount());
        assertTrue(group.getLines().get(1).isVisible());
        assertEquals("血魔法: LP: 0 宝珠阶数: 1", group.getLines().get(1).build());
    }

    public static final class FakeBMWorldSavedData extends WorldSavedData {
        public static final String ID = "Fake-BM-Networks";
        private final Map<UUID, FakeSoulNetwork> soulNetworks = new HashMap<>();

        public FakeBMWorldSavedData() {
            super(ID);
        }

        void putNetwork(UUID id, FakeSoulNetwork network) {
            soulNetworks.put(id, network);
        }

        int size() {
            return soulNetworks.size();
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {}

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound compound) {
            return compound;
        }
    }

    public static final class FakeSoulNetwork {
        private final int essence;
        private final int orbTier;

        FakeSoulNetwork(int essence, int orbTier) {
            this.essence = essence;
            this.orbTier = orbTier;
        }

        public int getCurrentEssence() {
            return essence;
        }

        public int getOrbTier() {
            return orbTier;
        }
    }

    public static final class IncompatibleWorldSavedData extends WorldSavedData {
        private final String soulNetworks = "not-a-map";

        public IncompatibleWorldSavedData() {
            super("bad");
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {}

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound compound) {
            return compound;
        }
    }
}
