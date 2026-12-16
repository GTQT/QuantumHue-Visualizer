package meowmel.quantumhue.igi;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicReference;

@SideOnly(Side.CLIENT)
public final class BloodMagicDataCache {

    public static final long STALE_NANOS = 5_000_000_000L;

    private static final AtomicReference<State> CURRENT = new AtomicReference<>(State.EMPTY);

    private BloodMagicDataCache() {}

    public static void scheduleUpdate(Object sourceConnection, byte status, int lp, int orbTier, long receivedNanos) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || sourceConnection == null) {
            return;
        }
        mc.addScheduledTask(() -> applyScheduledUpdate(
                sourceConnection, mc.getConnection(), status, lp, orbTier, receivedNanos, System.nanoTime()));
    }

    public static boolean applyScheduledUpdate(Object sourceConnection, Object activeConnection,
                                               byte status, int lp, int orbTier,
                                               long receivedNanos, long nowNanos) {
        if (sourceConnection == null || activeConnection == null || sourceConnection != activeConnection) {
            return false;
        }
        long queueDelay = nowNanos - receivedNanos;
        if (queueDelay < 0L || queueDelay > STALE_NANOS) {
            return false;
        }
        CURRENT.set(new State(status, lp, orbTier, receivedNanos, true, new WeakReference<>(sourceConnection)));
        return true;
    }

    public static void update(Object connection, byte status, int lp, int orbTier, long nowNanos) {
        if (connection == null) {
            reset();
            return;
        }
        CURRENT.set(new State(status, lp, orbTier, nowNanos, true, new WeakReference<>(connection)));
    }

    public static void reset() {
        CURRENT.set(State.EMPTY);
    }

    public static void resetForConnection(Object disconnectedConnection) {
        if (disconnectedConnection == null) {
            return;
        }
        State snap = CURRENT.get();
        Object cachedConnection = snap.connectionRef.get();
        if (cachedConnection == null || cachedConnection == disconnectedConnection) {
            CURRENT.compareAndSet(snap, State.EMPTY);
        }
    }

    public static boolean hasValidData() {
        Minecraft mc = Minecraft.getMinecraft();
        Object connection = mc == null ? null : mc.getConnection();
        return hasValidData(connection, System.nanoTime());
    }

    public static boolean hasValidData(Object currentConnection, long nowNanos) {
        State snap = CURRENT.get();
        if (!snap.hasUpdate) {
            return false;
        }
        Object cachedConnection = snap.connectionRef.get();
        if (currentConnection == null || cachedConnection == null || cachedConnection != currentConnection) {
            CURRENT.compareAndSet(snap, State.EMPTY);
            return false;
        }
        long age = nowNanos - snap.lastUpdateNanos;
        if (age < 0L || age > STALE_NANOS) {
            return false;
        }
        return snap.status == BloodMagicCompat.STATUS_VALID;
    }

    public static int getLp() {
        return CURRENT.get().lp;
    }

    public static int getOrbTier() {
        return CURRENT.get().orbTier;
    }

    public static byte getStatus() {
        return CURRENT.get().status;
    }

    private static final class State {
        static final State EMPTY = new State(
                BloodMagicCompat.STATUS_UNAVAILABLE, 0, 0, 0L, false, new WeakReference<>(null));

        final byte status;
        final int lp;
        final int orbTier;
        final long lastUpdateNanos;
        final boolean hasUpdate;
        final WeakReference<Object> connectionRef;

        State(byte status, int lp, int orbTier, long lastUpdateNanos, boolean hasUpdate,
              WeakReference<Object> connectionRef) {
            this.status = status;
            this.lp = lp;
            this.orbTier = orbTier;
            this.lastUpdateNanos = lastUpdateNanos;
            this.hasUpdate = hasUpdate;
            this.connectionRef = connectionRef;
        }
    }
}
