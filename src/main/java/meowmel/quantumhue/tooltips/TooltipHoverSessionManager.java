package meowmel.quantumhue.tooltips;

import net.minecraft.item.ItemStack;

import java.lang.ref.WeakReference;

/**
 * Pure Layer-A hover session state machine.
 *
 * <p>Tracks the active GUI screen instance (via weak reference + monotonic screen token),
 * current hover source/slot, and stable item subtype, and coordinates Layer-C visual metadata
 * refreshes independently of session animation lifetime.</p>
 */
public final class TooltipHoverSessionManager {

    public static final class SessionResult {
        public final TooltipState state;
        public final boolean newSession;
        public final boolean screenChanged;
        public final boolean visualMetadataRefreshed;

        SessionResult(TooltipState state, boolean newSession,
                      boolean screenChanged, boolean visualMetadataRefreshed) {
            this.state = state;
            this.newSession = newSession;
            this.screenChanged = screenChanged;
            this.visualMetadataRefreshed = visualMetadataRefreshed;
        }
    }

    private WeakReference<Object> activeScreenRef = new WeakReference<>(null);
    private long screenToken = 0L;
    private long nextSessionNumber = 0L;
    private TooltipState activeState = null;

    /**
     * Synchronizes the tracked screen instance. Returns {@code true} if the screen changed
     * (including transitioning to or from {@code null}).
     */
    public boolean syncScreen(Object screen) {
        Object previous = activeScreenRef.get();
        if (screen == null) {
            if (previous != null || activeState != null) {
                screenToken++;
                activeScreenRef = new WeakReference<>(null);
                activeState = null;
                return true;
            }
            return false;
        }
        if (screen != previous) {
            screenToken++;
            activeScreenRef = new WeakReference<>(screen);
            activeState = null;
            return true;
        }
        return false;
    }

    /** Explicitly resets session and advances screen token on GUI open/close events. */
    public void onScreenChanged(Object newScreen) {
        screenToken++;
        activeScreenRef = new WeakReference<>(newScreen);
        activeState = null;
    }

    /** Resets the active hover session when the cursor leaves item hover on the current screen. */
    public void onLeaveHover() {
        activeState = null;
    }

    public long currentScreenToken() {
        return screenToken;
    }

    public TooltipState getActiveState() {
        return activeState;
    }

    public String allocateSessionId() {
        return "qh-session-" + (++nextSessionNumber);
    }

    /**
     * Resolves the Layer-A hover session for the given screen/source/stack and refreshes
     * Layer-C visual metadata when underlying NBT content changes.
     */
    public SessionResult resolveHover(Object screen, HoverSourceKey hoverSource, ItemStack stack,
                                      TooltipState.VisualMetadataProvider provider) {
        boolean screenChanged = syncScreen(screen);
        HoverSourceKey effectiveSource = hoverSource == null ? HoverSourceKey.generic() : hoverSource;
        TooltipSessionKey key = new TooltipSessionKey(
                screenToken, effectiveSource, StableItemSubtype.of(stack));

        boolean isNewSession = activeState == null || !activeState.sessionKey.equals(key);
        if (isNewSession) {
            activeState = new TooltipState(allocateSessionId(), key);
        }
        boolean visualRefreshed = provider != null && activeState.refreshVisualMetadata(stack, provider);
        return new SessionResult(activeState, isNewSession, screenChanged, visualRefreshed);
    }
}
