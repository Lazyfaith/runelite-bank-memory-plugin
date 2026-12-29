package com.bankmemory;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;

/**
 * Reads potion storage through the game's own client scripts, the same way RuneLite's Bank Tags
 * plugin does. Must be called on the client thread.
 */
class PotionStorageReader {
    private static final int DEFAULT_DOSES = 4;

    private final Client client;

    @Inject
    PotionStorageReader(Client client) {
        this.client = client;
    }

    /** Returns how many potions storage holds, keyed by the item id of every dose size. */
    Map<Integer, Integer> readCounts() {
        Map<Integer, Integer> counts = new HashMap<>();

        for (int potionEnumId : client.getEnum(EnumID.POTIONSTORE_POTIONS).getIntVals()) {
            EnumComposition potionEnum = client.getEnum(potionEnumId);
            addPotion(counts, potionEnum, readInt(ScriptID.POTIONSTORE_DOSES, potionEnumId));
        }

        for (int potionEnumId : client.getEnum(EnumID.POTIONSTORE_UNFINISHED_POTIONS).getIntVals()) {
            int doses = readInt(ScriptID.POTIONSTORE_DOSES, potionEnumId);
            int withdrawDoses = readInt(ScriptID.POTIONSTORE_WITHDRAW_DOSES, potionEnumId);
            if (doses > 0 && withdrawDoses > 0) {
                int itemId = client.getEnum(potionEnumId).getIntValue(withdrawDoses);
                counts.put(itemId, doses / withdrawDoses);
            }
        }

        int vials = client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS);
        if (vials > 0) {
            counts.put(ItemID.VIAL_EMPTY, vials);
        }
        return counts;
    }

    private int readInt(int scriptId, int potionEnumId) {
        client.runScript(scriptId, potionEnumId);
        return client.getIntStack()[0];
    }

    /**
     * Counts doses as 4-dose potions. Potions without a 4-dose form (such as barbarian mixes) are
     * counted in their largest size.
     */
    static void addPotion(Map<Integer, Integer> counts, EnumComposition potionEnum, int doses) {
        if (doses <= 0) {
            return;
        }
        int largestDose = 0;
        for (int key : potionEnum.getKeys()) {
            if (key <= DEFAULT_DOSES) {
                largestDose = Math.max(largestDose, key);
            }
        }
        if (largestDose == 0) {
            return;
        }
        for (int key : potionEnum.getKeys()) {
            if (key >= 1 && key <= largestDose) {
                counts.put(potionEnum.getIntValue(key), doses / largestDose);
            }
        }
    }
}
