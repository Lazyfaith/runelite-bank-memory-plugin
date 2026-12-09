package com.bankmemory.data;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.MoreObjects;
import com.google.common.collect.ImmutableList;
import com.google.gson.annotations.SerializedName;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Map;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.stream.Collectors;
import net.runelite.api.gameval.InventoryID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Nullable;
import lombok.Value;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;

@Value
public class BankSave {
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss, d MMM uuuu");
    private static final SaferUsernameFunction SAFER_USERNAME = new SaferUsernameFunction();
    private static final long ID_BASE = System.currentTimeMillis();
    private static final AtomicInteger idIncrementer = new AtomicInteger();

    private static final int NULL_ITEM_ID = -1;

    public enum Source {
        BANK("Bank", InventoryID.BANK), INVENTORY("Inventory", InventoryID.INV), EQUIPMENT("Equipped gear", InventoryID.WORN),
        SEED_VAULT("Seed vault", InventoryID.SEED_VAULT), POTIONS("Potion storage"),
        RUNE_POUCH("Rune pouch"), HERB_SACK("Herb sack"), GEM_BAG("Gem bag"),
        SEED_BOX("Seed box", InventoryID.SEED_BOX), LOOTING_BAG("Looting bag", InventoryID.LOOTING_BAG),
        HUNTSMANS_KIT("Huntsman's kit", InventoryID.HUNTSMANS_KIT), TACKLE_BOX("Tackle box", InventoryID.TACKLE_BOX),
        BOLT_POUCH("Bolt pouch"), QUIVER("Dizana's quiver"), SCROLL_BOOK("Master scroll book"),
        FISH_BARREL("Fish barrel"), LOG_BASKET("Log basket"), MEAT_POUCH("Hunter meat pouch"), FUR_POUCH("Hunter fur pouch"),
        FORESTRY_KIT("Forestry kit", InventoryID.FORESTRY_KIT),
        CARGO_1("Ship 1 cargo", InventoryID.SAILING_BOAT_1_CARGOHOLD),
        CARGO_2("Ship 2 cargo", InventoryID.SAILING_BOAT_2_CARGOHOLD),
        CARGO_3("Ship 3 cargo", InventoryID.SAILING_BOAT_3_CARGOHOLD),
        CARGO_4("Ship 4 cargo", InventoryID.SAILING_BOAT_4_CARGOHOLD),
        CARGO_5("Ship 5 cargo", InventoryID.SAILING_BOAT_5_CARGOHOLD);

        public final String label;
        public final int container;
        Source(String label) { this(label, -1); }
        Source(String label, int container) { this.label = label; this.container = container; }
    }

    Map<Integer, Map<Source, Long>> breakdown;
    Map<Source, String> shipNames;

    public String locationTooltip(int itemId) {
        if (breakdown == null || !breakdown.containsKey(itemId)) return null;
        return breakdown.get(itemId).entrySet().stream().map(e -> e.getValue() + " × " + (shipNames != null && shipNames.containsKey(e.getKey()) ? shipNames.get(e.getKey()) + " cargo" : e.getKey().label))
                .collect(Collectors.joining("<br>", "<html>", "</html>"));
    }

    Source source;
    long id;
    BankWorldType worldType;
    String dateTimeString;
    @SerializedName(value = "accountIdentifier", alternate = {"userName"}) String accountIdentifier;
    @Nullable String saveName;
    ImmutableList<BankItem> itemData;

    @VisibleForTesting
    public BankSave(
            BankWorldType worldType,
            String accountIdentifier,
            @Nullable String saveName,
            String dateTimeString,
            ImmutableList<BankItem> itemData) {
        this(worldType, accountIdentifier, saveName, dateTimeString, itemData, Source.BANK);
    }

    private BankSave(BankWorldType worldType, String accountIdentifier, String saveName,
                     String dateTimeString, ImmutableList<BankItem> itemData, Source source) {
        this(worldType, accountIdentifier, saveName, dateTimeString, itemData, source, null, null);
    }

    private BankSave(BankWorldType worldType, String accountIdentifier, String saveName, String dateTimeString,
                     ImmutableList<BankItem> itemData, Source source, Map<Integer, Map<Source, Long>> breakdown, Map<Source, String> shipNames) {
        this.shipNames = shipNames;
        this.breakdown = breakdown;
        this.source = source;
        id = ID_BASE + idIncrementer.incrementAndGet();
        this.worldType = worldType;
        this.accountIdentifier = accountIdentifier;
        this.saveName = saveName;
        this.dateTimeString = dateTimeString;
        this.itemData = itemData;
    }

    // TODO: when I create a proper data upgrader/transitioner thing, remove this and put relevant logic there
    public BankWorldType getWorldType() {
        return worldType == null ? BankWorldType.DEFAULT : worldType;
    }

    public Source getSource() {
        return source == null ? Source.BANK : source;
    }

    public static ImmutableList<BankItem> containerItems(ItemContainer container, ItemManager itemManager) {
        java.util.Map<Integer, Long> counts = new java.util.LinkedHashMap<>();
        for (net.runelite.api.Item item : container.getItems()) {
            if (isItemToClean(item.getId()) || item.getQuantity() <= 0 ||
                    itemManager.getItemComposition(item.getId()).getPlaceholderTemplateId() != -1) {
                continue;
            }
            counts.merge(itemManager.canonicalize(item.getId()), (long) item.getQuantity(), Long::sum);
        }
        ImmutableList.Builder<BankItem> items = ImmutableList.builder();
        counts.forEach((id, qty) -> items.add(new BankItem(id, qty)));
        return items.build();
    }

    public static BankSave observed(BankWorldType world, String account, Source source, ImmutableList<BankItem> items) {
        return observed(world, account, source, items, null);
    }

    static BankSave observed(BankWorldType world, String account, Source source, ImmutableList<BankItem> items, String shipName) {
        return new BankSave(world, account, null, DATE_FORMATTER.format(ZonedDateTime.now()), items, source, null,
                shipName == null ? null : Map.of(source, shipName));
    }

    boolean sameLedger(BankSave other) {
        return getWorldType() == other.getWorldType() && accountIdentifier.equalsIgnoreCase(other.accountIdentifier);
    }

    static BankSave combine(BankSave newest, java.util.List<BankSave> locations) {
        java.util.Map<Integer, Long> counts = new java.util.LinkedHashMap<>();
        Map<Integer, Map<Source, Long>> breakdown = new HashMap<>();
        Map<Source, String> names = new EnumMap<>(Source.class);
        for (BankSave location : locations) {
            if (newest.sameLedger(location)) {
                if (location.shipNames != null) names.putAll(location.shipNames);
                for (BankItem item : location.itemData) {
                    breakdown.computeIfAbsent(item.getItemId(), k -> new EnumMap<>(Source.class))
                            .merge(location.getSource(), item.getQuantity(), Long::sum);
                    counts.merge(item.getItemId(), item.getQuantity(), Long::sum);
                }
            }
        }
        ImmutableList.Builder<BankItem> items = ImmutableList.builder();
        counts.forEach((id, qty) -> items.add(new BankItem(id, qty)));
        return new BankSave(newest.getWorldType(), newest.accountIdentifier, null, newest.dateTimeString, items.build(), Source.BANK, breakdown, names);
    }

    private static boolean isItemToClean(int itemId) {
        return itemId == NULL_ITEM_ID || itemId == ItemID.BANK_FILLER;
    }

    public static BankSave snapshotFromExistingBank(String newName, BankSave existingBank) {
        Objects.requireNonNull(newName);
        return new BankSave(
                existingBank.worldType,
                existingBank.accountIdentifier,
                newName,
                existingBank.dateTimeString,
                existingBank.itemData, existingBank.getSource(), existingBank.breakdown, existingBank.shipNames);
    }

    public static BankSave cleanItemData(BankSave existingBank) {
        Objects.requireNonNull(existingBank);

        ImmutableList<BankItem> cleanItemData = existingBank.itemData.stream()
                .filter(i -> !isItemToClean(i.getItemId()))
                .collect(ImmutableList.toImmutableList());

        return new BankSave(
                existingBank.worldType,
                existingBank.accountIdentifier,
                existingBank.saveName,
                existingBank.dateTimeString,
                cleanItemData, existingBank.getSource(), existingBank.breakdown, existingBank.shipNames);
    }

    public static BankSave withNewAccountId(String newAccountId, BankSave existingBank) {
        Objects.requireNonNull(newAccountId);
        return new BankSave(
                existingBank.worldType,
                newAccountId,
                existingBank.saveName,
                existingBank.dateTimeString,
                existingBank.itemData, existingBank.getSource(), existingBank.breakdown, existingBank.shipNames);
    }

    @Override
    public String toString() {
        return MoreObjects.toStringHelper(this)
                .add("id", id)
                .add("accountIdentifier", SAFER_USERNAME.from(accountIdentifier))
                .add("dateTimeString", dateTimeString)
                .add("saveName", saveName)
                .add("itemData", itemData)
                .toString();
    }
}
