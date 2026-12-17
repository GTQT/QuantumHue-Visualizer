package meowmel.quantumhue.tooltips;

import java.util.Objects;

/**
 * Layer-A hover session key combining current screen token, hover source/slot, and stable item subtype.
 */
public final class TooltipSessionKey {

    private final long screenToken;
    private final HoverSourceKey hoverSource;
    private final StableItemSubtype itemSubtype;
    private final int cachedHash;

    public TooltipSessionKey(long screenToken, HoverSourceKey hoverSource, StableItemSubtype itemSubtype) {
        this.screenToken = screenToken;
        this.hoverSource = Objects.requireNonNull(hoverSource, "hoverSource");
        this.itemSubtype = Objects.requireNonNull(itemSubtype, "itemSubtype");
        this.cachedHash = computeHash();
    }

    public long getScreenToken() {
        return screenToken;
    }

    public HoverSourceKey getHoverSource() {
        return hoverSource;
    }

    public StableItemSubtype getItemSubtype() {
        return itemSubtype;
    }

    private int computeHash() {
        int h = Long.hashCode(screenToken);
        h = 31 * h + hoverSource.hashCode();
        h = 31 * h + itemSubtype.hashCode();
        return h;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof TooltipSessionKey)) return false;
        TooltipSessionKey other = (TooltipSessionKey) obj;
        return screenToken == other.screenToken
                && hoverSource.equals(other.hoverSource)
                && itemSubtype.equals(other.itemSubtype);
    }

    @Override
    public int hashCode() {
        return cachedHash;
    }

    @Override
    public String toString() {
        return "screen#" + screenToken + "|" + hoverSource + "|" + itemSubtype;
    }
}
