package meowmel.quantumhue.igi.info;

import meowmel.quantumhue.igi.BloodMagicDataCache;
import meowmel.quantumhue.igi.IInfoElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

@SideOnly(Side.CLIENT)
public class BloodMagicOrbTierInfo implements IInfoElement {

    private final BooleanSupplier visible;
    private final IntSupplier orbTierSupplier;

    public BloodMagicOrbTierInfo() {
        this(BloodMagicDataCache::hasValidData, BloodMagicDataCache::getOrbTier);
    }

    public BloodMagicOrbTierInfo(BooleanSupplier visible, IntSupplier orbTierSupplier) {
        this.visible = visible;
        this.orbTierSupplier = orbTierSupplier;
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
        return Integer.toString(orbTierSupplier.getAsInt());
    }
}
