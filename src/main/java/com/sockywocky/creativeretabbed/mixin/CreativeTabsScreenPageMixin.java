package com.sockywocky.creativeretabbed.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;

import com.sockywocky.creativeretabbed.GapTabs;

@Mixin(CreativeTabsScreenPage.class)
public abstract class CreativeTabsScreenPageMixin {

    // Shadowed fields
    @Shadow
    private List<CreativeModeTab> tabs;

    @Inject(method = "getDefaultTab", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$skipGaps(CallbackInfoReturnable<CreativeModeTab> cir) {
        for (CreativeModeTab tab : this.tabs) {
            if (!GapTabs.is(tab)) {
                cir.setReturnValue(tab);
                return;
            }
        }
        List<CreativeModeTab> defaults = CreativeModeTabRegistry.getDefaultTabs();
        if (!defaults.isEmpty()) {
            cir.setReturnValue(defaults.get(0));
        }
    }
}
