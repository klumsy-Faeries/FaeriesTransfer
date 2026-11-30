package com.faeries.cosmeticcoins.model;

// negative slot = hidden
public record ButtonSpec(int slot, IconSpec icon) {

    public boolean visible(int size) {
        return slot >= 0 && slot < size;
    }
}
