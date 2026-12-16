package com.sockywocky.creativeretabbed;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;

public enum SkipRule {

    // Rules for Create and Simulated tabs
    CREATE_OWNED(Bypass.EXPLICIT_FOLD) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return AddonDetection.CREATE.equals(id.getNamespace());
        }

        @Override
        String message(ResourceLocation id) {
            return "Create-owned tab; fold it from the Tab Studio if you want it moved";
        }
    },

    SIMULATED_MAIN_TAB(Bypass.EXPLICIT_FOLD) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return id.equals(NativeRegistry.simulatedHubId());
        }

        @Override
        String message(ResourceLocation id) {
            return "Simulated's own main tab; fold it from the Tab Studio if you want it moved";
        }
    },

    // Rules for protected and custom tabs
    IS_DEFAULT_HUB(Bypass.NONE) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return requested && id.equals(ReTabbed.defaultHub());
        }

        @Override
        String message(ResourceLocation id) {
            return "the tab everything else folds into, so it cannot be folded away itself";
        }
    },

    CUSTOM_TAB(Bypass.NONE) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return TabLayout.slotOf(id) >= 0 && !Config.isForceIncluded(id);
        }

        @Override
        String message(ResourceLocation id) {
            return "custom tab; only folded when you ask for it";
        }
    },

    FORCE_EXCLUDED(Bypass.NONE) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return Config.isForceExcluded(id);
        }

        @Override
        String message(ResourceLocation id) {
            return PackDefaults.excludes(id) ? "left alone by this pack's script" : "force-excluded in config";
        }
    },

    // Rules from auto-combine verdicts
    AUTO_OFF(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            AutoPlan.Verdict verdict = autoVerdict(id);
            return verdict != null && verdict.kind() == AutoPlan.VerdictKind.OFF;
        }

        @Override
        String message(ResourceLocation id) {
            AutoPlan.Verdict verdict = autoVerdict(id);
            return "auto-combine turned off (" + (verdict == null ? "?" : verdict.reason()) + ")";
        }
    },

    AUTO_BLOCKED(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            AutoPlan.Verdict verdict = autoVerdict(id);
            return verdict != null && verdict.kind() == AutoPlan.VerdictKind.BLOCKED;
        }

        @Override
        String message(ResourceLocation id) {
            AutoPlan.Verdict verdict = autoVerdict(id);
            return "auto-combine kept it separate (" + (verdict == null ? "?" : verdict.reason()) + ")";
        }
    },

    LOCONAUTICS_SPLIT(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return LoconauticsSupport.isSplitTab(id);
        }

        @Override
        String message(ResourceLocation id) {
            return "has Boilerworks or Dieselworks sections, so it keeps its own tab";
        }
    },

    // Rules for target hub and own contents
    NO_TARGET_HUB(Bypass.NONE) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return Config.parentFor(id) == null;
        }

        @Override
        String message(ResourceLocation id) {
            return "target hub is excluded";
        }
    },

    BUILDS_OWN_CONTENTS(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return ReTabbed.buildsItsOwnContents(id);
        }

        @Override
        String message(ResourceLocation id) {
            return "builds its own tab contents, so it keeps its own tab";
        }
    },

    ALREADY_ORGANIZED(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return FancyTabSections.REGISTERED_TABS.containsKey(id);
        }

        @Override
        String message(ResourceLocation id) {
            return "already organized with Fancy Tab Sections";
        }
    },

    KUBEJS_PACK_TAB(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return KubeJsSupport.isPackTab(id);
        }

        @Override
        String message(ResourceLocation id) {
            return "KubeJS pack tab; fold it from the Add Section screen, or with ReTabbed.fold('"
                    + id + "', 'create:base') in a startup script";
        }
    },

    // Rules for mod dependencies
    NO_OWNING_MOD(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            return owner(id) == null;
        }

        @Override
        String message(ResourceLocation id) {
            return "no loaded mod owns namespace '" + id.getNamespace() + "'";
        }
    },

    NO_CREATE_LINK(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            ModContainer container = owner(id);
            return container != null && link(container, AddonDetection.CREATE) == null
                    && simulatedLink(container) == null && !autoFolds(id);
        }

        @Override
        String message(ResourceLocation id) {
            return "mod '" + id.getNamespace() + "' declares no Create or Simulated dependency";
        }
    },

    OPTIONAL_LINK_ONLY(Bypass.ASKED_FOR_BY_NAME) {
        @Override
        boolean applies(ResourceLocation id, boolean requested) {
            ModContainer container = owner(id);
            if (container == null || autoFolds(id)) {
                return false;
            }
            IModInfo.DependencyType onCreate = link(container, AddonDetection.CREATE);
            IModInfo.DependencyType onSimulated = simulatedLink(container);
            if (onCreate == null && onSimulated == null) {
                return false;
            }
            return onCreate != IModInfo.DependencyType.REQUIRED
                    && onSimulated != IModInfo.DependencyType.REQUIRED
                    && !AddonDetection.looksLikeAddon(container, id.getNamespace());
        }

        @Override
        String message(ResourceLocation id) {
            ModContainer container = owner(id);
            String linkedTo = container != null && link(container, AddonDetection.CREATE) != null
                    ? AddonDetection.CREATE : SimulatedSupport.MOD_ID;
            return "mod '" + id.getNamespace() + "' lists " + linkedTo + " only as an optional dependency and "
                    + "nothing else marks it as an addon, so it is left alone as a standalone mod with "
                    + linkedTo + " compatibility. Force-include its tab if you want it folded in anyway";
        }
    };

    // Rule setup
    public enum Bypass { NONE, EXPLICIT_FOLD, ASKED_FOR_BY_NAME }

    private final Bypass beatenBy;

    SkipRule(Bypass beatenBy) {
        this.beatenBy = beatenBy;
    }

    abstract boolean applies(ResourceLocation id, boolean requested);

    abstract String message(ResourceLocation id);

    public Bypass beatenBy() {
        return beatenBy;
    }

    // Finding the blocking rule
    public static SkipRule firstBlocking(ResourceLocation tabId) {
        boolean requested = AddonDetection.foldsOnRequest(tabId);
        boolean byName = Config.isAskedForByName(tabId);
        for (SkipRule rule : values()) {
            if (rule.beatenBy == Bypass.EXPLICIT_FOLD && requested) {
                continue;
            }
            if (rule.beatenBy == Bypass.ASKED_FOR_BY_NAME && byName) {
                continue;
            }
            if (rule.applies(tabId, requested)) {
                return rule;
            }
        }
        return null;
    }

    // Shared helpers
    static AutoPlan.Verdict autoVerdict(ResourceLocation id) {
        return LegacyLane.owns(id) ? null : AutoCombines.verdict(id);
    }

    static boolean autoFolds(ResourceLocation id) {
        AutoPlan.Verdict verdict = autoVerdict(id);
        return verdict != null && verdict.isFold();
    }

    static ModContainer owner(ResourceLocation id) {
        return ModList.get().getModContainerById(id.getNamespace()).orElse(null);
    }

    static IModInfo.DependencyType link(ModContainer container, String modId) {
        return AddonDetection.dependencyType(container, modId);
    }

    static IModInfo.DependencyType simulatedLink(ModContainer container) {
        return SimulatedSupport.isLoaded() ? link(container, SimulatedSupport.MOD_ID) : null;
    }
}
