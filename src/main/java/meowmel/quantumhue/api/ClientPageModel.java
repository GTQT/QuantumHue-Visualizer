package meowmel.quantumhue.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** One immutable view of an extension page. Text is localized by its provider and colors are ARGB. */
public final class ClientPageModel {
    public final String title;
    public final String status;
    public final int statusColor;
    public final List<Button> buttons;
    public final List<Metric> metrics;
    public final List<String> rows;

    public ClientPageModel(String title, String status, int statusColor,
                           List<Button> buttons, List<Metric> metrics, List<String> rows) {
        this.title = requireLabel(title);
        this.status = Objects.requireNonNull(status, "status");
        this.statusColor = statusColor;
        this.buttons = snapshot(buttons);
        this.metrics = snapshot(metrics);
        this.rows = snapshot(rows);
    }

    private static String requireLabel(String label) {
        if (label == null || label.trim().isEmpty()) throw new IllegalArgumentException("Missing page label");
        return label;
    }

    private static <T> List<T> snapshot(List<T> source) {
        if (source.isEmpty()) return Collections.emptyList();
        List<T> copy = new ArrayList<>(source.size());
        for (T entry : source) copy.add(Objects.requireNonNull(entry, "page entry"));
        return Collections.unmodifiableList(copy);
    }

    public static final class Button {
        public final String label;
        public final boolean toggle;
        public final boolean active;
        public final Runnable action;

        /** One-shot action. */
        public Button(String label, Runnable action) {
            this(label, false, false, action);
        }

        /** Toggle with its current state. The next snapshot supplies the state after the action. */
        public Button(String label, boolean active, Runnable action) {
            this(label, true, active, action);
        }

        private Button(String label, boolean toggle, boolean active, Runnable action) {
            this.label = requireLabel(label);
            this.toggle = toggle;
            this.active = active;
            this.action = Objects.requireNonNull(action, "action");
        }
    }

    public static final class Metric {
        public final String label;
        public final String value;
        public final int color;

        public Metric(String label, String value, int color) {
            this.label = requireLabel(label);
            this.value = Objects.requireNonNull(value, "value");
            this.color = color;
        }
    }
}
