package com.bankmemory.data;

import static org.junit.Assert.assertEquals;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class ExtraStorageStoreTest {
    @Test
    public void countsSurviveEncodingAndDecoding() {
        Map<Integer, Integer> counts = new HashMap<>();
        counts.put(5295, 340);
        counts.put(139, 14);

        assertEquals(counts, ExtraStorageStore.decode(ExtraStorageStore.encode(counts)));
    }

    @Test
    public void nothingSavedDecodesToNoCounts() {
        assertEquals(0, ExtraStorageStore.decode(null).size());
        assertEquals(0, ExtraStorageStore.decode("").size());
    }
}
