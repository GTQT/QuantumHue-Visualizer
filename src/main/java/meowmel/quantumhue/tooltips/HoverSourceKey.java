package meowmel.quantumhue.tooltips;

import net.minecraft.inventory.EntityEquipmentSlot;

import java.awt.Rectangle;
import java.util.Objects;

/**
 * Immutable identifier for where a hovered tooltip originated on the current screen.
 */
public final class HoverSourceKey {

    public enum Kind {
        CONTAINER_SLOT,
        MODULAR_UI_SLOT,
        MODULAR_UI_WIDGET,
        HEI_TARGET,
        EQUIPMENT_SLOT,
        GENERIC
    }

    private static final HoverSourceKey GENERIC_INSTANCE =
            new HoverSourceKey(Kind.GENERIC, -1, -1, 0, 0, 0, 0, "");

    private final Kind kind;
    private final int primaryIndex;
    private final int secondaryIndex;
    private final int areaX;
    private final int areaY;
    private final int areaWidth;
    private final int areaHeight;
    private final String sourceId;
    private final int cachedHash;

    private HoverSourceKey(Kind kind, int primaryIndex, int secondaryIndex,
                           int areaX, int areaY, int areaWidth, int areaHeight, String sourceId) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.primaryIndex = primaryIndex;
        this.secondaryIndex = secondaryIndex;
        this.areaX = areaX;
        this.areaY = areaY;
        this.areaWidth = areaWidth;
        this.areaHeight = areaHeight;
        this.sourceId = sourceId == null ? "" : sourceId;
        this.cachedHash = computeHash();
    }

    public static HoverSourceKey generic() {
        return GENERIC_INSTANCE;
    }

    public static HoverSourceKey containerSlot(int slotNumber, int slotIndex) {
        return new HoverSourceKey(Kind.CONTAINER_SLOT, slotNumber, slotIndex, 0, 0, 0, 0, "");
    }

    public static HoverSourceKey modularUiSlot(int slotNumber, int widgetIdentity, String widgetName) {
        return new HoverSourceKey(Kind.MODULAR_UI_SLOT, slotNumber, widgetIdentity, 0, 0, 0, 0, widgetName);
    }

    public static HoverSourceKey modularUiWidget(int widgetIdentity, String widgetName,
                                                 int x, int y, int width, int height) {
        return new HoverSourceKey(Kind.MODULAR_UI_WIDGET, widgetIdentity, -1, x, y, width, height, widgetName);
    }

    public static HoverSourceKey heiTarget(String targetKind, Rectangle area) {
        if (area == null) {
            return new HoverSourceKey(Kind.HEI_TARGET, -1, -1, 0, 0, 0, 0, targetKind);
        }
        return new HoverSourceKey(Kind.HEI_TARGET, -1, -1,
                area.x, area.y, area.width, area.height, targetKind);
    }

    public static HoverSourceKey equipmentSlot(EntityEquipmentSlot slot) {
        if (slot == null) {
            return new HoverSourceKey(Kind.EQUIPMENT_SLOT, -1, -1, 0, 0, 0, 0, "unknown");
        }
        return new HoverSourceKey(Kind.EQUIPMENT_SLOT, slot.ordinal(), -1, 0, 0, 0, 0, slot.getName());
    }

    public Kind getKind() {
        return kind;
    }

    private int computeHash() {
        int h = kind.hashCode();
        h = 31 * h + primaryIndex;
        h = 31 * h + secondaryIndex;
        h = 31 * h + areaX;
        h = 31 * h + areaY;
        h = 31 * h + areaWidth;
        h = 31 * h + areaHeight;
        h = 31 * h + sourceId.hashCode();
        return h;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof HoverSourceKey)) return false;
        HoverSourceKey other = (HoverSourceKey) obj;
        return kind == other.kind
                && primaryIndex == other.primaryIndex
                && secondaryIndex == other.secondaryIndex
                && areaX == other.areaX
                && areaY == other.areaY
                && areaWidth == other.areaWidth
                && areaHeight == other.areaHeight
                && sourceId.equals(other.sourceId);
    }

    @Override
    public int hashCode() {
        return cachedHash;
    }

    @Override
    public String toString() {
        return kind.name() + "[" + primaryIndex + "," + secondaryIndex
                + "@" + areaX + "," + areaY + "," + areaWidth + "x" + areaHeight
                + ":" + sourceId + "]";
    }
}
