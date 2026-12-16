package meowmel.quantumhue.igi;

import meowmel.quantumhue.QuantumHue;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.Loader;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.UUID;

public final class BloodMagicCompat {

    public static final byte STATUS_UNAVAILABLE = 0;
    public static final byte STATUS_NO_NETWORK = 1;
    public static final byte STATUS_VALID = 2;

    static final String BM_DATA_CLASS = "WayofTime.bloodmagic.core.data.BMWorldSavedData";
    static final String BM_NETWORK_CLASS = "WayofTime.bloodmagic.core.data.SoulNetwork";
    static final String DEFAULT_DATA_ID = "BloodMagic-SoulNetworks";

    private static ReflectionBridge bridge;
    private static boolean disabled;
    private static boolean loggedIncompatibility;

    private BloodMagicCompat() {}

    public static SoulNetworkSnapshot queryReadOnly(EntityPlayerMP player) {
        if (!Loader.isModLoaded("bloodmagic")) {
            return SoulNetworkSnapshot.UNAVAILABLE;
        }
        if (player == null || player.world == null || player.world.isRemote) {
            return SoulNetworkSnapshot.UNAVAILABLE;
        }
        ReflectionBridge active = ensureBridge();
        if (active == null) {
            return SoulNetworkSnapshot.UNAVAILABLE;
        }
        MinecraftServer server = player.getServer();
        if (server == null || server.worlds == null || server.worlds.length == 0) {
            return SoulNetworkSnapshot.UNAVAILABLE;
        }
        World overworld = server.getWorld(0);
        if (overworld == null || overworld.isRemote) {
            return SoulNetworkSnapshot.UNAVAILABLE;
        }
        MapStorage storage = overworld.getMapStorage();
        if (storage == null) {
            return SoulNetworkSnapshot.UNAVAILABLE;
        }
        WorldSavedData data = storage.getOrLoadData(active.dataClass, active.dataId);
        SoulNetworkSnapshot snapshot = active.readFromData(data, player.getUniqueID());
        if (active.incompatible) {
            disableOnce(active.incompatibilityReason);
            return SoulNetworkSnapshot.UNAVAILABLE;
        }
        return snapshot;
    }

    private static ReflectionBridge ensureBridge() {
        if (disabled) {
            return null;
        }
        if (bridge == null) {
            ReflectionBridge resolved = ReflectionBridge.resolve(
                    BloodMagicCompat.class.getClassLoader(), BM_DATA_CLASS, BM_NETWORK_CLASS);
            if (resolved.incompatible) {
                disableOnce(resolved.incompatibilityReason);
                return null;
            }
            bridge = resolved;
        }
        return bridge;
    }

    private static void disableOnce(String reason) {
        disabled = true;
        bridge = null;
        if (!loggedIncompatibility) {
            loggedIncompatibility = true;
            QuantumHue.LOGGER.warn("[IGI-BloodMagic] Disabling BloodMagic HUD bridge due to incompatible internals: {}",
                    reason);
        }
    }

    public static final class SoulNetworkSnapshot {

        public static final SoulNetworkSnapshot UNAVAILABLE = new SoulNetworkSnapshot(STATUS_UNAVAILABLE, 0, 0);
        public static final SoulNetworkSnapshot NO_NETWORK = new SoulNetworkSnapshot(STATUS_NO_NETWORK, 0, 0);

        public final byte status;
        public final int lp;
        public final int orbTier;

        private SoulNetworkSnapshot(byte status, int lp, int orbTier) {
            this.status = status;
            this.lp = lp;
            this.orbTier = orbTier;
        }

        public static SoulNetworkSnapshot valid(int lp, int orbTier) {
            return new SoulNetworkSnapshot(STATUS_VALID, lp, orbTier);
        }
    }

    static final class ReflectionBridge {

        final Class<? extends WorldSavedData> dataClass;
        final String dataId;
        final Field soulNetworksField;
        final Class<?> networkClass;
        final Method getCurrentEssence;
        final Method getOrbTier;
        boolean incompatible;
        String incompatibilityReason;

        private ReflectionBridge(Class<? extends WorldSavedData> dataClass, String dataId, Field soulNetworksField,
                                 Class<?> networkClass, Method getCurrentEssence, Method getOrbTier) {
            this.dataClass = dataClass;
            this.dataId = dataId;
            this.soulNetworksField = soulNetworksField;
            this.networkClass = networkClass;
            this.getCurrentEssence = getCurrentEssence;
            this.getOrbTier = getOrbTier;
        }

        private ReflectionBridge(String incompatibilityReason) {
            this.dataClass = null;
            this.dataId = DEFAULT_DATA_ID;
            this.soulNetworksField = null;
            this.networkClass = null;
            this.getCurrentEssence = null;
            this.getOrbTier = null;
            this.incompatible = true;
            this.incompatibilityReason = incompatibilityReason;
        }

        static ReflectionBridge resolve(ClassLoader classLoader, String dataClassName, String networkClassName) {
            try {
                Class<?> rawDataClass = Class.forName(dataClassName, false, classLoader);
                if (!WorldSavedData.class.isAssignableFrom(rawDataClass)) {
                    return new ReflectionBridge(dataClassName + " does not extend WorldSavedData");
                }
                @SuppressWarnings("unchecked")
                Class<? extends WorldSavedData> savedDataClass = (Class<? extends WorldSavedData>) rawDataClass;
                String resolvedId = readStaticId(savedDataClass);

                Field networksField = savedDataClass.getDeclaredField("soulNetworks");
                if (!Map.class.isAssignableFrom(networksField.getType())) {
                    return new ReflectionBridge("soulNetworks field is not a Map");
                }
                networksField.setAccessible(true);

                Class<?> netClass = Class.forName(networkClassName, false, classLoader);
                Method essenceMethod = netClass.getMethod("getCurrentEssence");
                Method orbTierMethod = netClass.getMethod("getOrbTier");
                if (essenceMethod.getReturnType() != int.class || orbTierMethod.getReturnType() != int.class) {
                    return new ReflectionBridge("SoulNetwork getters do not return int");
                }
                return new ReflectionBridge(savedDataClass, resolvedId, networksField,
                        netClass, essenceMethod, orbTierMethod);
            } catch (ReflectiveOperationException | LinkageError | SecurityException failure) {
                return new ReflectionBridge(failure.toString());
            }
        }

        SoulNetworkSnapshot readFromData(WorldSavedData data, UUID playerId) {
            if (incompatible) {
                return SoulNetworkSnapshot.UNAVAILABLE;
            }
            if (playerId == null) {
                return SoulNetworkSnapshot.UNAVAILABLE;
            }
            if (data == null) {
                return SoulNetworkSnapshot.NO_NETWORK;
            }
            if (!dataClass.isInstance(data)) {
                markIncompatible("unexpected WorldSavedData instance: " + data.getClass().getName());
                return SoulNetworkSnapshot.UNAVAILABLE;
            }
            try {
                Object mapObj = soulNetworksField.get(data);
                if (mapObj == null) {
                    return SoulNetworkSnapshot.NO_NETWORK;
                }
                if (!(mapObj instanceof Map)) {
                    markIncompatible("soulNetworks value is not a Map");
                    return SoulNetworkSnapshot.UNAVAILABLE;
                }
                Object network = ((Map<?, ?>) mapObj).get(playerId);
                if (network == null) {
                    return SoulNetworkSnapshot.NO_NETWORK;
                }
                if (!networkClass.isInstance(network)) {
                    markIncompatible("unexpected SoulNetwork instance: " + network.getClass().getName());
                    return SoulNetworkSnapshot.UNAVAILABLE;
                }
                int lp = ((Integer) getCurrentEssence.invoke(network)).intValue();
                int orbTier = ((Integer) getOrbTier.invoke(network)).intValue();
                return SoulNetworkSnapshot.valid(lp, orbTier);
            } catch (InvocationTargetException failure) {
                return SoulNetworkSnapshot.UNAVAILABLE;
            } catch (IllegalAccessException | LinkageError | SecurityException failure) {
                markIncompatible(failure.toString());
                return SoulNetworkSnapshot.UNAVAILABLE;
            }
        }

        private void markIncompatible(String reason) {
            incompatible = true;
            incompatibilityReason = reason;
        }

        private static String readStaticId(Class<?> savedDataClass) {
            try {
                Field idField = savedDataClass.getField("ID");
                if (Modifier.isStatic(idField.getModifiers())) {
                    Object value = idField.get(null);
                    if (value instanceof String && !((String) value).isEmpty()) {
                        return (String) value;
                    }
                }
            } catch (NoSuchFieldException | IllegalAccessException ignored) {
                return DEFAULT_DATA_ID;
            }
            return DEFAULT_DATA_ID;
        }
    }
}
