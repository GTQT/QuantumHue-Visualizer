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
    void negativeNumbersKeepTheirSignsAndNumericTypes() {
        GameRules rules = new GameRules();
        rules.setOrCreateGameRule("offset", "-17");
        rules.setOrCreateGameRule("ratio", "-2.75");

        GameRuleMonitorNSetter.GameruleValue offset = GameRuleMonitorNSetter.readGameruleValue(rules, "offset");
        GameRuleMonitorNSetter.GameruleValue ratio = GameRuleMonitorNSetter.readGameruleValue(rules, "ratio");
        assertEquals(-17, offset.intValue);
        assertEquals(-17.0, offset.doubleValue, 1e-9);
        assertEquals(Integer.valueOf(-17), offset.getOptimalValue());
        assertEquals(-2.75, ratio.doubleValue, 1e-9);
        assertEquals(Double.valueOf(-2.75), ratio.getOptimalValue());
    }

    @Test
    void disabledBooleanRuleKeepsFalseAsItsOptimalValue() {
        GameRules rules = new GameRules();
        rules.setOrCreateGameRule("doFireTick", "false");

        GameRuleMonitorNSetter.GameruleValue value = GameRuleMonitorNSetter.readGameruleValue(rules, "doFireTick");
        assertEquals("false", value.stringValue);
        assertFalse(value.booleanValue);
        assertEquals(rules.getInt("doFireTick"), value.intValue);
        assertEquals(Boolean.FALSE, value.getOptimalValue());
    }

    @Test
    void textRulePreservesItsOriginalSpelling() {
        GameRules rules = new GameRules();
        rules.setOrCreateGameRule("mode", "Keep-Original");

        GameRuleMonitorNSetter.GameruleValue value = GameRuleMonitorNSetter.readGameruleValue(rules, "mode");
        assertEquals("Keep-Original", value.stringValue);
        assertEquals("Keep-Original", value.getOptimalValue());
        assertFalse(value.booleanValue);
        assertEquals(0.0, value.doubleValue, 1e-9);
    }

    @Test
    void rereadingAnUpdatedRuleDoesNotReuseThePreviousNumber() {
        GameRules rules = new GameRules();
        rules.setOrCreateGameRule("custom", "4.25");
        GameRuleMonitorNSetter.GameruleValue before = GameRuleMonitorNSetter.readGameruleValue(rules, "custom");

        rules.setOrCreateGameRule("custom", "automatic");
        GameRuleMonitorNSetter.GameruleValue after = GameRuleMonitorNSetter.readGameruleValue(rules, "custom");

        assertEquals(4.25, before.doubleValue, 1e-9);
        assertEquals("4.25", before.stringValue);
        assertEquals("automatic", after.getOptimalValue());
        assertEquals(0.0, after.doubleValue, 1e-9);
    }

    @Test
    void readGameruleValueReturnsNullWhenMissingOrNull() {
        GameRules rules = new GameRules();
        assertNull(GameRuleMonitorNSetter.readGameruleValue(null, "doFireTick"));
        assertNull(GameRuleMonitorNSetter.readGameruleValue(rules, "nonExistentRule"));
    }
}
