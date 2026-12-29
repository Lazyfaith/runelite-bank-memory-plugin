package com.bankmemory.data;

import com.bankmemory.BankMemoryPlugin;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.ConfigManager;

/**
 * Item counts for storages outside the bank container. Saved per RuneScape profile, so each account
 * and world type has its own counts.
 */
@Singleton
public class ExtraStorageStore {
    private static final String SEED_VAULT_KEY = "seedVaultCounts";
    private static final String POTION_STORAGE_KEY = "potionStorageCounts";

    private final ConfigManager configManager;

    @Inject
    ExtraStorageStore(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public int getSeedVaultCount(int itemId) {
        return load(SEED_VAULT_KEY).getOrDefault(itemId, 0);
    }

    public int getPotionStorageCount(int itemId) {
        return load(POTION_STORAGE_KEY).getOrDefault(itemId, 0);
    }

    public void saveSeedVault(Map<Integer, Integer> counts) {
        save(SEED_VAULT_KEY, counts);
    }

    public void savePotionStorage(Map<Integer, Integer> counts) {
        save(POTION_STORAGE_KEY, counts);
    }

    private void save(String key, Map<Integer, Integer> counts) {
        String encoded = encode(counts);
        if (!encoded.equals(configManager.getRSProfileConfiguration(BankMemoryPlugin.CONFIG_GROUP, key))) {
            configManager.setRSProfileConfiguration(BankMemoryPlugin.CONFIG_GROUP, key, encoded);
        }
    }

    private Map<Integer, Integer> load(String key) {
        return decode(configManager.getRSProfileConfiguration(BankMemoryPlugin.CONFIG_GROUP, key));
    }

    static String encode(Map<Integer, Integer> counts) {
        return new TreeMap<>(counts).entrySet().stream()
                .map(e -> e.getKey() + ":" + e.getValue())
                .collect(Collectors.joining(","));
    }

    static Map<Integer, Integer> decode(String encoded) {
        Map<Integer, Integer> counts = new TreeMap<>();
        if (encoded == null || encoded.isEmpty()) {
            return counts;
        }
        for (String entry : encoded.split(",")) {
            String[] parts = entry.split(":");
            counts.put(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        }
        return counts;
    }
}
