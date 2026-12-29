package com.bankmemory;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.EnumComposition;
import org.junit.Test;

public class PotionStorageReaderTest {
    private static EnumComposition potion(int... itemIdsByDose) {
        EnumComposition potionEnum = mock(EnumComposition.class);
        int[] keys = new int[itemIdsByDose.length];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = i + 1;
            when(potionEnum.getIntValue(i + 1)).thenReturn(itemIdsByDose[i]);
        }
        when(potionEnum.getKeys()).thenReturn(keys);
        return potionEnum;
    }

    @Test
    public void countsDosesAsFourDosePotionsForEveryDoseSize() {
        Map<Integer, Integer> counts = new HashMap<>();

        PotionStorageReader.addPotion(counts, potion(101, 102, 103, 104), 57);

        assertEquals(4, counts.size());
        for (int itemId = 101; itemId <= 104; itemId++) {
            assertEquals(Integer.valueOf(14), counts.get(itemId));
        }
    }

    @Test
    public void usesLargestSizeWhenThereIsNoFourDose() {
        Map<Integer, Integer> counts = new HashMap<>();

        PotionStorageReader.addPotion(counts, potion(201, 202), 7);

        assertEquals(Integer.valueOf(3), counts.get(201));
        assertEquals(Integer.valueOf(3), counts.get(202));
    }

    @Test
    public void addsNothingForAnEmptyPotion() {
        Map<Integer, Integer> counts = new HashMap<>();

        PotionStorageReader.addPotion(counts, potion(101, 102, 103, 104), 0);

        assertEquals(0, counts.size());
    }
}
