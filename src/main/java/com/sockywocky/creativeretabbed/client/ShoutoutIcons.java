package com.sockywocky.creativeretabbed.client;

import java.util.Locale;

import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.ReTabbed;

public enum ShoutoutIcons {
    // Icons
    PAINT,
    YOUTUBE,
    GITHUB,
    DISCORD,
    TWITCH,
    HEART,
    STAR,
    CODE,
    BUG,
    CROWN;

    // Constants
    public static final int SIZE = 12;

    // State
    private final ResourceLocation texture;

    // Construction
    ShoutoutIcons() {
        this.texture = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                "textures/gui/shoutout/" + name().toLowerCase(Locale.ROOT) + ".png");
    }

    // Accessors
    public ResourceLocation texture() {
        return texture;
    }

    // Lookup
    public static ShoutoutIcons fromName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return valueOf(name.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
