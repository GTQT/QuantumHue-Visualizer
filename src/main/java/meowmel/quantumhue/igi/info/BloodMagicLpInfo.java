package meowmel.quantumhue.igi.info;

import meowmel.quantumhue.igi.BloodMagicDataCache;
import meowmel.quantumhue.igi.IInfoElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

@SideOnly(Side.CLIENT)
public class BloodMagicLpInfo implements IInfoElement {

    private final BooleanSupplier visible;
    private final IntSupplier lpSupplier;

    public BloodMagicLpInfo() {
        this(BloodMagicDataCache::hasValidData, BloodMagicDataCache::getLp);
    }

    public BloodMagicLpInfo(BooleanSupplier visible, IntSupplier lpSupplier) {
        this.visible = visible;
        this.lpSupplier = lpSupplier;
    }

    @Override
    public boolean isVisible() {
        return visible.getAsBoolean();
    }

    @Override
    public boolean requiresBloodMagicSync() {
        return true;
    }

    @Override
    public String getValue() {
        return Integer.toString(lpSupplier.getAsInt());
    }
}
