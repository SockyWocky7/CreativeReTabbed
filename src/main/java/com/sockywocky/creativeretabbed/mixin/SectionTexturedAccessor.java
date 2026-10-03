package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.mcexpanded.fancytabsections.Section.SectionTextured;
import net.minecraft.resources.ResourceLocation;

@Mixin(value = SectionTextured.class, remap = false)
public interface SectionTexturedAccessor {
    @Accessor("texture")
    ResourceLocation creativeretabbed$texture();
}
