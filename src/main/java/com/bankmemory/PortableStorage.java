package com.bankmemory;

import com.bankmemory.data.BankItem;
import com.bankmemory.data.BankSave.Source;
import com.google.common.collect.ImmutableList;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;

final class PortableStorage {
    // Enum used by the game's bolt_pouch_return_slot script. Slot zero is equipped ammo, not storage.
    private static final int BOLT_ENUM = 336;
    private static final int[][] BOLTS = {
        {VarbitID.XBOWS_POUCH_SLOT1, VarbitID.XBOWS_POUCH_NUM1},
        {VarbitID.XBOWS_POUCH_SLOT2, VarbitID.XBOWS_POUCH_NUM2},
        {VarbitID.XBOWS_POUCH_SLOT3, VarbitID.XBOWS_POUCH_NUM3},
        {VarbitID.XBOWS_POUCH_SLOT4, VarbitID.XBOWS_POUCH_NUM4}
    };
    private static final int[][] SCROLLS = {
        {VarbitID.BOOKOFSCROLLS_NARDAH, ItemID.TELEPORTSCROLL_NARDAH},
        {VarbitID.BOOKOFSCROLLS_DIGSITE, ItemID.TELEPORTSCROLL_DIGSITE},
        {VarbitID.BOOKOFSCROLLS_FELDIP, ItemID.TELEPORTSCROLL_FELDIP},
        {VarbitID.BOOKOFSCROLLS_LUNARISLE, ItemID.TELEPORTSCROLL_LUNARISLE},
        {VarbitID.BOOKOFSCROLLS_MORTTON, ItemID.TELEPORTSCROLL_MORTTON},
        {VarbitID.BOOKOFSCROLLS_PESTCONTROL, ItemID.TELEPORTSCROLL_PESTCONTROL},
        {VarbitID.BOOKOFSCROLLS_PISCATORIS, ItemID.TELEPORTSCROLL_PISCATORIS},
        {VarbitID.BOOKOFSCROLLS_TAIBWO, ItemID.TELEPORTSCROLL_TAIBWO},
        {VarbitID.BOOKOFSCROLLS_ELF, ItemID.TELEPORTSCROLL_ELF},
        {VarbitID.BOOKOFSCROLLS_MOSLES, ItemID.TELEPORTSCROLL_MOSLES},
        {VarbitID.BOOKOFSCROLLS_LUMBERYARD, ItemID.TELEPORTSCROLL_LUMBERYARD},
        {VarbitID.BOOKOFSCROLLS_ZULANDRA, ItemID.TELEPORTSCROLL_ZULANDRA},
        {VarbitID.BOOKOFSCROLLS_CERBERUS, ItemID.TELEPORTSCROLL_CERBERUS},
        {VarbitID.BOOKOFSCROLLS_REVENANTS, ItemID.TELEPORTSCROLL_REVENANTS},
        {VarbitID.BOOKOFSCROLLS_WATSON_LOWBITS, ItemID.TELEPORTSCROLL_WATSON},
        {VarbitID.BOOKOFSCROLLS_GUTHIXIAN_TEMPLE, ItemID.TELEPORTSCROLL_GUTHIXIAN_TEMPLE},
        {VarbitID.BOOKOFSCROLLS_SPIDERCAVE, ItemID.TELEPORTSCROLL_SPIDERCAVE},
        {VarbitID.BOOKOFSCROLLS_COLOSSAL_WYRM, ItemID.TELEPORTSCROLL_COLOSSAL_WYRM},
        {VarbitID.BOOKOFSCROLLS_CHASMOFFIRE, ItemID.TELEPORTSCROLL_CHASMOFFIRE},
        {VarbitID.BOOKOFSCROLLS_ARDEAGLAIS, ItemID.TELEPORTSCROLL_ARDEAGLAIS}
    };

    static boolean changed(int bit, int varp) {
        if (varp == VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO || varp == VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO_AMOUNT
                || bit == VarbitID.BOOKOFSCROLLS_WATSON_HIGHBITS) return true;
        for (int[] slot : BOLTS) if (slot[0] == bit || slot[1] == bit) return true;
        for (int[] scroll : SCROLLS) if (scroll[0] == bit) return true;
        return false;
    }

    static void capture(Client client, Map<Source, ImmutableList<BankItem>> updates) {
        ImmutableList.Builder<BankItem> bolts = ImmutableList.builder();
        for (int[] slot : BOLTS) {
            int type = client.getVarbitValue(slot[0]);
            int qty = client.getVarbitValue(slot[1]);
            if (type > 0 && qty > 0) {
                int item = client.getEnum(BOLT_ENUM).getIntValue(type);
                if (item > 0) bolts.add(new BankItem(item, qty));
            }
        }
        updates.put(Source.BOLT_POUCH, bolts.build());
        int ammo = client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO);
        int count = client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO_AMOUNT);
        updates.put(Source.QUIVER, ammo > 0 && count > 0 ? ImmutableList.of(new BankItem(ammo, count)) : ImmutableList.of());
        ImmutableList.Builder<BankItem> book = ImmutableList.builder();
        for (int[] scroll : SCROLLS) {
            int qty = client.getVarbitValue(scroll[0]);
            if (scroll[1] == ItemID.TELEPORTSCROLL_WATSON) qty += client.getVarbitValue(VarbitID.BOOKOFSCROLLS_WATSON_HIGHBITS) * 256;
            if (qty > 0) book.add(new BankItem(scroll[1], qty));
        }
        updates.put(Source.SCROLL_BOOK, book.build());
    }

    static Source checkSource(int item) {
        switch (item) {
            case ItemID.FISH_BARREL_OPEN:
            case ItemID.FISH_BARREL_CLOSED:
            case ItemID.FISH_SACK_BARREL_OPEN:
            case ItemID.FISH_SACK_BARREL_CLOSED: return Source.FISH_BARREL;
            case ItemID.LOG_BASKET_OPEN:
            case ItemID.LOG_BASKET_CLOSED:
            case ItemID.FORESTRY_BASKET_OPEN:
            case ItemID.FORESTRY_BASKET_CLOSED: return Source.LOG_BASKET;
            case ItemID.HG_MEATPOUCH_SMALL:
            case ItemID.HG_MEATPOUCH_SMALL_OPEN:
            case ItemID.HG_MEATPOUCH_LARGE:
            case ItemID.HG_MEATPOUCH_LARGE_OPEN: return Source.MEAT_POUCH;
            case ItemID.HG_FURPOUCH_SMALL:
            case ItemID.HG_FURPOUCH_SMALL_OPEN:
            case ItemID.HG_FURPOUCH_MED:
            case ItemID.HG_FURPOUCH_MED_OPEN:
            case ItemID.HG_FURPOUCH_LARGE:
            case ItemID.HG_FURPOUCH_LARGE_OPEN: return Source.FUR_POUCH;
            default: return null;
        }
    }

    private static final Pattern ROW = Pattern.compile("(\\d{1,3})\\s*[x×]\\s*(.+)", Pattern.CASE_INSENSITIVE);

    static boolean opensReport(String option, Source source) {
        return source != null && ("Check".equalsIgnoreCase(option) || (source == Source.LOG_BASKET
                && ("View".equalsIgnoreCase(option) || "Empty basket".equalsIgnoreCase(option))));
    }

    // Return null for a total-only or incomplete check; it must not overwrite a known breakdown.
    static ImmutableList<BankItem> report(String raw, Source source, ToIntFunction<String> itemId) {
        if (raw == null) return null;
        String text = raw.replace("<br>", " ").replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").trim();
        String container = source == Source.LOG_BASKET ? "basket" : source == Source.FISH_BARREL ? "barrel" : "pouch";
        if (!text.toLowerCase(java.util.Locale.ROOT).contains(container)) return null;
        if (text.endsWith(" is empty.")) return ImmutableList.of();
        int colon = text.indexOf(':');
        if (colon < 0) return null;
        ImmutableList.Builder<BankItem> items = ImmutableList.builder();
        for (String entry : text.substring(colon + 1).replaceFirst("\\.$", "").split(",")) {
            var row = ROW.matcher(entry.trim());
            if (!row.matches()) return null;
            int id = itemId.applyAsInt(row.group(2).trim());
            if (id <= 0) return null;
            items.add(new BankItem(id, Integer.parseInt(row.group(1))));
        }
        return items.build();
    }
}
