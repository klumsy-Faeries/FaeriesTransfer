package com.faeries.cosmeticcoins.command;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.config.Messages;
import com.faeries.cosmeticcoins.model.Eligibility;
import com.faeries.cosmeticcoins.service.AdminService;
import com.faeries.cosmeticcoins.service.TurnInService;
import com.faeries.cosmeticcoins.storage.TransactionRecord;
import com.faeries.cosmeticcoins.util.Glob;
import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.Text;
import com.faeries.cosmeticcoins.util.TimeUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class AdminCommand implements TabExecutor {

    public static final String PERM_ADMIN = "cosmeticcoins.admin";

    private static final List<String> SUBCOMMANDS = List.of("give", "take", "set", "balance", "history", "check", "find", "reload");
    private static final int FIND_LIMIT = 40;

    private final CosmeticCoinsPlugin plugin;

    public AdminCommand(CosmeticCoinsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        Messages messages = plugin.config().messages();
        if (args.length == 0) {
            sender.sendMessage(messages.component("admin.usage"));
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (!SUBCOMMANDS.contains(sub)) {
            sender.sendMessage(messages.component("admin.usage"));
            return true;
        }
        if (!sender.hasPermission(PERM_ADMIN + "." + sub)) {
            messages.send(sender, "general.no-permission");
            return true;
        }
        switch (sub) {
            case "reload" -> reload(sender);
            case "give", "take", "set" -> adjust(sender, sub, args);
            case "balance" -> balance(sender, args);
            case "history" -> history(sender, args);
            case "check" -> check(sender);
            case "find" -> find(sender, args);
            default -> sender.sendMessage(messages.component("admin.usage"));
        }
        return true;
    }

    private void check(CommandSender sender) {
        Messages messages = plugin.config().messages();
        if (!(sender instanceof Player player)) {
            messages.send(sender, "general.players-only");
            return;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || held.isEmpty()) {
            messages.send(player, "admin.check-no-item");
            return;
        }
        TurnInService.Evaluation evaluation = plugin.turnIn().evaluate(held);
        if (!evaluation.isNexo()) {
            messages.send(player, "admin.check-not-nexo");
            return;
        }
        String file = plugin.nexo().fileOf(evaluation.nexoId()).orElse("unknown");
        messages.send(player, "admin.check-result", Placeholders.of("id", evaluation.nexoId())
                .add("file", file)
                .add("material", held.getType().name())
                .add("verdict", verdict(evaluation.eligibility())));
    }

    private void find(CommandSender sender, String[] args) {
        Messages messages = plugin.config().messages();
        if (args.length < 2) {
            sender.sendMessage(messages.component("admin.usage"));
            return;
        }
        String pattern = args[1];
        Glob glob = Glob.compile(pattern.contains("*") || pattern.contains("?") ? pattern : "*" + pattern + "*");
        List<String> matches = new ArrayList<>();
        for (String id : plugin.nexo().ids()) {
            if (glob.matches(id)) {
                matches.add(id);
            }
        }
        if (matches.isEmpty()) {
            messages.send(sender, "admin.find-none", Placeholders.of("pattern", pattern));
            return;
        }
        Collections.sort(matches);
        String more = matches.size() > FIND_LIMIT
                ? Text.plain(messages.component("admin.find-more", Placeholders.of("shown", FIND_LIMIT)))
                : "";
        sender.sendMessage(messages.component("admin.find-header", Placeholders.of("count", matches.size())
                .add("pattern", pattern)
                .add("more", more)));
        for (String id : matches.subList(0, Math.min(FIND_LIMIT, matches.size()))) {
            String file = plugin.nexo().fileOf(id).orElse(null);
            String material = plugin.nexo().create(id).map(stack -> stack.getType().name()).orElse(null);
            Eligibility eligibility = plugin.config().values().evaluate(id, file, material);
            sender.sendMessage(messages.component("admin.find-line", Placeholders.of("id", id)
                    .add("file", file == null ? "unknown" : file)
                    .add("material", material == null ? "unknown" : material)
                    .add("verdict", verdict(eligibility))));
        }
    }

    private Component verdict(Eligibility eligibility) {
        Messages messages = plugin.config().messages();
        return switch (eligibility.status()) {
            case ELIGIBLE -> messages.component("admin.verdict-eligible", Placeholders.of("value", plugin.coinFormat().format(eligibility.unitValue()))
                    .add("matched", eligibility.matchedBy()));
            case BLOCKED -> messages.component("admin.verdict-blocked", Placeholders.of("matched", eligibility.matchedBy()));
            case WRONG_MATERIAL -> messages.component("admin.verdict-wrong-material", Placeholders.of("matched", eligibility.matchedBy()));
            case NO_VALUE -> messages.component("admin.verdict-no-value");
        };
    }

    private void reload(CommandSender sender) {
        Messages old = plugin.config().messages();
        try {
            plugin.reload();
            plugin.config().messages().send(sender, "general.reloaded");
        } catch (RuntimeException e) {
            plugin.getLogger().severe("Reload failed: " + e.getMessage());
            old.send(sender, "general.storage-unavailable");
        }
    }

    private void adjust(CommandSender sender, String sub, String[] args) {
        Messages messages = plugin.config().messages();
        if (args.length < 3) {
            sender.sendMessage(messages.component("admin.usage"));
            return;
        }
        long amount;
        try {
            amount = Long.parseLong(args[2]);
            if (amount < 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            messages.send(sender, "general.invalid-number", Placeholders.of("input", args[2]));
            return;
        }
        if (!plugin.isStorageReady()) {
            messages.send(sender, "general.storage-unavailable");
            return;
        }
        String type = switch (sub) {
            case "give" -> TransactionRecord.TYPE_ADMIN_GIVE;
            case "take" -> TransactionRecord.TYPE_ADMIN_TAKE;
            default -> TransactionRecord.TYPE_ADMIN_SET;
        };
        String actor = sender instanceof Player p ? p.getName() : "console";
        String name = args[1];
        withTarget(sender, name, target -> plugin.admin().adjust(target, type, amount, actor).thenAccept(balance -> {
            Placeholders ph = Placeholders.of("player", target.name())
                    .add("amount", plugin.coinFormat().format(amount))
                    .add("balance", plugin.coinFormat().format(balance));
            messages.send(sender, switch (sub) {
                case "give" -> "admin.gave";
                case "take" -> "admin.took";
                default -> "admin.set";
            }, ph);
            Player online = Bukkit.getPlayer(target.uuid());
            if (online != null && online != sender) {
                messages.send(online, "admin.received", Placeholders.of("balance", plugin.coinFormat().format(balance)));
            }
            plugin.menus().refreshBalance(target.uuid());
        }));
    }

    private void balance(CommandSender sender, String[] args) {
        Messages messages = plugin.config().messages();
        if (args.length < 2) {
            sender.sendMessage(messages.component("admin.usage"));
            return;
        }
        withTarget(sender, args[1], target -> plugin.admin().account(target.uuid()).thenAccept(account ->
                messages.send(sender, "balance.other", Placeholders.of("player", target.name())
                        .add("balance", plugin.coinFormat().format(account.map(a -> a.balance()).orElse(0L))))));
    }

    private void history(CommandSender sender, String[] args) {
        Messages messages = plugin.config().messages();
        if (args.length < 2) {
            sender.sendMessage(messages.component("admin.usage"));
            return;
        }
        int page = 1;
        if (args.length >= 3) {
            try {
                page = Math.max(1, Integer.parseInt(args[2]));
            } catch (NumberFormatException e) {
                messages.send(sender, "general.invalid-number", Placeholders.of("input", args[2]));
                return;
            }
        }
        int requested = page;
        withTarget(sender, args[1], target -> plugin.admin().history(target.uuid(), requested).thenAccept(result -> {
            if (result.records().isEmpty()) {
                messages.send(sender, "admin.history-empty");
                return;
            }
            sender.sendMessage(messages.component("admin.history-header", Placeholders.of("player", target.name())
                    .add("page", result.page()).add("pages", result.pages())));
            var zone = plugin.config().settings().dailyZone;
            for (TransactionRecord record : result.records()) {
                String delta = (record.delta() >= 0 ? "+" : "") + plugin.coinFormat().format(record.delta());
                String details = record.details() == null ? "" : record.details();
                if (record.actor() != null) {
                    details = (details.isEmpty() ? "" : details + " ") + "by " + record.actor();
                }
                sender.sendMessage(messages.component("admin.history-line", Placeholders.of("time", TimeUtil.timestamp(record.createdAt(), zone))
                        .add("type", record.type())
                        .add("delta", delta)
                        .add("balance", plugin.coinFormat().format(record.balanceAfter()))
                        .add("details", details)
                        .add("server", record.server())));
            }
        }));
    }

    private void withTarget(CommandSender sender, String name, java.util.function.Function<AdminService.Target, CompletableFuture<Void>> action) {
        Messages messages = plugin.config().messages();
        plugin.admin().resolve(name).thenCompose(target -> {
            if (target.isEmpty()) {
                messages.send(sender, "general.player-not-found", Placeholders.of("player", name));
                return CompletableFuture.<Void>completedFuture(null);
            }
            return action.apply(target.get());
        }).exceptionally(ex -> {
            plugin.getLogger().warning("Admin command failed: " + ex);
            messages.send(sender, "general.storage-unavailable");
            return null;
        });
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix) && sender.hasPermission(PERM_ADMIN + "." + sub)) {
                    out.add(sub);
                }
            }
        } else if (args.length == 2 && List.of("give", "take", "set", "balance", "history").contains(args[0].toLowerCase(Locale.ROOT))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(online.getName());
                }
            }
        }
        return out;
    }
}
