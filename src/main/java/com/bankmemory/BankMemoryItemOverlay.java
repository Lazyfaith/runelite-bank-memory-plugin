package com.bankmemory;

import java.awt.Dimension;
import java.awt.Graphics2D;

import com.bankmemory.data.AccountIdentifier;
import com.bankmemory.data.BankItem;
import com.bankmemory.data.BankSave;
import com.bankmemory.data.BankWorldType;
import com.bankmemory.data.ExtraStorageStore;
import com.bankmemory.data.PluginDataStore;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuEntry;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

import javax.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class BankMemoryItemOverlay extends Overlay {
    private final Client client;
    private final ItemManager itemManager;
    private final BankMemoryConfig config;
    private final TooltipManager tooltipManager;
    private final PluginDataStore dataStore;
    private final ExtraStorageStore extraStorage;

    @Inject
    BankMemoryItemOverlay(Client client, ItemManager itemManager, BankMemoryConfig config, TooltipManager tooltipManager, PluginDataStore dataStore,
                          ExtraStorageStore extraStorage) {
        setPosition(OverlayPosition.TOOLTIP);
        setPriority(0f);
        this.client = client;
        this.itemManager = itemManager;
        this.config = config;
        this.tooltipManager = tooltipManager;
        this.dataStore = dataStore;
        this.extraStorage = extraStorage;
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showTooltips()) {
            return null;
        }

        MenuEntry[] menuEntries = client.getMenu().getMenuEntries();

        if (menuEntries.length < 1) {
            return null;
        }

        MenuEntry menuEntry = menuEntries[menuEntries.length - 1];
        int widgetId = menuEntry.getParam1();

        if (widgetId != InterfaceID.Inventory.ITEMS) {
            return null;
        }

        int index = menuEntry.getParam0();


        ItemContainer inventory = client.getItemContainer(InventoryID.INV);
        Item item = inventory.getItem(index);
        if (item == null) {
            return null;
        }

        BankWorldType worldType = BankWorldType.forWorld(client.getWorldType());
        String accountIdentifier = AccountIdentifier.fromAccountHash(client.getAccountHash());
        Optional<BankSave> existingSave = dataStore.getDataForCurrentBank(worldType, accountIdentifier);

        int itemCanonId = itemManager.canonicalize(item.getId());
        Integer bankQuantity = null;
        if (existingSave.isPresent()) {
            for (BankItem bankItem : existingSave.get().getItemData()) {
                if (bankItem.getItemId() == itemCanonId) {
                    bankQuantity = bankItem.getQuantity();
                    break;
                }
            }
        }

        List<String> lines = new ArrayList<>();

        // Potion storage is part of the bank, so it counts towards the same line
        int potionQuantity = extraStorage.getPotionStorageCount(itemCanonId);
        if (bankQuantity != null || potionQuantity > 0) {
            lines.add("Banked: " + ((bankQuantity == null ? 0 : bankQuantity) + potionQuantity));
        }

        int seedVaultQuantity = extraStorage.getSeedVaultCount(itemCanonId);
        if (seedVaultQuantity > 0) {
            lines.add("Seed vault: " + seedVaultQuantity);
        }

        if (!lines.isEmpty()) {
            tooltipManager.add(new Tooltip(String.join("</br>", lines)));
        }
        return null;
    }
}
