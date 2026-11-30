package com.faeries.cosmeticcoins.menu;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.config.Messages;
import com.faeries.cosmeticcoins.model.MenuLayouts;
import com.faeries.cosmeticcoins.service.TurnInService;
import com.faeries.cosmeticcoins.storage.PlayerAccount;
import com.faeries.cosmeticcoins.storage.TurnInOutcome;
import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.Text;
import com.faeries.cosmeticcoins.util.TimeUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// real stacks live in deposits, the gui only ever shows copies
public final class TurnInMenu extends Menu {

    private record Deposit(ItemStack stack, String nexoId, long unitValue) {
        long total() {
            return unitValue * stack.getAmount();
        }
    }

    private final MenuLayouts.TurnIn layout;
    private final TurnInService service;
    private final Messages messages;
    private final Map<Integer, Deposit> deposits = new LinkedHashMap<>();
    private boolean locked;
    private long lastRejectMessage;

    public TurnInMenu(CosmeticCoinsPlugin plugin, Player player) {
        super(plugin, player, plugin.config().menus().turnIn().rows(), plugin.config().menus().turnIn().title(),
                Placeholders.of("balance", plugin.coinFormat().format(plugin.cache().balance(player.getUniqueId()))));
        this.layout = plugin.config().menus().turnIn();
        this.service = plugin.turnIn();
        this.messages = plugin.config().messages();
    }

    @Override
    public void render() {
        fill(layout.filler());
        for (int slot : layout.depositSlots()) {
            Deposit deposit = deposits.get(slot);
            if (deposit == null) {
                inventory.setItem(slot, null);
            } else {
                Placeholders ph = Placeholders.of("value", coins(deposit.unitValue()))
                        .add("total", coins(deposit.total()))
                        .add("amount", deposit.stack().getAmount())
                        .add("id", deposit.nexoId());
                inventory.setItem(slot, plugin.items().withExtraLore(deposit.stack(), layout.depositedLore(), ph));
            }
        }
        long total = total();
        int count = count();
        long balance = balance();
        if (locked) {
            button(layout.processing(), null);
        } else if (deposits.isEmpty()) {
            button(layout.confirmEmpty(), null);
        } else {
            Placeholders ph = Placeholders.of("count", count)
                    .add("stacks", deposits.size())
                    .add("total", coins(total))
                    .add("balance", coins(balance))
                    .add("after", coins(balance + total))
                    .add("items", summaryLines());
            button(layout.confirm(), ph);
        }
        button(layout.returnAll(), null);
        button(layout.shop(), null);
        renderBalance();
        renderInfo();
    }

    private void renderBalance() {
        button(layout.balance(), Placeholders.of("balance", coins(balance())));
    }

    private void renderInfo() {
        var settings = plugin.config().settings();
        Optional<PlayerAccount> account = plugin.cache().get(player.getUniqueId());
        int dayKey = TimeUtil.dayKey(settings.dailyZone);
        long earned = account.map(a -> a.dailyEarnedOn(dayKey)).orElse(0L);
        long cap = settings.dailyCap;
        String cooldown = "Ready";
        if (settings.cooldownMillis > 0 && account.isPresent()) {
            long remaining = settings.cooldownMillis - (System.currentTimeMillis() - account.get().lastTurnIn());
            if (remaining > 0) {
                cooldown = TimeUtil.formatDuration(remaining);
            }
        }
        Placeholders ph = Placeholders.of("cooldown", cooldown)
                .add("daily_earned", coins(earned))
                .add("daily_cap", cap < 0 ? "∞" : coins(cap))
                .add("daily_remaining", cap < 0 ? "∞" : coins(Math.max(0, cap - earned)));
        button(layout.info(), ph);
    }

    @Override
    public void refreshBalance() {
        if (!locked) {
            render();
        }
    }

    private List<Component> summaryLines() {
        Map<String, long[]> grouped = new LinkedHashMap<>();
        for (Deposit deposit : deposits.values()) {
            long[] acc = grouped.computeIfAbsent(deposit.nexoId(), k -> new long[2]);
            acc[0] += deposit.stack().getAmount();
            acc[1] += deposit.total();
        }
        List<Component> lines = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : grouped.entrySet()) {
            lines.add(Text.item(layout.summaryLine(), Placeholders.of("id", entry.getKey())
                    .add("amount", entry.getValue()[0])
                    .add("total", coins(entry.getValue()[1]))));
        }
        return lines;
    }

    private long total() {
        long total = 0;
        for (Deposit deposit : deposits.values()) {
            total += deposit.total();
        }
        return total;
    }

    private int count() {
        int count = 0;
        for (Deposit deposit : deposits.values()) {
            count += deposit.stack().getAmount();
        }
        return count;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        if (locked) {
            return;
        }
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) {
            return;
        }
        ClickType click = event.getClick();
        if (event.getRawSlot() < size) {
            int slot = event.getSlot();
            if (layout.depositSlots().contains(slot)) {
                Deposit deposit = deposits.get(slot);
                if (deposit != null) {
                    takeBack(slot, click.isRightClick() ? 1 : deposit.stack().getAmount());
                }
            } else if (isButton(layout.confirm(), slot)) {
                confirm();
            } else if (isButton(layout.returnAll(), slot)) {
                returnAll();
            } else if (isButton(layout.shop(), slot)) {
                messages.sound(player, "click");
                switchTo(() -> new ShopMenu(plugin, player, 1));
            }
            return;
        }
        if (click != ClickType.LEFT && click != ClickType.RIGHT && click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT) {
            return;
        }
        ItemStack item = event.getCurrentItem();
        if (item == null || item.isEmpty()) {
            return;
        }
        TurnInService.Evaluation evaluation = service.evaluate(item);
        if (!evaluation.isNexo()) {
            reject("turn-in.not-nexo-item");
            return;
        }
        switch (evaluation.eligibility().status()) {
            case BLOCKED -> {
                reject("turn-in.blocked");
                return;
            }
            case WRONG_MATERIAL -> {
                reject("turn-in.wrong-material");
                return;
            }
            case NO_VALUE -> {
                reject("turn-in.no-value");
                return;
            }
            default -> {
            }
        }
        int wanted = click.isRightClick() ? 1 : item.getAmount();
        int moved = deposit(item, evaluation.nexoId(), evaluation.eligibility().unitValue(), wanted);
        if (moved <= 0) {
            reject("turn-in.menu-full");
            return;
        }
        int remaining = item.getAmount() - moved;
        if (remaining <= 0) {
            clicked.setItem(event.getSlot(), null);
        } else {
            ItemStack rest = item.clone();
            rest.setAmount(remaining);
            clicked.setItem(event.getSlot(), rest);
        }
        messages.sound(player, "deposit");
        render();
    }

    private void reject(String messageKey) {
        long now = System.currentTimeMillis();
        if (now - lastRejectMessage > 400) {
            lastRejectMessage = now;
            messages.send(player, messageKey);
            messages.sound(player, "reject");
        }
    }

    private int deposit(ItemStack item, String nexoId, long unitValue, int amount) {
        int left = amount;
        int max = Math.max(1, item.getMaxStackSize());
        for (Deposit deposit : deposits.values()) {
            if (left <= 0) {
                break;
            }
            ItemStack stack = deposit.stack();
            if (stack.getAmount() < max && stack.isSimilar(item)) {
                int add = Math.min(max - stack.getAmount(), left);
                stack.setAmount(stack.getAmount() + add);
                left -= add;
            }
        }
        for (int slot : layout.depositSlots()) {
            if (left <= 0) {
                break;
            }
            if (deposits.containsKey(slot)) {
                continue;
            }
            ItemStack copy = item.clone();
            int add = Math.min(max, left);
            copy.setAmount(add);
            deposits.put(slot, new Deposit(copy, nexoId, unitValue));
            left -= add;
        }
        return amount - left;
    }

    private void takeBack(int slot, int amount) {
        Deposit deposit = deposits.get(slot);
        if (deposit == null) {
            return;
        }
        ItemStack give = deposit.stack().clone();
        give.setAmount(Math.min(amount, deposit.stack().getAmount()));
        // addItem shrinks the stack on partial merges, so grab the amount first
        int requested = give.getAmount();
        var leftovers = player.getInventory().addItem(give);
        int notGiven = 0;
        for (ItemStack rest : leftovers.values()) {
            notGiven += rest.getAmount();
        }
        int given = requested - notGiven;
        if (given <= 0) {
            reject("turn-in.inventory-full");
            return;
        }
        int remaining = deposit.stack().getAmount() - given;
        if (remaining <= 0) {
            deposits.remove(slot);
        } else {
            deposit.stack().setAmount(remaining);
        }
        messages.sound(player, "click");
        render();
    }

    private void returnAll() {
        if (deposits.isEmpty()) {
            return;
        }
        for (Integer slot : new ArrayList<>(deposits.keySet())) {
            takeBack(slot, deposits.get(slot).stack().getAmount());
        }
        render();
    }

    private List<ItemStack> drain() {
        List<ItemStack> items = new ArrayList<>();
        for (Deposit deposit : deposits.values()) {
            items.add(deposit.stack());
        }
        deposits.clear();
        return items;
    }

    private void confirm() {
        if (deposits.isEmpty()) {
            reject("turn-in.nothing-selected");
            return;
        }
        if (service.isBusy(player.getUniqueId())) {
            reject("turn-in.busy");
            return;
        }
        // rules might've been reloaded, recheck
        boolean changed = false;
        for (Integer slot : new ArrayList<>(deposits.keySet())) {
            Deposit deposit = deposits.get(slot);
            TurnInService.Evaluation evaluation = service.evaluate(deposit.stack());
            if (!evaluation.isEligible() || evaluation.eligibility().unitValue() != deposit.unitValue()
                    || !evaluation.nexoId().equals(deposit.nexoId())) {
                changed = true;
                if (evaluation.isEligible()) {
                    deposits.put(slot, new Deposit(deposit.stack(), evaluation.nexoId(), evaluation.eligibility().unitValue()));
                } else {
                    takeBack(slot, deposit.stack().getAmount());
                }
            }
        }
        if (changed) {
            messages.send(player, "turn-in.item-changed");
            render();
            return;
        }

        long total = total();
        int count = count();
        String details = detailsSummary();
        locked = true;
        List<ItemStack> taken = drain();
        render();

        try {
            // service owns the items now, gives them back itself on failure
            service.process(player, taken, total, count, details, outcome -> {
                locked = false;
                switch (outcome) {
                    case TurnInOutcome.Success success -> {
                        messages.send(player, "turn-in.success", Placeholders.of("count", count)
                                .add("total", coins(total))
                                .add("balance", coins(success.balanceAfter())));
                        messages.sound(player, "turn-in-success");
                    }
                    case TurnInOutcome.Cooldown cooldown -> {
                        messages.send(player, "turn-in.cooldown", Placeholders.of("time", TimeUtil.formatDuration(cooldown.remainingMillis())));
                        messages.sound(player, "error");
                    }
                    case TurnInOutcome.DailyCap cap -> {
                        messages.send(player, "turn-in.daily-cap", Placeholders.of("cap", coins(cap.cap()))
                                .add("remaining", coins(cap.remaining())));
                        messages.sound(player, "error");
                    }
                    case TurnInOutcome.Error error -> {
                        messages.send(player, error.itemsStored() ? "turn-in.failed-stored" : "turn-in.failed-returned");
                        messages.sound(player, "error");
                    }
                }
                if (!isClosed()) {
                    render();
                }
            });
        } catch (RuntimeException e) {
            // nothing hit the db, just put them back
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Could not start the turn-in of " + player.getName(), e);
            locked = false;
            restore(taken);
            messages.send(player, "turn-in.failed-returned");
            messages.sound(player, "error");
            if (!isClosed()) {
                render();
            }
        }
    }

    private void restore(List<ItemStack> stacks) {
        List<ItemStack> overflow = new ArrayList<>();
        for (ItemStack stack : stacks) {
            TurnInService.Evaluation evaluation = service.evaluate(stack);
            int moved = evaluation.isEligible()
                    ? deposit(stack, evaluation.nexoId(), evaluation.eligibility().unitValue(), stack.getAmount())
                    : 0;
            if (moved < stack.getAmount()) {
                ItemStack rest = stack.clone();
                rest.setAmount(stack.getAmount() - moved);
                overflow.add(rest);
            }
        }
        if (!overflow.isEmpty()) {
            plugin.delivery().giveOrStore(player, overflow, "turnin-restore");
        }
    }

    private String detailsSummary() {
        Map<String, long[]> grouped = new LinkedHashMap<>();
        for (Deposit deposit : deposits.values()) {
            long[] acc = grouped.computeIfAbsent(deposit.nexoId(), k -> new long[2]);
            acc[0] += deposit.stack().getAmount();
            acc[1] += deposit.total();
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, long[]> entry : grouped.entrySet()) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(entry.getValue()[0]).append("x ").append(entry.getKey()).append('=').append(entry.getValue()[1]);
        }
        return sb.toString();
    }

    @Override
    protected void onClosed() {
        if (locked) {
            return; // in flight, callback deals with it
        }
        List<ItemStack> items = drain();
        if (!items.isEmpty()) {
            plugin.delivery().giveOrStore(player, items, "turnin-close");
            messages.send(player, "turn-in.items-returned");
        }
    }
}
