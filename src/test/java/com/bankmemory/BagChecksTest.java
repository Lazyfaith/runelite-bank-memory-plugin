package com.bankmemory;

import com.bankmemory.data.BankItem;
import com.bankmemory.data.BankSave.Source;
import com.google.common.collect.ImmutableList;
import java.util.EnumMap;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

public class BagChecksTest {
    @Test public void partialGemReportDoesNotOverwritePreviousCheck() {
        BagChecks checks = new BagChecks();
        EnumMap<Source, ImmutableList<BankItem>> updates = new EnumMap<>(Source.class);
        String first = "Sapphires: 10 / Emeralds: 0 / Rubies: 0";
        checks.accept(first, null);
        checks.drain(updates);
        assertFalse(updates.containsKey(Source.GEM_BAG));
        checks.accept(first, null);
        checks.accept("Diamonds: 0 / Dragonstones: 3", null);
        checks.drain(updates);
        assertEquals(ImmutableList.of(new BankItem(ItemID.UNCUT_SAPPHIRE, 10), new BankItem(ItemID.UNCUT_DRAGONSTONE, 3)), updates.get(Source.GEM_BAG));
    }
}
