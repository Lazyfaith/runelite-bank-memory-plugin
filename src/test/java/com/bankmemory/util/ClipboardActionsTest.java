package com.bankmemory.util;

import com.bankmemory.data.BankItem;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ClipboardActionsTest {
    @Test public void matchesBankMemoryClipboardText() {
        var names = Map.of(30519, "Echo ahrim's hood 100", 995, "Coins", 5076, "Bird's egg", 5077, "Bird's egg");
        var items = List.of(new BankItem(30519, 1), new BankItem(995, 35095860), new BankItem(5077, 12), new BankItem(5076, 6));
        String expected = String.join(System.lineSeparator(), "Item id\tItem name\tItem quantity",
                "30519\tEcho ahrim's hood 100\t1", "995\tCoins\t35095860", "5077\tBird's egg\t12", "5076\tBird's egg\t6", "");
        assertEquals(expected, ClipboardActions.toBankMemoryTsv(items, names::get));
        assertEquals("Item id\tItem name\tItem quantity" + System.lineSeparator(), ClipboardActions.toBankMemoryTsv(List.of(), names::get));
    }
}
