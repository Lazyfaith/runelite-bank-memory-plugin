package com.bankmemory.data;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;
import com.google.common.collect.ImmutableList;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

@Slf4j
@Singleton
public class PluginDataStore {

    private final Object dataLock = new Object();
    private final Map<String, String> nameMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final List<BankSave> currentBankList;
    private final List<BankSave> ledgers = new ArrayList<>();
    private final List<BankSave> snapshotBanksList;
    private final ConfigReaderWriter configReaderWriter;
    private final List<DataStoreUpdateListener> listeners = new ArrayList<>();

    @Inject
    @VisibleForTesting
    PluginDataStore(ConfigReaderWriter configReaderWriter) {
        this.configReaderWriter = configReaderWriter;
        currentBankList = this.configReaderWriter.readCurrentBanks();
        rebuildLedgers();
        snapshotBanksList = this.configReaderWriter.readBankSnapshots();
        nameMap.putAll(this.configReaderWriter.readNameMap());
    }

    public void registerDisplayNameForAccountId(String accountIdentifier, String displayName) {
        List<DataStoreUpdateListener> listenersCopy;
        boolean nameMapChanged;
        boolean savesChanged = false;
        synchronized (dataLock) {
            listenersCopy = new ArrayList<>(listeners);
            Set<Map.Entry<String, String>> oldNameMapEntries = nameMap.entrySet();

            // Registering new display name for account ID
            String oldValue = nameMap.put(accountIdentifier, displayName);
            nameMapChanged = !Objects.equals(oldValue, displayName);
            if (nameMapChanged) {
                configReaderWriter.writeNameMap(nameMap);
            }

            // Claim existing bank saves for new style account ID if necessary
            if (nameMapChanged) {
                Optional<String> oldStyleIdRegisteredForDisplayName = oldNameMapEntries.stream()
                        .filter(e -> !e.getKey().startsWith(AccountIdentifier.ACCOUNT_HASH_ID_PREFIX))
                        .filter(e -> e.getValue().equals(displayName))
                        .findFirst()
                        .map(Map.Entry::getKey);
                if (oldStyleIdRegisteredForDisplayName.isPresent()) {
                    savesChanged = this.claimExistingSavesForNewAccountId(oldStyleIdRegisteredForDisplayName.get(), accountIdentifier);
                }
            }
        }
        if (nameMapChanged) {
            listenersCopy.forEach(DataStoreUpdateListener::displayNameMapUpdated);
        }
        if (savesChanged) {
            listenersCopy.forEach(DataStoreUpdateListener::currentBanksListChanged);
            listenersCopy.forEach(DataStoreUpdateListener::snapshotBanksListChanged);
        }
    }

    private boolean claimExistingSavesForNewAccountId(String oldAccountId, String newAccountId) {
        boolean currentBankSavesChanged = false;
        boolean snapshotBankSavesChanged = false;

        synchronized (dataLock) {
            for (int i = 0; i < this.currentBankList.size(); i++) {
                BankSave existingSave = this.currentBankList.get(i);
                if (existingSave.getAccountIdentifier().equals(oldAccountId)) {
                    BankSave reclaimedSave = BankSave.withNewAccountId(newAccountId, existingSave);
                    this.currentBankList.set(i, reclaimedSave);
                    currentBankSavesChanged = true;
                }
            }
            for (int i = 0; i < this.snapshotBanksList.size(); i++) {
                BankSave existingSave = this.snapshotBanksList.get(i);
                if (existingSave.getAccountIdentifier().equals(oldAccountId)) {
                    BankSave reclaimedSave = BankSave.withNewAccountId(newAccountId, existingSave);
                    this.snapshotBanksList.set(i, reclaimedSave);
                    snapshotBankSavesChanged = true;
                }
            }

            if (currentBankSavesChanged) {
                rebuildLedgers();
                this.configReaderWriter.writeCurrentBanks(this.currentBankList);
            }
            if (snapshotBankSavesChanged) {
                this.configReaderWriter.writeBankSnapshots(this.snapshotBanksList);
            }
        }

        return currentBankSavesChanged || snapshotBankSavesChanged;
    }

    public DisplayNameMapper getDisplayNameMapper() {
        synchronized (dataLock) {
            return new DisplayNameMapper(nameMap);
        }
    }

    public void addListener(DataStoreUpdateListener listener) {
        synchronized (dataLock) {
            listeners.add(listener);
        }
    }

    public void removeListener(DataStoreUpdateListener listener) {
        synchronized (dataLock) {
            listeners.remove(listener);
        }
    }

    public Optional<BankSave> getDataForCurrentBank(BankWorldType worldType, String accountIdentifier) {
        return getLocation(worldType, accountIdentifier, BankSave.Source.BANK);
    }

    public Optional<BankSave> getLocation(BankWorldType worldType, String accountIdentifier, BankSave.Source source) {
        if (Strings.isNullOrEmpty(accountIdentifier)) {
            return Optional.empty();
        }
        synchronized (dataLock) {
            return currentBankList.stream()
                    .filter(s -> s.getSource() == source && s.getWorldType() == worldType && s.getAccountIdentifier().equalsIgnoreCase(accountIdentifier))
                    .findAny();
        }
    }

    private void rebuildLedgers() {
        ledgers.clear();
        for (BankSave save : currentBankList) {
            if (ledgers.stream().noneMatch(save::sameLedger)) {
                ledgers.add(BankSave.combine(save, currentBankList));
            }
        }
    }

    public Optional<BankSave> getCurrentLedger(BankWorldType world, String account) {
        synchronized (dataLock) {
            return ledgers.stream().filter(s -> s.getWorldType() == world && s.getAccountIdentifier().equalsIgnoreCase(account)).findFirst();
        }
    }

    public List<BankSave> getCurrentBanksList() {
        synchronized (dataLock) {
            return new ArrayList<>(ledgers);
        }
    }

    public List<BankSave> getSnapshotBanksList() {
        synchronized (dataLock) {
            return new ArrayList<>(snapshotBanksList);
        }
    }

    public Optional<BankSave> getBankSaveWithId(long id) {
        synchronized (dataLock) {
            return Stream.concat(ledgers.stream(), snapshotBanksList.stream())
                    .filter(s -> s.getId() == id)
                    .findFirst();
        }
    }

    public void updateLocations(BankWorldType world, String account, Map<BankSave.Source, ImmutableList<BankItem>> updates) {
        updateLocations(world, account, updates, Map.of());
    }

    public void updateLocations(BankWorldType world, String account, Map<BankSave.Source, ImmutableList<BankItem>> updates,
                                Map<BankSave.Source, String> shipNames) {
        List<DataStoreUpdateListener> listenersCopy;
        synchronized (dataLock) {
            BankSave newest = null;
            var sources = java.util.EnumSet.noneOf(BankSave.Source.class);
            sources.addAll(updates.keySet());
            sources.addAll(shipNames.keySet());
            for (var source : sources) {
                var previous = currentBankList.stream().filter(s -> s.getSource() == source
                        && s.getWorldType() == world && s.getAccountIdentifier().equalsIgnoreCase(account)).findFirst();
                var items = updates.get(source);
                if (items == null && previous.isEmpty()) continue;
                if (items == null) items = previous.get().getItemData();
                String oldName = previous.map(BankSave::getShipNames).map(names -> names.get(source)).orElse(null);
                String name = shipNames.getOrDefault(source, oldName);
                if (previous.isPresent() && previous.get().getItemData().equals(items) && Objects.equals(oldName, name)) {
                    continue;
                }
                previous.ifPresent(currentBankList::remove);
                newest = BankSave.observed(world, account, source, items, name);
                currentBankList.add(0, newest);
            }
            if (newest == null) {
                return;
            }
            ledgers.removeIf(newest::sameLedger);
            ledgers.add(0, BankSave.combine(newest, currentBankList));
            configReaderWriter.writeCurrentBanks(currentBankList);
            listenersCopy = new ArrayList<>(listeners);
        }
        listenersCopy.forEach(DataStoreUpdateListener::currentBanksListChanged);
    }

    public void saveAsSnapshotBank(String newName, BankSave existingSave) {
        List<DataStoreUpdateListener> listenersCopy;
        synchronized (dataLock) {
            listenersCopy = new ArrayList<>(listeners);
            snapshotBanksList.add(0, BankSave.snapshotFromExistingBank(newName, existingSave));
            configReaderWriter.writeBankSnapshots(snapshotBanksList);
        }
        listenersCopy.forEach(DataStoreUpdateListener::snapshotBanksListChanged);
    }

    public void deleteBankSaveWithId(long saveId) {
        List<DataStoreUpdateListener> listenersCopy;
        boolean currentBanksChanged = false;
        boolean snapshotBanksChanged = false;
        synchronized (dataLock) {
            listenersCopy = new ArrayList<>(listeners);

            Optional<BankSave> ledger = ledgers.stream().filter(s -> s.getId() == saveId).findFirst();
            if (ledger.isPresent()) {
                currentBankList.removeIf(ledger.get()::sameLedger);
                ledgers.remove(ledger.get());
                configReaderWriter.writeCurrentBanks(currentBankList);
                currentBanksChanged = true;
            }
            if (PluginDataStore.removeBankSaveWithIdFromList(saveId, snapshotBanksList)) {
                configReaderWriter.writeBankSnapshots(snapshotBanksList);
                snapshotBanksChanged = true;
            }
        }
        if (currentBanksChanged) {
            listenersCopy.forEach(DataStoreUpdateListener::currentBanksListChanged);
        } else if (snapshotBanksChanged) {
            listenersCopy.forEach(DataStoreUpdateListener::snapshotBanksListChanged);
        } else {
            log.error("Tried deleting missing bank save: {}", saveId);
        }
    }

    private static boolean removeBankSaveWithIdFromList(long id, List<BankSave> saveList) {
        Optional<BankSave> save = saveList.stream()
                .filter(s -> s.getId() == id)
                .findFirst();
        if (save.isPresent()) {
            saveList.remove(save.get());
            return true;
        }
        return false;
    }
}
