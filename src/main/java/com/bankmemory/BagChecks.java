package com.bankmemory;

import com.bankmemory.data.BankItem;
import com.bankmemory.data.BankSave.Source;
import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;

// Check messages are authoritative; guessing from inventory changes can double-count transfers.
final class BagChecks {
    private static final Pattern GEMS_FIRST = Pattern.compile("Sapphires: (\\d{1,2}) / Emeralds: (\\d{1,2}) / Rubies: (\\d{1,2})");
    private static final Pattern GEMS_LAST = Pattern.compile("Diamonds: (\\d{1,2}) / Dragonstones: (\\d{1,2})\\.?");
    private static final Pattern HERB = Pattern.compile("(\\d{1,3}) x (Grimy .+)", Pattern.CASE_INSENSITIVE);
    private static final int[] HERBS = {ItemID.UNIDENTIFIED_GUAM, ItemID.UNIDENTIFIED_MARENTILL, ItemID.UNIDENTIFIED_TARROMIN, ItemID.UNIDENTIFIED_HARRALANDER, ItemID.UNIDENTIFIED_RANARR, ItemID.UNIDENTIFIED_TOADFLAX, ItemID.UNIDENTIFIED_IRIT, ItemID.UNIDENTIFIED_AVANTOE, ItemID.UNIDENTIFIED_KWUARM, ItemID.UNIDENTIFIED_HUASCA, ItemID.UNIDENTIFIED_SNAPDRAGON, ItemID.UNIDENTIFIED_CADANTINE, ItemID.UNIDENTIFIED_LANTADYME, ItemID.UNIDENTIFIED_DWARF_WEED, ItemID.UNIDENTIFIED_TORSTOL};
    private List<BankItem> herbs, gems;
    private boolean gemsComplete, herbsComplete;

    void accept(String message, ItemManager manager) {
        message = message.replace("silklined herb sack", "herb sack");
        if (message.startsWith("The herb sack is empty") || message.startsWith("You look in your herb sack")) {
            herbs = new ArrayList<>();
            herbsComplete = message.startsWith("The herb sack is empty");
            return;
        }
        if (herbs != null) {
            Matcher line = HERB.matcher(message.trim());
            if (line.matches()) {
                for (int id : HERBS) {
                    if (manager.getItemComposition(id).getName().equalsIgnoreCase(line.group(2))) {
                        add(herbs, id, line.group(1));
                        herbsComplete = true;
                        break;
                    }
                }
            }
        }
        Matcher first = GEMS_FIRST.matcher(message);
        if (first.matches()) {
            gems = new ArrayList<>();
            gemsComplete = false;
            add(gems, ItemID.UNCUT_SAPPHIRE, first.group(1));
            add(gems, ItemID.UNCUT_EMERALD, first.group(2));
            add(gems, ItemID.UNCUT_RUBY, first.group(3));
        } else if (gems != null && !gemsComplete) {
            Matcher last = GEMS_LAST.matcher(message);
            if (last.matches()) {
                add(gems, ItemID.UNCUT_DIAMOND, last.group(1));
                add(gems, ItemID.UNCUT_DRAGONSTONE, last.group(2));
                gemsComplete = true;
            }
        }
    }

    private static void add(List<BankItem> items, int id, String count) {
        int qty = Integer.parseInt(count);
        if (qty > 0) items.add(new BankItem(id, qty));
    }

    boolean pending() { return herbs != null || gems != null; }

    void drain(Map<Source, ImmutableList<BankItem>> updates) {
        if (herbsComplete) updates.put(Source.HERB_SACK, ImmutableList.copyOf(herbs));
        if (gemsComplete) updates.put(Source.GEM_BAG, ImmutableList.copyOf(gems));
        reset();
    }

    void reset() {
        herbs = gems = null;
        herbsComplete = gemsComplete = false;
    }
}
