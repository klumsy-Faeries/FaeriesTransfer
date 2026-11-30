## Commands

| Command | Permission | Default |
|---|---|---|
| `/turnin` | `cosmeticcoins.turnin` | all |
| `/coinshop` | `cosmeticcoins.shop` | all |
| `/coins` | `cosmeticcoins.balance` | all |
| `/coins <player>` | `cosmeticcoins.balance.others` | op |
| `/coins claim` | `cosmeticcoins.claim` | all |
| `/cosmeticcoins give/take/set <player> <n>` | `cosmeticcoins.admin.<sub>` | op |
| `/cosmeticcoins balance <player>` | `cosmeticcoins.admin.balance` | op |
| `/cosmeticcoins history <player> [page]` | `cosmeticcoins.admin.history` | op |
| `/cosmeticcoins check` | `cosmeticcoins.admin.check` | op |
| `/cosmeticcoins find <pattern>` | `cosmeticcoins.admin.find` | op |
| `/cosmeticcoins reload` | `cosmeticcoins.admin.reload` | op |

`check` shows info about the item you're holding (nexo id, file, type, whether it can be turned in). `find` searches nexo ids, e.g. `/cosmeticcoins find hat_*`.

Bypass perms: `cosmeticcoins.bypass.cooldown`, `cosmeticcoins.bypass.dailycap`, `cosmeticcoins.bypass.shoplimits`.

Placeholders: `%cosmeticcoins_balance%`, `_balance_raw`, `_daily_earned`, `_daily_remaining`, `_daily_cap`, `_cooldown`.


## values.yml

Items are matched by Nexo id. Checked in this order:

1. `materials` - allowed/blocked vanilla types. Handy for keeping wraps out if they use a different base item.
2. `blocked` / `blocked-files` - never accepted. Wraps are blocked by default.
3. `items` - exact id with a value (`-1` = not accepted).
4. `groups` - first group whose `match` or `files` patterns fit.
5. `default-value` - everything else (100 by default, `-1` to turn off).

Since the default applies to every Nexo item, either block furniture/tools/etc or set `default-value: -1` and use groups.
