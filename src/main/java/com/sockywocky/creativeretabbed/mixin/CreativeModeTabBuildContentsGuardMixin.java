package com.sockywocky.creativeretabbed.mixin;

import java.util.List;
import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.LayoutApplier;
import com.sockywocky.creativeretabbed.NativeHostHooks;
import com.sockywocky.creativeretabbed.TabSearchIndex;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

@Mixin(value = CreativeModeTab.class, priority = 2000)
public class CreativeModeTabBuildContentsGuardMixin {
    // Rebuild tab contents without crashing
    @WrapMethod(method = "buildContents")
    private void creativeretabbed$guardBuildContents(CreativeModeTab.ItemDisplayParameters params,
            Operation<Void> original) {
        CreativeModeTab self = (CreativeModeTab) (Object) this;
        boolean convertedHost = false;
        boolean bareHost = false;
        ResourceLocation id = null;
        try {
            id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(self);
            convertedHost = id != null && FancyTabSections.REGISTERED_TABS.containsKey(id)
                    && NativeHostHooks.isConverted(id);
            if (convertedHost) {
                FTSInternal.applyItems(self);
            } else {
                bareHost = id != null && NativeHostHooks.isBareHost(id);
                original.call(params);
                if (id != null && !FancyTabSections.REGISTERED_TABS.containsKey(id)) {
                    CreativeModeTabAccessor access = (CreativeModeTabAccessor) self;
                    var live = access.creativeretabbed$rawDisplayItems();
                    var slots = LayoutApplier.displaySlots(id, live);
                    if (slots != live) {
                        access.creativeretabbed$setRawDisplayItems(slots);
                    }
                }
            }
        } catch (Throwable t) {
            NativeHostHooks.noteBuildFailed(id);
            GuardLog.report("Suppressed a crash while rebuilding a creative tab's contents (some addon's "
                    + "listener is broken); leaving that tab as-is instead of crashing the game", t);
        }
        // Repair the search index
        try {
            TabSearchIndex.repair(self);
            if (convertedHost || bareHost) {
                List<ItemStack> hidden = NativeHostHooks.searchOnly(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(self));
                Set<ItemStack> search = ((CreativeModeTabAccessor) self).getDisplayItemsSearchTab();
                if (!hidden.isEmpty() && search != null) {
                    search.addAll(hidden);
                }
            }
        } catch (Throwable t) {
            GuardLog.report("could not rebuild a creative tab's search index", t);
        }
    }
}
