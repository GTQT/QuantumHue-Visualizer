package meowmel.quantumhue.modernsplash;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimeHistoryTest {

    @BeforeEach
    void setUp() {
        TimeHistory.resetForTest();
    }

    @Test
    void saveHistoryWithoutPriorGetEstimateInitializesAndPersists(@TempDir Path tempDir) {
        File historyFile = tempDir.resolve("config/time.history").toFile();

        TimeHistory.saveHistory(historyFile, 42000L);

        assertTrue(historyFile.isFile());
        TimeHistory.resetForTest();
        assertEquals(42000L, TimeHistory.getEstimateTime(historyFile));
    }

    @Test
    void repeatedSaveHistoryKeepsRollingFiveSampleAverage(@TempDir Path tempDir) {
        File historyFile = tempDir.resolve("config/time.history").toFile();

        for (long sample : new long[] { 10L, 20L, 30L, 40L, 50L, 60L }) {
            TimeHistory.saveHistory(historyFile, sample);
        }

        TimeHistory.resetForTest();
        // Last 5 samples: 20, 30, 40, 50, 60 -> average 40
        assertEquals(40L, TimeHistory.getEstimateTime(historyFile));
    }
}
