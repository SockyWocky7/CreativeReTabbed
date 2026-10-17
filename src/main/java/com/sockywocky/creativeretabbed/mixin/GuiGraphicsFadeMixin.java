package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.client.gui.GuiGraphics;

import com.sockywocky.creativeretabbed.client.ScreenSwoosh;

@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsFadeMixin {

    // Scale color alpha by the fade amount
    @ModifyVariable(method = "setColor(FFFF)V", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private float creativeretabbed$fadeAlpha(float alpha) {
        return alpha * ScreenSwoosh.fadeMultiplier();
    }
}
