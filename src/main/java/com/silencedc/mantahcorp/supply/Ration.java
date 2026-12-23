package com.silencedc.mantahcorp.supply;

import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** The kinds of feed. Insect eaters get meat meal, and those who filter water get fish. */
public enum Ration {
    MEAT, PLANT, FISH;

    public Item item() {
        return switch (this) {
            case MEAT -> ModItems.MEAT_FEED.get();
            case PLANT -> ModItems.PLANT_FEED.get();
            case FISH -> ModItems.FISH_FEED.get();
        };
    }

    public static Optional<Ration> of(ItemStack stack) {
        for (Ration ration : values()) {
            if (stack.is(ration.item())) {
                return Optional.of(ration);
            }
        }
        return Optional.empty();
    }

    /** Portions in a full meal for a dinosaur this wide. */
    public static int portions(double width, double use) {
        int size = width < 1.2 ? 1 : width < 2.5 ? 2 : 4;
        return Math.max(1, (int) Math.round(size * use));
    }
}
