package com.bankmemory;

import com.bankmemory.data.BankItem;
import com.google.common.collect.ImmutableList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.ItemID;

final class BasketFill {
    static final Set<Integer> LOGS = Set.of(ItemID.LOGS, ItemID.OAK_LOGS, ItemID.WILLOW_LOGS,
            ItemID.MAPLE_LOGS, ItemID.YEW_LOGS, ItemID.MAGIC_LOGS, ItemID.REDWOOD_LOGS, ItemID.ROSEWOOD_LOGS,
            ItemID.ACHEY_TREE_LOGS, ItemID.ARCTIC_PINE_LOGS, ItemID.TEAK_LOGS, ItemID.MAHOGANY_LOGS, ItemID.BARK);

    static Map<Integer, Integer> logs(ItemContainer inventory) {
        Map<Integer, Integer> result = new LinkedHashMap<>();
        for (Item item : inventory.getItems()) {
            if (LOGS.contains(item.getId())) result.merge(item.getId(), item.getQuantity(), Integer::sum);
        }
        return result;
    }

    static ImmutableList<BankItem> apply(ImmutableList<BankItem> stored, Map<Integer, Integer> before, Map<Integer, Integer> after) {
        Map<Integer, Long> counts = new LinkedHashMap<>();
        for (BankItem item : stored) counts.put(item.getItemId(), item.getQuantity());
        boolean changed = false;
        for (var entry : before.entrySet()) {
            int moved = entry.getValue() - after.getOrDefault(entry.getKey(), 0);
            if (moved > 0) {
                counts.merge(entry.getKey(), (long) moved, Long::sum);
                changed = true;
            }
        }
        if (!changed) return null;
        var items = ImmutableList.<BankItem>builder();
        counts.forEach((id, qty) -> items.add(new BankItem(id, qty)));
        return items.build();
    }
}
