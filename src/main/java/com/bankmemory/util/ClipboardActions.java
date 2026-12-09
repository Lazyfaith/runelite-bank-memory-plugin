package com.bankmemory.util;

import com.bankmemory.data.BankItem;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.List;
import java.util.Objects;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;

public class ClipboardActions {
    private ClipboardActions() {}

    static String toBankMemoryTsv(List<BankItem> items, java.util.function.IntFunction<String> nameForId) {
        String newline = System.lineSeparator();
        StringBuilder text = new StringBuilder("Item id\tItem name\tItem quantity").append(newline);
        for (BankItem item : items) {
            text.append(item.getItemId()).append('\t').append(nameForId.apply(item.getItemId()))
                    .append('\t').append(item.getQuantity()).append(newline);
        }
        return text.toString();
    }

    public static void copyItemDataAsTsvToClipboardOnClientThread(ClientThread clientThread, ItemManager itemManager, List<BankItem> itemData) {
        Objects.requireNonNull(clientThread);
        Objects.requireNonNull(itemManager);
        Objects.requireNonNull(itemData);
        assert SwingUtilities.isEventDispatchThread();

        clientThread.invokeLater(() -> {
            StringSelection stringSelection = new StringSelection(toBankMemoryTsv(itemData,
                    id -> itemManager.getItemComposition(id).getName()));

            // Bad to pass in the StringSelection as the ClipboardOwner?
            // Idk, maybe! But its implementation of that interface is NOOP and that's good with me
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(stringSelection, stringSelection);
        });
    }
}
