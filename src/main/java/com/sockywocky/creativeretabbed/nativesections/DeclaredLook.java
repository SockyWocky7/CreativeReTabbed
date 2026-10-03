package com.sockywocky.creativeretabbed.nativesections;

import net.minecraft.network.chat.Component;

public record DeclaredLook(Component title, String bannerRef, Boolean hoverOnly, Integer bannerColor,
        Integer textColor, Integer textSecondaryColor, Float twoToneSplit, Boolean textShadow,
        Integer textShadowColor, Integer boxColor) {
}
