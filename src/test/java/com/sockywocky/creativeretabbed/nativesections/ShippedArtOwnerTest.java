package com.sockywocky.creativeretabbed.nativesections;

import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShippedArtOwnerTest {
    private static final Predicate<String> LOADED =
            Set.of("simulated", "aeronautics", "offroad", "create", "minecraft")::contains;

    @Test void bannerFolderKeyedByModIdGoesToThatMod() {
        assertEquals("aeronautics", ShippedArtOwner.ownerOf("simulated", "textures/gui/banner/aeronautics.png", LOADED));
        assertEquals("offroad", ShippedArtOwner.ownerOf("simulated", "textures/gui/banner/offroad.png", LOADED));
        assertEquals("simulated", ShippedArtOwner.ownerOf("simulated", "textures/gui/banner/simulated_.png", LOADED));
    }

    @Test void unknownOrSharedNamesStayWithTheShippingMod() {
        assertEquals("simulated", ShippedArtOwner.ownerOf("simulated", "textures/gui/banner/high_seas.png", LOADED));
        assertEquals("simulated", ShippedArtOwner.ownerOf("simulated", "textures/gui/banner/minecraft.png", LOADED));
    }

    @Test void ownBannersOutsideABannerFolderAreNeverRehomed() {
        assertEquals("simulated", ShippedArtOwner.ownerOf("simulated", "textures/gui/sprites/banner.png", LOADED));
        assertEquals("someaddon", ShippedArtOwner.ownerOf("someaddon", "textures/gui/create_banner.png", LOADED));
        assertEquals("someaddon", ShippedArtOwner.ownerOf("someaddon", "textures/gui/banners/create_banner.png", LOADED));
    }

    @Test void flagsPlaceholderArt() {
        assertTrue(ShippedArtOwner.isPlaceholder("textures/gui/sprites/default_banner.png"));
        assertFalse(ShippedArtOwner.isPlaceholder("textures/gui/sprites/banner.png"));
        assertFalse(ShippedArtOwner.isPlaceholder("textures/gui/banner/aeronautics.png"));
    }
}
