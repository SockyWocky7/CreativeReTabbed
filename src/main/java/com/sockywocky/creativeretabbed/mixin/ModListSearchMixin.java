package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.neoforged.neoforge.client.gui.ModListScreen;
import net.neoforged.neoforgespi.language.IModInfo;

@Mixin(ModListScreen.class)
public abstract class ModListSearchMixin {

    // Constants
    private static final String SEARCH_ALIASES = "crt retabbed re-tabbed creative re-tabbed creativeretabbed cao createaddonorganizer create addon organizer";

    // Add aliases to the searched mod name
    @WrapOperation(method = "lambda$reloadMods$10",
            require = 0,
            at = @At(value = "INVOKE",
                    target = "Lnet/neoforged/neoforgespi/language/IModInfo;getDisplayName()Ljava/lang/String;"))
    private static String creativeretabbed$searchableDisplayName(IModInfo info, Operation<String> original) {
        String name = original.call(info);
        return ReTabbed.MODID.equals(info.getModId()) ? name + " " + SEARCH_ALIASES : name;
    }
}
