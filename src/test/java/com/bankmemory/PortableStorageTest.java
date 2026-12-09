package com.bankmemory;

import com.bankmemory.data.BankItem;
import com.bankmemory.data.BankSave.Source;
import com.google.common.collect.ImmutableList;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

public class PortableStorageTest {
    @Test public void combinedBasketOpensLogReportFromSubmenu() {
        for (int id : new int[]{ItemID.FORESTRY_BASKET_OPEN, ItemID.FORESTRY_BASKET_CLOSED}) {
            Source source = PortableStorage.checkSource(id);
            assertEquals(Source.LOG_BASKET, source);
            assertTrue(PortableStorage.opensReport("Empty basket", source));
            assertFalse(PortableStorage.opensReport("Fill", source));
        }
    }

    @Test public void sharedBarrelUsesItemizedCheckOnly() {
        assertEquals(Source.FISH_BARREL, PortableStorage.checkSource(ItemID.FISH_SACK_BARREL_OPEN));
        assertEquals(ImmutableList.of(new BankItem(1521, 2)), PortableStorage.report(
                "The basket contains:<br>2 x Oak logs", Source.LOG_BASKET, name -> name.equals("Oak logs") ? 1521 : -1));
        assertNull(PortableStorage.report("Your pouch contains 10 meats.", Source.MEAT_POUCH, name -> -1));
        assertNull(PortableStorage.report("The barrel contains: 3 x Unknown", Source.FISH_BARREL, name -> -1));
        assertEquals(ImmutableList.of(), PortableStorage.report("The barrel is empty.", Source.FISH_BARREL, name -> -1));
    }
}
