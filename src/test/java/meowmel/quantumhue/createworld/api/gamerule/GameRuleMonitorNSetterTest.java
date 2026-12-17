package meowmel.quantumhue.createworld.api.gamerule;

import net.minecraft.world.GameRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameRuleMonitorNSetterTest {

    @Test
    void readGameruleValueReadsNumericAndBooleanRulesWithoutReflection() {
        GameRules rules = new GameRules();
        rules.setOrCreateGameRule("customFloat", "1.5");

        GameRuleMonitorNSetter.GameruleValue tickSpeed = GameRuleMonitorNSetter.readGameruleValue(rules, "randomTickSpeed");
        assertEquals("3", tickSpeed.stringValue);
        assertEquals(3, tickSpeed.intValue);
        assertEquals(3.0, tickSpeed.doubleValue, 1e-9);
        assertEquals(3, tickSpeed.getOptimalValue());

        GameRuleMonitorNSetter.GameruleValue fireTick = GameRuleMonitorNSetter.readGameruleValue(rules, "doFireTick");
        assertTrue(fireTick.booleanValue);
        assertEquals(1, fireTick.intValue);
        assertEquals(Boolean.TRUE, fireTick.getOptimalValue());

        GameRuleMonitorNSetter.GameruleValue customFloat = GameRuleMonitorNSetter.readGameruleValue(rules, "customFloat");
        assertFalse(customFloat.booleanValue);
        assertEquals(1.5, customFloat.doubleValue, 1e-9);
        assertEquals(1.5, customFloat.getOptimalValue());
    }

    @Test
    void readGameruleValueReturnsNullWhenMissingOrNull() {
        GameRules rules = new GameRules();
        assertNull(GameRuleMonitorNSetter.readGameruleValue(null, "doFireTick"));
        assertNull(GameRuleMonitorNSetter.readGameruleValue(rules, "nonExistentRule"));
    }
}
