package com.faeries.cosmeticcoins;

import com.faeries.cosmeticcoins.model.PurchaseMath;
import com.faeries.cosmeticcoins.model.RewardItem;
import com.faeries.cosmeticcoins.util.CoinFormat;
import com.faeries.cosmeticcoins.util.Text;
import com.faeries.cosmeticcoins.util.TimeUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MathAndFormatTest {

    @Test
    void purchaseTotalsAndShortfall() {
        assertEquals(800, PurchaseMath.total(400, 2));
        assertEquals(0, PurchaseMath.missing(1000, 800));
        assertEquals(300, PurchaseMath.missing(500, 800));
        assertThrows(ArithmeticException.class, () -> PurchaseMath.total(Long.MAX_VALUE, 2));
        assertThrows(IllegalArgumentException.class, () -> PurchaseMath.total(100, 0));
    }

    @Test
    void quantityClamping() {
        assertEquals(1, PurchaseMath.clampQuantity(-5, 64));
        assertEquals(64, PurchaseMath.clampQuantity(999, 64));
        assertEquals(7, PurchaseMath.clampQuantity(7, 64));
        assertEquals(3, PurchaseMath.maxAffordable(350, 100, 64));
        assertEquals(1, PurchaseMath.maxAffordable(0, 100, 64));
    }

    @Test
    void coinFormatting() {
        CoinFormat format = new CoinFormat();
        assertEquals("0", format.format(0));
        assertEquals("999", format.format(999));
        assertEquals("1,000", format.format(1000));
        assertEquals("1,234,567", format.format(1234567));
        assertEquals("-12,500", format.format(-12500));
        format.setGrouping("");
        assertEquals("1234567", format.format(1234567));
    }

    @Test
    void dayKeyAndDurations() {
        assertEquals(20261116, TimeUtil.dayKey(LocalDate.of(2026, 11, 16)));
        assertEquals("0s", TimeUtil.formatDuration(0));
        assertEquals("1s", TimeUtil.formatDuration(1));
        assertEquals("1m 1s", TimeUtil.formatDuration(61_000));
        assertEquals("2h", TimeUtil.formatDuration(7_200_000));
        assertEquals("1d 1h", TimeUtil.formatDuration(90_000_000));
    }

    @Test
    void rewardItemParsing() {
        RewardItem nexo = RewardItem.parse("nexo:cosmetic_key 3");
        assertTrue(nexo.isNexo());
        assertEquals("cosmetic_key", nexo.nexoId());
        assertEquals(3, nexo.amount());

        RewardItem vanilla = RewardItem.parse("minecraft:diamond");
        assertEquals("DIAMOND", vanilla.material());
        assertEquals(1, vanilla.amount());

        assertNull(RewardItem.parse(""));
        assertNull(RewardItem.parse("nexo:"));
        assertNull(RewardItem.parse("DIAMOND lots"));
    }

    @Test
    void legacyColourCodes() {
        assertEquals("<gold>Hello <bold>there", Text.legacyToMini("&6Hello &lthere"));
        assertEquals("<#ff00aa>pink", Text.legacyToMini("&#ff00aapink"));
        assertEquals("<red>already mini", Text.legacyToMini("<red>already mini"));
    }
}
