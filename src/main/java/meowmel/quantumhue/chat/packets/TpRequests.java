package meowmel.quantumhue.chat.packets;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

final class TpRequests {
    private static final long TIMEOUT_MS = 60_000L;
    private final Map<UUID, PendingRequest> pending = new LinkedHashMap<>();

    void add(UUID targetUUID, UUID requesterUUID, String requesterName, long now) {
        pending.put(targetUUID, new PendingRequest(requesterUUID, requesterName, now));
    }

    <P> boolean accept(UUID targetUUID, long now, Function<UUID, P> findPlayer,
                       BiConsumer<P, String> sendMessage, BiConsumer<P, P> teleport) {
        long cutoff = now - TIMEOUT_MS;
        pending.values().removeIf(r -> r.timestamp < cutoff);
        PendingRequest req = pending.remove(targetUUID);
        if (req == null) return false;

        P requester = findPlayer.apply(req.requesterUUID);
        P target = findPlayer.apply(targetUUID);
        if (requester == null) {
            if (target != null) sendMessage.accept(target, "§c[Tp] 请求者 " + req.requesterName + " 已离线");
        } else if (target == null) {
            sendMessage.accept(requester, "§c[Tp] 对方已离线");
        } else {
            teleport.accept(requester, target);
        }
        return true;
    }

    static boolean arrived(int currentDim, int targetDim, Object currentWorld, Object targetWorld) {
        return currentDim == targetDim && currentWorld == targetWorld;
    }

    private static final class PendingRequest {
        final UUID requesterUUID;
        final String requesterName;
        final long timestamp;

        PendingRequest(UUID requesterUUID, String requesterName, long timestamp) {
            this.requesterUUID = requesterUUID;
            this.requesterName = requesterName;
            this.timestamp = timestamp;
        }
    }
}
