package com.faeries.cosmeticcoins;

import com.faeries.cosmeticcoins.model.Eligibility;
import com.faeries.cosmeticcoins.model.ValueRules;
import com.faeries.cosmeticcoins.util.Glob;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValueRulesTest {

    private static ValueRules rules() {
        ValueRules.Group cosmetics = new ValueRules.Group("cosmetics", 100,
                List.of(Glob.compile("hat_*"), Glob.compile("*_wrap")),
                List.of(Glob.compile("cosmetics"), Glob.compile("hats/*")));
        ValueRules.Group cheap = new ValueRules.Group("cheap", 10, List.of(Glob.compile("*")), List.of());
        return new ValueRules(-1,
                Map.of("golden_crown", 250L, "hat_worthless", -1L),
                List.of(cosmetics, cheap),
                List.of("limited_*", "event_crown_2025"));
    }

    @Test
    void blockedWinsOverEverything() {
        assertEquals(Eligibility.Status.BLOCKED, rules().evaluate("limited_wings", "cosmetics").status());
        assertEquals(Eligibility.Status.BLOCKED, rules().evaluate("EVENT_CROWN_2025", null).status());
    }

    @Test
    void exactItemBeatsGroups() {
        Eligibility e = rules().evaluate("golden_crown", null);
        assertTrue(e.isEligible());
        assertEquals(250, e.unitValue());
        assertEquals("item", e.matchedBy());
    }

    @Test
    void negativeExactValueIneligible() {
        assertEquals(Eligibility.Status.NO_VALUE, rules().evaluate("hat_worthless", "cosmetics").status());
    }

    @Test
    void firstMatchingGroupWins() {
        Eligibility byId = rules().evaluate("hat_red", null);
        assertEquals(100, byId.unitValue());
        assertEquals("group:cosmetics", byId.matchedBy());

        Eligibility byFile = rules().evaluate("something_else", "hats/summer");
        assertEquals(100, byFile.unitValue());

        Eligibility fallbackGroup = rules().evaluate("random_item", "misc");
        assertEquals(10, fallbackGroup.unitValue());
        assertEquals("group:cheap", fallbackGroup.matchedBy());
    }

    @Test
    void defaultValueFallback() {
        ValueRules none = new ValueRules(-1, Map.of(), List.of(), List.of());
        assertEquals(Eligibility.Status.NO_VALUE, none.evaluate("anything", null).status());

        ValueRules withDefault = new ValueRules(5, Map.of(), List.of(), List.of());
        Eligibility e = withDefault.evaluate("anything", null);
        assertTrue(e.isEligible());
        assertEquals(5, e.unitValue());
        assertEquals("default", e.matchedBy());
    }

    @Test
    void matchingIsCaseInsensitive() {
        assertEquals(250, rules().evaluate("Golden_Crown", null).unitValue());
        assertEquals(100, rules().evaluate("HAT_BLUE", null).unitValue());
    }

    @Test
    void blockedFilesBlockWholeFile() {
        ValueRules rules = new ValueRules(100, Map.of("fancy_wrap", 500L), List.of(), List.of(),
                List.of("wraps", "wraps/*", "*wrap*"));
        Eligibility inFile = rules.evaluate("fancy_wrap", "wraps");
        assertEquals(Eligibility.Status.BLOCKED, inFile.status());
        assertEquals("blocked-file:wraps", inFile.matchedBy());
        assertEquals(Eligibility.Status.BLOCKED, rules.evaluate("x", "wraps/seasonal").status());
        assertEquals(Eligibility.Status.BLOCKED, rules.evaluate("x", "cosmetics/item_wraps").status());
        assertEquals(500, rules.evaluate("fancy_wrap", "cosmetics").unitValue());
        assertEquals(100, rules.evaluate("hat_red", null).unitValue());
    }

    @Test
    void materialAllowList() {
        ValueRules rules = new ValueRules(100, Map.of("golden_crown", 250L), List.of(), List.of(), List.of(),
                new ValueRules.Materials(Set.of("leather_horse_armor", "minecraft:paper"), Set.of()));
        assertEquals(100, rules.evaluate("hat_red", null, "LEATHER_HORSE_ARMOR").unitValue());
        assertEquals(100, rules.evaluate("hat_blue", null, "PAPER").unitValue());
        // wrong type loses even with an exact value
        Eligibility wrap = rules.evaluate("golden_crown", null, "SHEARS");
        assertEquals(Eligibility.Status.WRONG_MATERIAL, wrap.status());
        assertEquals("material:SHEARS", wrap.matchedBy());
        // unknown type + allow-list -> reject
        assertEquals(Eligibility.Status.WRONG_MATERIAL, rules.evaluate("hat_red", null, null).status());
    }

    @Test
    void materialBlockListWinsOverAllowList() {
        ValueRules rules = new ValueRules(100, Map.of(), List.of(), List.of(), List.of(),
                new ValueRules.Materials(Set.of("PAPER", "SHEARS"), Set.of("shears")));
        assertTrue(rules.evaluate("hat", null, "PAPER").isEligible());
        assertEquals(Eligibility.Status.WRONG_MATERIAL, rules.evaluate("wrap", null, "SHEARS").status());

        ValueRules blockOnly = new ValueRules(100, Map.of(), List.of(), List.of(), List.of(),
                new ValueRules.Materials(Set.of(), Set.of("SHEARS")));
        assertTrue(blockOnly.evaluate("hat", null, "DIAMOND_HOE").isEligible());
        assertTrue(blockOnly.evaluate("hat", null, null).isEligible());
        assertEquals(Eligibility.Status.WRONG_MATERIAL, blockOnly.evaluate("wrap", null, "SHEARS").status());
    }

    @Test
    void noMaterialRulesAcceptsEveryType() {
        ValueRules rules = new ValueRules(100, Map.of(), List.of(), List.of());
        assertTrue(rules.evaluate("anything", null, "STONE").isEligible());
        assertTrue(rules.evaluate("anything", null).isEligible());
    }

    @Test
    void globSemantics() {
        assertTrue(Glob.compile("hat_*").matches("hat_"));
        assertTrue(Glob.compile("hat_?").matches("hat_x"));
        assertFalse(Glob.compile("hat_?").matches("hat_xy"));
        assertTrue(Glob.compile("exact").matches("EXACT"));
        assertFalse(Glob.compile("a.b").matches("axb"));
    }
}
