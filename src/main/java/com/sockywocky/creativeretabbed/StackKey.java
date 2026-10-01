package com.sockywocky.creativeretabbed;

import net.minecraft.world.item.ItemStack;

public final class StackKey {
    // State
    private final ItemStack stack;
    private final int hash;

    // Construction
    private StackKey(ItemStack stack) {
        this.stack = stack;
        this.hash = ItemStack.hashItemAndComponents(stack);
    }

    public static StackKey of(ItemStack stack) {
        return new StackKey(stack);
    }

    // Equality
    @Override
    public boolean equals(Object other) {
        return other instanceof StackKey key && hash == key.hash && ItemStack.isSameItemSameComponents(stack, key.stack);
    }

    @Override
    public int hashCode() {
        return hash;
    }
}
