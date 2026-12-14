package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.mcexpanded.fancytabsections.Section.SectionAnimatedTextured;

@Mixin(value = SectionAnimatedTextured.class, remap = false)
public interface AnimatedSectionAccessor {
    @Accessor("frameTimeInMS")
    float creativeretabbed$frameMillis();
}
