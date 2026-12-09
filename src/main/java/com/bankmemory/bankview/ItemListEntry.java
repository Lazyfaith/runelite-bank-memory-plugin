package com.bankmemory.bankview;

import lombok.Value;
import net.runelite.client.util.AsyncBufferedImage;

@Value
@lombok.AllArgsConstructor
public class ItemListEntry {
    String tooltip;
    public ItemListEntry(String name, long qty, AsyncBufferedImage image, long ge, long ha) {
        this(null, name, qty, image, ge, ha);
    }
    String itemName;
    long quantity;
    AsyncBufferedImage image;
    long geValue;
    long haValue;
}
