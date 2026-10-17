package com.sockywocky.creativeretabbed;

import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.client.ColorSpec;

public record SectionSettings(
        ResourceLocation id,
        ColorSpec banner,
        String bannerRef,
        ColorSpec text,
        ColorSpec textSecondary,
        ColorSpec textOutline,
        Integer textShadowColor,
        boolean titleTextShadow,
        float twoToneSplit,
        float scrollCutoff,
        boolean tintedBox,
        int boxColor,
        String boxTextureRef,
        float boxDarken,
        float boxOpacity,
        Integer highlight,
        String nameOverride) {

    public static SectionSettings of(ResourceLocation id) {
        return new SectionSettings(id,
                Config.bannerColorFor(id),
                Config.bannerRefFor(id),
                Config.textColorFor(id),
                Config.textSecondaryColorFor(id),
                Config.textOutlineColorFor(id),
                Config.textShadowColorFor(id),
                Config.titleTextShadow(id),
                Config.twoToneSplitFor(id),
                Config.scrollCutoffFor(id),
                Config.tintedTextBoxFor(id),
                Config.boxColorFor(id),
                Config.boxTextureRefFor(id),
                Config.boxDarkenFor(id),
                Config.boxOpacityFor(id),
                Config.highlightColorFor(id),
                Config.sectionNameOverride(id));
    }
}
