package com.faeries.cosmeticcoins.model;

import java.util.List;

public record Reward(List<RewardItem> items, List<String> commands, boolean commandsPerUnit) {

    public Reward {
        items = items == null ? List.of() : List.copyOf(items);
        commands = commands == null ? List.of() : List.copyOf(commands);
    }

    public boolean hasItems() {
        return !items.isEmpty();
    }

    public boolean hasCommands() {
        return !commands.isEmpty();
    }

    public boolean isEmpty() {
        return items.isEmpty() && commands.isEmpty();
    }
}
