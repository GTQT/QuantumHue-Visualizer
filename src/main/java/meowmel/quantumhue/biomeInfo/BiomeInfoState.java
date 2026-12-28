package meowmel.quantumhue.biomeInfo;

final class BiomeInfoState {
    private String displayedBiome;
    private String pendingBiome;
    private int pendingTicks;
    private int displayTime;
    private int alpha;

    void tick(String biome, int delayTicks, int displayTicks, boolean fadeOut, int fadeSpeed) {
        advanceFade(fadeOut, fadeSpeed);

        if (biome == null || biome.equals(displayedBiome)) {
            clearPending();
            return;
        }

        if (displayedBiome != null && delayTicks > 0) {
            if (!biome.equals(pendingBiome)) {
                pendingBiome = biome;
                pendingTicks = 0;
            }
            pendingTicks++;
            if (pendingTicks < delayTicks) return;
        }

        displayedBiome = biome;
        displayTime = displayTicks;
        alpha = 255;
        clearPending();
    }

    private void advanceFade(boolean fadeOut, int fadeSpeed) {
        if (displayedBiome == null) return;
        if (!fadeOut) {
            alpha = 255;
        } else if (displayTime > 0) {
            displayTime--;
        } else {
            alpha = Math.max(0, alpha - fadeSpeed);
        }
    }

    private void clearPending() {
        pendingBiome = null;
        pendingTicks = 0;
    }

    void reset() {
        displayedBiome = null;
        clearPending();
        displayTime = 0;
        alpha = 0;
    }

    String displayedBiome() {
        return displayedBiome;
    }

    int alpha() {
        return alpha;
    }
}
