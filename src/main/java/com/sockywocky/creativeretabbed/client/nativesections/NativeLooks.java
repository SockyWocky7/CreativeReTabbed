package com.sockywocky.creativeretabbed.client.nativesections;

import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSource;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.NativeColors;

import net.minecraft.network.chat.Component;

public final class NativeLooks {

    // Construction
    private NativeLooks() {}

    // Look builders
    public static DeclaredLook of(SimulatedSource.Declared d) {
        return new DeclaredLook(d.title(), d.sprite() == null ? null : BannerTextures.nativeRef(d.sprite()),
                d.hoverOnly(), null, d.color(), d.secondary(), NativeColors.NATIVE_SPLIT, true,
                NativeColors.shadowOf(d.secondary()), d.background());
    }

    public static DeclaredLook untitled(DeclaredLook look) {
        return new DeclaredLook(null, look.bannerRef(), look.hoverOnly(), look.bannerColor(), look.textColor(),
                look.textSecondaryColor(), look.twoToneSplit(), look.textShadow(), look.textShadowColor(),
                look.boxColor());
    }

    public static DeclaredLook ofShipped(String ref) {
        return new DeclaredLook(Component.empty(), ref, false, null, null, null, null, null, null, null);
    }
}
