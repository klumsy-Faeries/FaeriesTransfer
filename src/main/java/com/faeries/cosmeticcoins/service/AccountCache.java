package com.faeries.cosmeticcoins.service;

import com.faeries.cosmeticcoins.storage.PlayerAccount;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

// db is the source of truth. writes are stamped so an older refresh can't clobber a newer local write
public final class AccountCache {

    private record Entry(PlayerAccount account, long stamp) {
    }

    private final ConcurrentHashMap<UUID, Entry> accounts = new ConcurrentHashMap<>();

    public static long now() {
        return System.nanoTime();
    }

    public Optional<PlayerAccount> get(UUID uuid) {
        Entry entry = accounts.get(uuid);
        return entry == null ? Optional.empty() : Optional.of(entry.account());
    }

    public long balance(UUID uuid) {
        Entry entry = accounts.get(uuid);
        return entry == null ? 0 : entry.account().balance();
    }

    public boolean isLoaded(UUID uuid) {
        return accounts.containsKey(uuid);
    }

    public void put(PlayerAccount account) {
        accounts.put(account.uuid(), new Entry(account, now()));
    }

    public void remove(UUID uuid) {
        accounts.remove(uuid);
    }

    public void update(UUID uuid, UnaryOperator<PlayerAccount> change) {
        accounts.computeIfPresent(uuid, (k, v) -> new Entry(change.apply(v.account()), now()));
    }

    public void updateBalance(UUID uuid, long balance) {
        update(uuid, account -> account.withBalance(balance));
    }

    public boolean refresh(UUID uuid, PlayerAccount fresh, long readStamp) {
        boolean[] changed = new boolean[1];
        accounts.computeIfPresent(uuid, (k, v) -> {
            if (v.stamp() > readStamp) {
                return v;
            }
            changed[0] = v.account().balance() != fresh.balance();
            return new Entry(fresh, readStamp);
        });
        return changed[0];
    }

    public Set<UUID> keys() {
        return accounts.keySet();
    }

    public void clear() {
        accounts.clear();
    }
}
