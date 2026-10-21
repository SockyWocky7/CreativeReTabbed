package com.sockywocky.creativeretabbed.mixin;

import java.util.Collection;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.SectionedDisplay;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

@Mixin(CreativeModeTab.class)
public class CreativeModeTabSectionedDisplayMixin {
    // Lock sectioned slots
    @WrapMethod(method = "getDisplayItems")
    private Collection<ItemStack> creativeretabbed$lockSectionedDisplay(Operation<Collection<ItemStack>> original) {
        try {
            SectionedDisplay.lock((CreativeModeTab) (Object) this);
        } catch (Throwable t) {
            GuardLog.report("could not protect a sectioned creative tab's slots from other mods", t);
        }
        return original.call();
    }
}
