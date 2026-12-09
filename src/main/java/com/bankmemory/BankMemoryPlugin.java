package com.bankmemory;

import com.bankmemory.bankview.BankViewPanel;
import com.bankmemory.data.AccountIdentifier;
import com.bankmemory.data.BankItem;
import com.bankmemory.data.BankSave.Source;
import com.bankmemory.data.BankSave;
import com.bankmemory.data.BankWorldType;
import com.bankmemory.data.PluginDataStore;
import com.bankmemory.util.Constants;
import com.google.common.collect.ImmutableList;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@PluginDescriptor(
        name = Constants.BANK_MEMORY,
        description = "A searchable record of what's in your bank"
)
public class BankMemoryPlugin extends Plugin {
    private static final String ICON = "bank_memory_icon.png";

    public static final String CONFIG_GROUP = "bankmemory";

    @Inject private ClientToolbar clientToolbar;
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ItemManager itemManager;
    @Inject private PluginDataStore dataStore;

    @Inject private BankMemoryItemOverlay itemOverlay;

    @Inject private OverlayManager overlayManager;

    private CurrentBankPanelController currentBankPanelController;
    private SavedBanksPanelController savedBanksPanelController;
    private BankDiffPanelController diffPanelController;
    private NavigationButton navButton;
    private boolean displayNameRegistered = false;
    private boolean readPotions;
    private boolean readContainers;
    private Source checkingStorage;
    private int checkTicks;
    private Map<Integer, Integer> beforeBasketFill;
    private int fillExpires;
    private boolean basketEmptied;
    private ImmutableList<BankItem> chatReport;
    private boolean readShipNames;
    private static final int[] BOAT_TYPES = {VarbitID.SAILING_BOAT_1_TYPE, VarbitID.SAILING_BOAT_2_TYPE, VarbitID.SAILING_BOAT_3_TYPE, VarbitID.SAILING_BOAT_4_TYPE, VarbitID.SAILING_BOAT_5_TYPE};
    // The game's sailing_boat_get_name procedure handles custom names and fixed-name vessels.
    private static final int SAILING_BOAT_GET_NAME = 9086;
    private final BagChecks checks = new BagChecks();
    private final Map<Source, ImmutableList<BankItem>> cargoUpdates = new EnumMap<>(Source.class);
    private static final int[] RUNE_TYPES = {VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_TYPE_2, VarbitID.RUNE_POUCH_TYPE_3, VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_TYPE_6};
    private static final int[] RUNE_COUNTS = {VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_QUANTITY_2, VarbitID.RUNE_POUCH_QUANTITY_3, VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_QUANTITY_6};

    @Provides
    BankMemoryConfig provideConfig(ConfigManager configManager) {
        return configManager.getConfig(BankMemoryConfig.class);
    }

    @Override
    protected void startUp() throws Exception {
        assert SwingUtilities.isEventDispatchThread();

        // Doing it here ensures it's created on the EDT + the instance is created after the client is all set up
        // (The latter is important because otherwise lots of L&F values won't be set right and it'll look weird)
        BankMemoryPluginPanel pluginPanel = injector.getInstance(BankMemoryPluginPanel.class);

        BufferedImage icon = ImageUtil.loadImageResource(getClass(), ICON);
        navButton = NavigationButton.builder()
                .tooltip(Constants.BANK_MEMORY)
                .icon(icon)
                .priority(7)
                .panel(pluginPanel)
                .build();

        clientToolbar.addNavigation(navButton);

        currentBankPanelController = injector.getInstance(CurrentBankPanelController.class);
        BankViewPanel currentBankView = pluginPanel.getCurrentBankViewPanel();
        clientThread.invokeLater(() -> currentBankPanelController.startUp(currentBankView));

        savedBanksPanelController = injector.getInstance(SavedBanksPanelController.class);
        savedBanksPanelController.startUp(pluginPanel.getSavedBanksTopPanel());
        diffPanelController = injector.getInstance(BankDiffPanelController.class);
        diffPanelController.startUp(pluginPanel.getSavedBanksTopPanel().getDiffPanel());

        overlayManager.add(itemOverlay);
    }

    @Override
    protected void shutDown() {
        clientToolbar.removeNavigation(navButton);
        savedBanksPanelController.shutDown();
        diffPanelController.shutDown();
        currentBankPanelController = null;
        savedBanksPanelController = null;
        diffPanelController = null;
        resetCaptureState();
        overlayManager.remove(itemOverlay);
    }

    private void resetCaptureState() {
        displayNameRegistered = false;
        chatReport = null;
        readShipNames = false;
        readPotions = false;
        readContainers = false;
        checkingStorage = null;
        beforeBasketFill = null;
        basketEmptied = false;
        checks.reset();
        cargoUpdates.clear();
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged gameStateChanged) {
        currentBankPanelController.onGameStateChanged(gameStateChanged);
        if (gameStateChanged.getGameState() != GameState.LOGGED_IN) {
            resetCaptureState();
        }
    }

    @Subscribe
    public void onGameTick(GameTick event) {
        if (!displayNameRegistered) {
            String accountIdentifier = AccountIdentifier.fromAccountHash(client.getAccountHash());
            Player player = client.getLocalPlayer();
            String charName = player == null ? null : player.getName();
            if (accountIdentifier != null && charName != null) {
                displayNameRegistered = true;
                readContainers = true;
                dataStore.registerDisplayNameForAccountId(accountIdentifier, charName);
            }
        }

        if (beforeBasketFill != null && client.getTickCount() > fillExpires) beforeBasketFill = null;
        if ((!basketEmptied && !readContainers && !readPotions && !readShipNames && checkingStorage == null && !checks.pending()) || client.getGameState() != GameState.LOGGED_IN) {
            return;
        }
        String account = AccountIdentifier.fromAccountHash(client.getAccountHash());
        if (account == null) {
            return;
        }
        Map<Source, ImmutableList<BankItem>> updates = new EnumMap<>(Source.class);
        for (Source source : Source.values()) {
            if (source.container >= 0 && !isCargo(source)) capture(updates, source, source.container);
        }
        Map<Source, String> names = new EnumMap<>(Source.class);
        if (readShipNames || !cargoUpdates.isEmpty()) {
            for (Source source : Source.values()) {
                if (!isCargo(source)) continue;
                int slot = source.container - InventoryID.SAILING_BOAT_1_CARGOHOLD;
                if (client.getVarbitValue(BOAT_TYPES[slot]) == 0) continue;
                client.runScript(SAILING_BOAT_GET_NAME, slot + 1);
                if (client.getObjectStackSize() > 0 && client.getObjectStack()[0] instanceof String) {
                    String name = Text.removeTags((String) client.getObjectStack()[0]).trim();
                    if (!name.isEmpty()) names.put(source, name);
                }
            }
            readShipNames = false;
        }
        updates.putAll(cargoUpdates);
        cargoUpdates.clear();
        ImmutableList.Builder<BankItem> runes = ImmutableList.builder();
        for (int slot = 0; slot < RUNE_TYPES.length; slot++) {
            int type = client.getVarbitValue(RUNE_TYPES[slot]);
            int qty = client.getVarbitValue(RUNE_COUNTS[slot]);
            if (type > 0 && qty > 0) {
                int rune = client.getEnum(EnumID.RUNEPOUCH_RUNE).getIntValue(type);
                if (rune > 0) runes.add(new BankItem(rune, qty));
            }
        }
        updates.put(Source.RUNE_POUCH, runes.build());
        PortableStorage.capture(client, updates);
        if (checkingStorage != null) {
            var widget = client.getWidget(net.runelite.api.gameval.InterfaceID.Objectbox.TEXT);
            if (chatReport != null || (widget != null && !widget.isHidden())) {
                var items = chatReport != null ? chatReport : parseReport(widget.getText());
                chatReport = null;
                if (items != null) {
                    updates.put(checkingStorage, items);
                    checkingStorage = null;
                }
            }
            if (--checkTicks <= 0) checkingStorage = null;
        }
        if (basketEmptied) {
            updates.put(Source.LOG_BASKET, ImmutableList.of());
            basketEmptied = false;
            beforeBasketFill = null;
        } else if (updates.containsKey(Source.LOG_BASKET)) {
            beforeBasketFill = null; // An actual contents report wins over a transfer estimate.
        } else if (beforeBasketFill != null && readContainers) {
            var inv = client.getItemContainer(InventoryID.INV);
            if (inv != null) {
                var stored = dataStore.getLocation(BankWorldType.forWorld(client.getWorldType()), account, Source.LOG_BASKET)
                        .map(BankSave::getItemData).orElse(ImmutableList.of());
                var filled = BasketFill.apply(stored, beforeBasketFill, BasketFill.logs(inv));
                if (filled != null) {
                    updates.put(Source.LOG_BASKET, filled);
                    beforeBasketFill = null;
                }
            }
        }
        checks.drain(updates);
        if (readPotions) {
            updates.put(Source.POTIONS, potionItems());
        }
        readContainers = readPotions = false;
        dataStore.updateLocations(BankWorldType.forWorld(client.getWorldType()), account, updates, names);
    }

    @Subscribe
    public void onWidgetLoaded(net.runelite.api.events.WidgetLoaded event) {
        switch (event.getGroupId()) {
            case net.runelite.api.gameval.InterfaceID.OBJECTBOX:
                clientThread.invokeLater(() -> {
                    var icon = client.getWidget(net.runelite.api.gameval.InterfaceID.Objectbox.ITEM);
                    if (icon != null && PortableStorage.checkSource(icon.getItemId()) == Source.LOG_BASKET) {
                        checkingStorage = Source.LOG_BASKET;
                        chatReport = null;
                        checkTicks = 5;
                    }
                });
                break;
            case net.runelite.api.gameval.InterfaceID.SAILING_BOAT_SELECTION:
            case net.runelite.api.gameval.InterfaceID.SAILING_BOAT_CARGOHOLD:
            case net.runelite.api.gameval.InterfaceID.SAILING_SIDEPANEL:
                readShipNames = true;
        }
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event) {
        int id = event.getContainerId();
        for (Source source : Source.values()) {
            if (source.container == id) {
                readContainers = true;
                if (isCargo(source)) cargoUpdates.put(source, BankSave.containerItems(event.getItemContainer(), itemManager));
            }
            if ((id & 0x8000) != 0 && source.container == (id & 0x7fff)
                    && isCargo(source)
                    && client.getVarbitValue(VarbitID.SAILING_PLAYER_IS_ON_PLAYER_BOAT) == 1
                    && client.getVarbitValue(VarbitID.SAILING_BOAT_SPAWNED) == source.container - InventoryID.SAILING_BOAT_1_CARGOHOLD + 1) {
                cargoUpdates.put(source, BankSave.containerItems(event.getItemContainer(), itemManager));
                readContainers = true;
            }
        }
    }

    @Subscribe
    public void onVarbitChanged(VarbitChanged event) {
        int id = event.getVarbitId();
        if (PortableStorage.changed(id, event.getVarpId())) readContainers = true;
        for (int slot = 0; slot < RUNE_TYPES.length; slot++) {
            if (id == RUNE_TYPES[slot] || id == RUNE_COUNTS[slot]) readContainers = true;
        }
    }

    @Subscribe
    public void onMenuOptionClicked(net.runelite.api.events.MenuOptionClicked event) {
        Source source = PortableStorage.checkSource(event.getItemId());
        if (source == null && event.getWidget() != null) source = PortableStorage.checkSource(event.getWidget().getItemId());
        String option = Text.removeTags(event.getMenuOption());
        boolean fill = source == Source.LOG_BASKET && ("Fill".equalsIgnoreCase(option) || "Log basket".equalsIgnoreCase(option));
        if (event.getMenuAction() == net.runelite.api.MenuAction.WIDGET_TARGET_ON_WIDGET) {
            var selected = client.getSelectedWidget();
            int target = event.getWidget() == null ? event.getItemId() : event.getWidget().getItemId();
            fill = (source == Source.LOG_BASKET && (selected == null || BasketFill.LOGS.contains(selected.getItemId())))
                    || (selected != null && PortableStorage.checkSource(selected.getItemId()) == Source.LOG_BASKET && BasketFill.LOGS.contains(target));
        }
        beforeBasketFill = null;
        if (fill) {
            var inv = client.getItemContainer(InventoryID.INV);
            if (inv != null) beforeBasketFill = BasketFill.logs(inv);
            fillExpires = client.getTickCount() + 2;
        }
        if (PortableStorage.opensReport(option, source)) {
            chatReport = null;
            checkingStorage = source;
            checkTicks = 5;
        }
    }

    @Subscribe
    public void onChatMessage(ChatMessage event) {
        if (event.getType() == ChatMessageType.GAMEMESSAGE || event.getType() == ChatMessageType.SPAM) {
            String message = Text.removeTags(event.getMessage());
            if (message.equals("You empty your basket into the bank.") || message.equals("You empty your basket.")) basketEmptied = true;
            checks.accept(message, itemManager);
            if (checkingStorage != null && chatReport == null) chatReport = parseReport(message);
        }
    }

    private ImmutableList<BankItem> parseReport(String message) {
        return PortableStorage.report(message, checkingStorage, name -> itemManager.search(name).stream()
                .filter(item -> name.equalsIgnoreCase(item.getName())).mapToInt(item -> item.getId()).findFirst().orElse(-1));
    }

    private static boolean isCargo(Source source) {
        return source.container >= InventoryID.SAILING_BOAT_1_CARGOHOLD && source.container <= InventoryID.SAILING_BOAT_5_CARGOHOLD;
    }

    private void capture(Map<Source, ImmutableList<BankItem>> updates, Source source, int id) {
        ItemContainer container = client.getItemContainer(id);
        if (container != null) {
            updates.put(source, BankSave.containerItems(container, itemManager));
        }
    }

    @Subscribe
    public void onScriptPostFired(ScriptPostFired event) {
        if (event.getScriptId() == ScriptID.POTIONSTORE_BUILD || event.getScriptId() == ScriptID.POTIONSTORE_DOSE_CHANGE) {
            // RuneLite scripts cannot run inside another script callback.
            readPotions = true;
        }
    }

    private ImmutableList<BankItem> potionItems() {
        ImmutableList.Builder<BankItem> items = ImmutableList.builder();
        for (int group : new int[]{EnumID.POTIONSTORE_POTIONS, EnumID.POTIONSTORE_UNFINISHED_POTIONS}) {
            for (int potion : client.getEnum(group).getIntVals()) {
                int item = client.getEnum(potion).getIntValue(1);
                client.runScript(ScriptID.POTIONSTORE_DOSES, potion);
                int doses = client.getIntStack()[0];
                if (item > 0 && doses > 0) {
                    items.add(new BankItem(item, doses));
                }
            }
        }
        int vials = client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS);
        if (vials > 0) {
            items.add(new BankItem(ItemID.VIAL_EMPTY, vials));
        }
        return items.build();
    }
}
