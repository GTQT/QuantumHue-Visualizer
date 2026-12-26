package meowmel.quantumhue.chat.packets;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TpRequestsTest {
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final UUID CAROL = new UUID(0, 3);
    private static final UUID DAVE = new UUID(0, 4);

    private final TpRequests requests = new TpRequests();
    private final Set<UUID> offline = new HashSet<>();
    private final Map<UUID, String> messages = new HashMap<>();
    private final List<List<UUID>> transfers = new ArrayList<>();

    private boolean accept(UUID target, long now) {
        return requests.accept(target, now, id -> offline.contains(id) ? null : id, messages::put,
                (from, to) -> transfers.add(Arrays.asList(from, to)));
    }

    @Test
    void latestRequestReplacesOnlyItsTargetAndRefreshesTheDeadline() {
        requests.add(BOB, ALICE, "Alice", 0L);
        requests.add(DAVE, ALICE, "Alice", 2_000L);
        requests.add(BOB, CAROL, "Carol", 59_000L);

        assertTrue(accept(BOB, 61_000L));
        assertFalse(accept(BOB, 61_000L));
        assertTrue(accept(DAVE, 61_000L));
        assertEquals(Arrays.asList(Arrays.asList(CAROL, BOB), Arrays.asList(ALICE, DAVE)), transfers);
        assertTrue(messages.isEmpty());
    }

    @Test
    void requestsExpireOnlyAfterSixtySeconds() {
        requests.add(BOB, ALICE, "Alice", 1_000L);
        requests.add(CAROL, ALICE, "Alice", 1_000L);
        requests.add(DAVE, ALICE, "Alice", 1_000L);

        assertTrue(accept(BOB, 60_999L));
        assertTrue(accept(CAROL, 61_000L));
        assertFalse(accept(DAVE, 61_001L));
        assertEquals(Arrays.asList(Arrays.asList(ALICE, BOB), Arrays.asList(ALICE, CAROL)), transfers);
        assertTrue(messages.isEmpty());
    }

    @Test
    void requestIsConsumedBeforeTransferEvenIfAcceptanceReenters() {
        requests.add(BOB, ALICE, "Alice", 10L);
        boolean handled = requests.accept(BOB, 11L, id -> id, messages::put, (from, to) -> {
            assertFalse(accept(BOB, 11L));
            transfers.add(Arrays.asList(from, to));
        });

        assertTrue(handled);
        assertFalse(accept(BOB, 12L));
        assertEquals(Collections.singletonList(Arrays.asList(ALICE, BOB)), transfers);
    }

    @Test
    void offlineRequesterIsReportedByLatestNameAndCannotRetryOnReconnect() {
        requests.add(BOB, ALICE, "Alice", 0L);
        requests.add(BOB, CAROL, "Carol", 1L);
        offline.add(CAROL);

        assertTrue(accept(BOB, 2L));
        assertEquals(Collections.singleton(BOB), messages.keySet());
        assertTrue(messages.get(BOB).contains("Carol"));
        offline.clear();
        assertFalse(accept(BOB, 3L));
        assertTrue(transfers.isEmpty());
    }

    @Test
    void offlineTargetConsumesRequestAndOnlyOnlineRequesterIsNotified() {
        requests.add(BOB, ALICE, "Alice", 0L);
        requests.add(DAVE, CAROL, "Carol", 1L);
        offline.addAll(Arrays.asList(BOB, CAROL, DAVE));

        assertTrue(accept(BOB, 2L));
        assertTrue(accept(DAVE, 3L));
        assertEquals(Collections.singleton(ALICE), messages.keySet());
        offline.clear();
        assertFalse(accept(BOB, 4L));
        assertFalse(accept(DAVE, 5L));
        assertTrue(transfers.isEmpty());
    }

    @Test
    void crossDimensionArrivalRequiresMatchingDimensionAndWorldIdentity() {
        Object destination = new ArrayList<>();
        Object reloaded = new ArrayList<>();
        int targetDim = -1;

        assertTrue(TpRequests.arrived(-1, targetDim, destination, destination));
        assertFalse(TpRequests.arrived(0, targetDim, destination, destination));
        assertFalse(TpRequests.arrived(-1, targetDim, reloaded, destination));
        assertFalse(TpRequests.arrived(0, targetDim, reloaded, destination));
    }
}
