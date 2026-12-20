package meowmel.quantumhue.createworld.api.tab;

import java.util.ArrayList;
import java.util.List;

final class WorldTypeOrder {

    private final List<Integer> indices = new ArrayList<>();
    private final int preferred;

    WorldTypeOrder(String[] names, String[] preferences) {
        for (String preference : preferences) {
            if (preference == null || preference.trim().isEmpty()) continue;
            String name = preference.trim();
            for (int i = 0; i < names.length; i++) {
                if (name.equalsIgnoreCase(names[i]) && !indices.contains(i)) indices.add(i);
            }
        }
        preferred = indices.isEmpty() ? -1 : indices.get(0);
        for (int i = 0; i < names.length; i++) {
            if (names[i] != null && !indices.contains(i)) indices.add(i);
        }
    }

    int initial(int current) {
        return preferred < 0 ? current : preferred;
    }

    int next(int current, int direction) {
        if (indices.isEmpty() || direction == 0) return current;
        int position = indices.indexOf(current);
        if (position < 0 && direction < 0) position = 0;
        return indices.get(Math.floorMod(position + Integer.signum(direction), indices.size()));
    }

    static String generatorSettings(String name, String preset) {
        if (preset != null && !preset.trim().isEmpty()) return preset;
        return "ffd_cac".equalsIgnoreCase(name) ? "{\"ffdGenerator\":\"modern_v1\"}" : "";
    }
}
