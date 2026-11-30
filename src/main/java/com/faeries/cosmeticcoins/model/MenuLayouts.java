package com.faeries.cosmeticcoins.model;

import java.util.List;
import java.util.Set;

public final class MenuLayouts {

    public record TurnIn(String title, int rows, Set<Integer> depositSlots, IconSpec filler, List<String> depositedLore,
                         ButtonSpec confirm, ButtonSpec confirmEmpty, ButtonSpec processing, ButtonSpec returnAll,
                         ButtonSpec shop, ButtonSpec balance, ButtonSpec info, String summaryLine) {
        public int size() {
            return rows * 9;
        }
    }

    public record Shop(String title, int rows, IconSpec filler, ButtonSpec balance, ButtonSpec turnIn,
                       ButtonSpec previousPage, ButtonSpec nextPage, List<String> cannotAffordLore,
                       List<String> limitReachedLore) {
        public int size() {
            return rows * 9;
        }
    }

    public record Confirm(String title, int rows, IconSpec filler, int previewSlot, List<String> previewLore,
                          ButtonSpec minusTen, ButtonSpec minusOne, ButtonSpec plusOne, ButtonSpec plusTen,
                          ButtonSpec confirm, ButtonSpec cannotAfford, ButtonSpec processing, ButtonSpec cancel,
                          ButtonSpec balance) {
        public int size() {
            return rows * 9;
        }
    }

    private final TurnIn turnIn;
    private final Shop shop;
    private final Confirm confirm;

    public MenuLayouts(TurnIn turnIn, Shop shop, Confirm confirm) {
        this.turnIn = turnIn;
        this.shop = shop;
        this.confirm = confirm;
    }

    public TurnIn turnIn() {
        return turnIn;
    }

    public Shop shop() {
        return shop;
    }

    public Confirm confirm() {
        return confirm;
    }
}
