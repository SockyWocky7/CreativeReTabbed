package com.sockywocky.creativeretabbed.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.EventHooks;

@Mixin(value = EventHooks.class, priority = 2000, remap = false)
public abstract class CreativeTabEventDispatchResilienceMixin {

    // Survive a failing tab content listener
    @WrapOperation(method = "onCreativeModeTabBuildContents", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/fml/ModLoader;postEvent(Lnet/neoforged/bus/api/Event;)V"))
    private static void creativeretabbed$resilientPostEvent(Event event, Operation<Void> original) {
        try {
            original.call(event);
        } catch (Throwable t) {
            if (event instanceof BuildCreativeModeTabContentsEvent contents) {
                GuardLog.reportTab(contents.getTabKey().location(), contents.getTab(), t);
            } else {
                GuardLog.report("another mod's creative tab listener failed", t);
            }
            ReTabbed.recoverAbortedDispatch(event);
        }
        ReTabbed.applyLayoutAfterDispatch(event);
    }
}
