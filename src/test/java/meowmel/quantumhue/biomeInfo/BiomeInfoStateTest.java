package meowmel.quantumhue.biomeInfo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BiomeInfoStateTest {

    private final BiomeInfoState state = new BiomeInfoState();

    @Test
    void firstValidSampleIsImmediateEvenAtMaximumDelay() {
        state.tick(null, 200, 40, true, 8);
        assertNull(state.displayedBiome());
        assertEquals(0, state.alpha());

        state.tick("Plains", 200, 40, true, 8);
        assertEquals("Plains", state.displayedBiome());
        assertEquals(255, state.alpha());
        for (int tick = 1; tick < 200; tick++) {
            state.tick("Forest", 200, 40, true, 8);
            assertEquals("Plains", state.displayedBiome());
        }
        state.tick("Forest", 200, 40, true, 8);
        assertEquals("Forest", state.displayedBiome());
        assertEquals(255, state.alpha());
    }

    @Test
    void delaysOfOneTickOrLessSwitchOnTheFirstSample() {
        state.tick("Plains", 20, 0, true, 8);
        state.tick("Forest", 20, 0, true, 8);
        assertEquals("Plains", state.displayedBiome());
        assertEquals(247, state.alpha());

        state.tick("Forest", 0, 0, true, 8);
        assertEquals("Forest", state.displayedBiome());
        assertEquals(255, state.alpha());
        state.tick("Desert", 1, 0, true, 8);
        assertEquals("Desert", state.displayedBiome());
        assertEquals(255, state.alpha());
        state.tick("Taiga", -5, 0, true, 8);
        assertEquals("Taiga", state.displayedBiome());
        assertEquals(255, state.alpha());
    }

    @Test
    void repeatedRenderReadsDoNotAdvanceTheTwentyTickDelayOrFade() {
        state.tick("Plains", 20, 0, true, 8);
        for (int tick = 1; tick < 20; tick++) {
            state.tick("Forest", 20, 0, true, 8);
            for (int frame = 0; frame < 10; frame++) {
                assertEquals("Plains", state.displayedBiome());
                assertEquals(255 - tick * 8, state.alpha());
            }
        }
        state.tick("Forest", 20, 0, true, 8);
        assertEquals("Forest", state.displayedBiome());
        assertEquals(255, state.alpha());
    }

    @Test
    void returningToTheDisplayedBiomeCancelsPendingWithoutRefreshingIt() {
        state.tick("Plains", 2, 0, true, 8);
        for (int crossing = 0; crossing < 5; crossing++) {
            state.tick("Forest", 2, 0, true, 8);
            assertEquals("Plains", state.displayedBiome());
            state.tick("Plains", 2, 0, true, 8);
            assertEquals("Plains", state.displayedBiome());
        }
        assertEquals(175, state.alpha());
        state.tick("Forest", 2, 0, true, 8);
        assertEquals("Plains", state.displayedBiome());
        state.tick("Forest", 2, 0, true, 8);
        assertEquals("Forest", state.displayedBiome());
    }

    @Test
    void replacingTheCandidateRequiresANewConsecutiveStreak() {
        state.tick("Plains", 3, 40, true, 8);
        state.tick("Forest", 3, 40, true, 8);
        state.tick("Forest", 3, 40, true, 8);
        state.tick("Desert", 3, 40, true, 8);
        assertEquals("Plains", state.displayedBiome());
        state.tick("Desert", 3, 40, true, 8);
        assertEquals("Plains", state.displayedBiome());
        state.tick("Desert", 3, 40, true, 8);
        assertEquals("Desert", state.displayedBiome());
        assertEquals(255, state.alpha());
    }

    @Test
    void missingSampleInterruptsTheStreakButKeepsFading() {
        state.tick("Plains", 2, 0, true, 8);
        state.tick("Forest", 2, 0, true, 8);
        state.tick(null, 2, 0, true, 8);
        assertEquals("Plains", state.displayedBiome());
        assertEquals(239, state.alpha());
        state.tick("Forest", 2, 0, true, 8);
        assertEquals("Plains", state.displayedBiome());
        assertEquals(231, state.alpha());
        state.tick("Forest", 2, 0, true, 8);
        assertEquals("Forest", state.displayedBiome());
    }

    @Test
    void confirmationGrantsTheFullDisplayTimeBeforeFadingToZero() {
        state.tick("Plains", 2, 0, true, 128);
        state.tick("Forest", 2, 2, true, 128);
        assertEquals(127, state.alpha());
        state.tick("Forest", 2, 2, true, 128);
        assertEquals("Forest", state.displayedBiome());
        assertEquals(255, state.alpha());
        for (int tick = 0; tick < 2; tick++) {
            state.tick("Forest", 2, 2, true, 128);
            assertEquals(255, state.alpha());
        }
        state.tick("Forest", 2, 2, true, 128);
        assertEquals(127, state.alpha());
        state.tick("Forest", 2, 2, true, 128);
        assertEquals(0, state.alpha());
        state.tick("Forest", 2, 2, true, 128);
        assertEquals(0, state.alpha());
    }

    @Test
    void disablingFadeRestoresOpacityAndFreezesRemainingDisplayTime() {
        state.tick("Plains", 3, 1, true, 8);
        state.tick("Forest", 3, 1, false, 8);
        state.tick("Forest", 3, 1, false, 8);
        assertEquals("Plains", state.displayedBiome());
        assertEquals(255, state.alpha());
        state.tick("Plains", 3, 1, true, 8);
        assertEquals(255, state.alpha());
        state.tick("Plains", 3, 1, true, 8);
        assertEquals(247, state.alpha());
        state.tick("Plains", 3, 1, false, 8);
        assertEquals(255, state.alpha());
    }

    @Test
    void resetClearsTheOldWorldAndAllowsImmediateReentry() {
        state.tick("Plains", 2, 0, true, 8);
        state.tick("Forest", 2, 0, true, 8);
        state.reset();
        assertNull(state.displayedBiome());
        assertEquals(0, state.alpha());

        state.tick("Desert", 2, 0, true, 8);
        assertEquals("Desert", state.displayedBiome());
        assertEquals(255, state.alpha());
        state.tick("Forest", 2, 0, true, 8);
        assertEquals("Desert", state.displayedBiome());
        state.tick("Forest", 2, 0, true, 8);
        assertEquals("Forest", state.displayedBiome());
    }
}
