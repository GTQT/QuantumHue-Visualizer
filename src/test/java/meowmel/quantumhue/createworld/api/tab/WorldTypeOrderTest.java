package meowmel.quantumhue.createworld.api.tab;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorldTypeOrderTest {

    @Test
    void unavailableAndRepeatedPreferencesDoNotDisplaceCreatableTypes() {
        String[] types = { "default", null, "flat", "BIOMESOP", "rtgc", "amplified" };
        String[] preferences = { "ffd_cac", " RTGC ", "rtgc", "", "biomesop", "default" };
        WorldTypeOrder order = new WorldTypeOrder(types, preferences);

        assertEquals(4, order.initial(0));
        assertEquals(3, order.next(4, 1));
        assertEquals(0, order.next(3, 1));
        assertEquals(2, order.next(0, 1));
        assertEquals(5, order.next(2, 1));
        assertEquals(4, order.next(5, 1));
    }

    @Test
    void forwardAndReverseScrollWrapInPreferredOrder() {
        String[] types = { "default", "flat", "BIOMESOP", "rtgc", "ffd_cac" };
        String[] preferences = { "ffd_cac", "rtgc", "BIOMESOP", "default" };
        WorldTypeOrder order = new WorldTypeOrder(types, preferences);
        int initial = order.initial(0);

        assertEquals(4, initial);
        assertEquals(3, order.next(initial, 1));
        assertEquals(initial, order.next(3, -1));
        assertEquals(1, order.next(initial, -1));
        assertEquals(initial, order.next(1, 1));
        assertEquals(initial, order.next(initial, 0));
    }

    @Test
    void absentPreferencesPreserveTheInitialTypeAndSkipDisabledSlots() {
        String[] types = { "default", null, "flat", null };
        String[] preferences = { "ffd_cac", "rtgc" };
        WorldTypeOrder order = new WorldTypeOrder(types, preferences);

        assertEquals(2, order.initial(2));
        assertEquals(0, order.next(1, 1));
        assertEquals(2, order.next(1, -1));
        assertEquals(2, order.next(0, 1));
        assertEquals(0, order.next(2, -1));
    }

    @Test
    void switchingGeneratorsUsesOnlyTheDestinationSettings() {
        String modern = "{\"ffdGenerator\":\"modern_v1\"}";
        String custom = "{\"ffdGenerator\":\"custom\"}";
        String biomes = "{\"biomes\":true}";

        assertEquals(modern, WorldTypeOrder.generatorSettings("ffd_cac", null));
        assertEquals("", WorldTypeOrder.generatorSettings("rtgc", null));
        assertEquals(biomes, WorldTypeOrder.generatorSettings("BIOMESOP", biomes));
        assertEquals("", WorldTypeOrder.generatorSettings("default", ""));
        assertEquals(custom, WorldTypeOrder.generatorSettings("ffd_cac", custom));
        assertEquals(modern, WorldTypeOrder.generatorSettings("ffd_cac", " "));
    }
}
