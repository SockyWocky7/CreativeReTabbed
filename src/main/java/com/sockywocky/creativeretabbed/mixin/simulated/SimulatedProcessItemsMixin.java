package com.sockywocky.creativeretabbed.mixin.simulated;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.sockywocky.creativeretabbed.NativeHostHooks;
import com.sockywocky.creativeretabbed.TabSearchIndex;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSource;
import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import dev.simulated_team.simulated.registrate.simulated_tab.SimulatedCreativeTab;
import dev.simulated_team.simulated.service.SimTabService;
import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

@Mixin(value = SimulatedCreativeTab.class, remap = false)
public class SimulatedProcessItemsMixin {
    // Serve the converted layout
    @Inject(method = "processItems", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$serveConvertedHub(Consumer<ItemStack> display, Consumer<ItemStack> search,
            CallbackInfo ci) {
        if (SimulatedSource.isCapturing()) {
            return;
        }
        CreativeModeTab hub = SimTabService.INSTANCE.getCreativeTab();
        ResourceLocation id = hub == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(hub);
        if (id == null || !FancyTabSections.REGISTERED_TABS.containsKey(id) || !NativeHostHooks.isConverted(id)) {
            return;
        }
        FTSInternal.applyItems(hub);
        TabSearchIndex.repair(hub);
        Set<ItemStack> searchSet = ((CreativeModeTabAccessor) hub).getDisplayItemsSearchTab();
        List<ItemStack> hidden = NativeHostHooks.searchOnly(id);
        if (!hidden.isEmpty() && searchSet != null) {
            searchSet.addAll(hidden);
        }
        hub.getDisplayItems().forEach(display);
        if (searchSet != null) {
            searchSet.forEach(search);
        }
        ci.cancel();
    }
}
