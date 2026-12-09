package com.bankmemory.data;

import lombok.Value;

@Value
public class BankItem {
    int itemId;
    long quantity;

    public int spriteQuantity() {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, quantity));
    }
}
