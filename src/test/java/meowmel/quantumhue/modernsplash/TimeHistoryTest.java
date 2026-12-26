package meowmel.quantumhue.modernsplash;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
    void negativeAndZeroSamplesHaveNoEstimate(@TempDir Path tempDir) throws IOException {
        Path history = tempDir.resolve("time.history");
        Files.write(history, "0=-5\n1=0\n2=-10\n".getBytes(StandardCharsets.UTF_8));

        assertEquals(0L, TimeHistory.getEstimateTime(history.toFile()));
    }

    @Test
    void onlyPositiveSamplesContributeToAverage(@TempDir Path tempDir) throws IOException {
        Path history = tempDir.resolve("time.history");
        Files.write(history, "0=-40\n1=10\n2=0\n3=30\n4=-2\n".getBytes(StandardCharsets.UTF_8));

        assertEquals(20L, TimeHistory.getEstimateTime(history.toFile()));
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
