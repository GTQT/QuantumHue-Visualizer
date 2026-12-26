package meowmel.quantumhue.modernsplash;

import net.minecraft.launchwrapper.Launch;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedList;
import java.util.Properties;
import java.util.Queue;

public class TimeHistory {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("TimeHistory");
    private static final int HISTORY_SIZE = 5;
    private static Properties config;
    private static final File configFile = new File(Launch.minecraftHome, "config/time.history");
    private static final Queue<Long> queue = new LinkedList<>();

    public static long getEstimateTime() {
        return getEstimateTime(configFile);
    }

    static long getEstimateTime(File file) {
        ensureParentDir(file);

        config = new Properties();
        try (Reader r = new InputStreamReader(Files.newInputStream(file.toPath()), StandardCharsets.UTF_8)) {
            config.load(r);
        } catch (IOException e) {
            LOGGER.debug("Could not load time.history, will create a default one");
        }

        queue.clear();
        long sum = 0;
        int count = 0;
        for (int i = 0; i < HISTORY_SIZE; i++) {
            long temp = getLong(String.valueOf(i));
            queue.add(temp);
            if (temp > 0) {
                sum += temp;
                count++;
            }
        }

        return count == 0 ? 0 : sum / count;
    }

    public static void saveHistory(long time) {
        saveHistory(configFile, time);
    }

    static void saveHistory(File file, long time) {
        // Cleanroom skips Forge's legacy splash screen, so saveHistory may run before getEstimateTime.
        if (config == null || queue.size() < HISTORY_SIZE) {
            getEstimateTime(file);
        }
        queue.add(time);
        while (queue.size() > HISTORY_SIZE) {
            queue.remove();
        }
        int i = 0;
        for (long l : queue) {
            config.setProperty(String.valueOf(i++), Long.toString(l));
        }

        ensureParentDir(file);
        try (Writer w = new OutputStreamWriter(Files.newOutputStream(file.toPath()), StandardCharsets.UTF_8)) {
            config.store(w, "Launch time history");
        } catch (IOException e) {
            LOGGER.debug("Could not save the time.history file", e);
        }
    }

    static void resetForTest() {
        config = null;
        queue.clear();
    }

    private static void ensureParentDir(File file) {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
    }

    private static long getLong(String name) {
        String value = config.getProperty(name, "0");
        config.setProperty(name, value);
        try {
            return Long.decode(value);
        } catch (NumberFormatException e) {
            config.setProperty(name, "0");
            return 0L;
        }
    }
}
