package com.bankmemory;

import com.bankmemory.data.BankItem;
import com.google.common.collect.ImmutableList;
import java.util.Map;
import net.runelite.api.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

public class BasketFillTest {
    @Test public void partialFillMovesOnlyMissingLogsAndPreservesEarlierContents() {
        var stored = ImmutableList.of(new BankItem(ItemID.OAK_LOGS, 8));
        var before = Map.of(ItemID.OAK_LOGS, 5, ItemID.YEW_LOGS, 3);
        assertNull(BasketFill.apply(stored, before, before));
        assertEquals(ImmutableList.of(new BankItem(ItemID.OAK_LOGS, 10), new BankItem(ItemID.YEW_LOGS, 3)),
                BasketFill.apply(stored, before, Map.of(ItemID.OAK_LOGS, 3)));
    }
}
