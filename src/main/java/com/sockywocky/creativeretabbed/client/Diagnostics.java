package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.AutoCombines;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.KubeJsSupport;
import com.sockywocky.creativeretabbed.PackDefaults;
import com.sockywocky.creativeretabbed.SkipRule;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;
import com.sockywocky.creativeretabbed.ReTabbed;

public final class Diagnostics {

    // Constants
    private static final int LIST_CAP = 40;

    private static final String[] NOTABLE = {
            "create", "fancytabsections", "simulated", "kubejs", "musicnotification", "modernfix", "emi", "jei", "roughlyenoughitems"
    };

    // Construction
    private Diagnostics() {}

    // Clipboard
    public static void copyToClipboard() {
        Minecraft.getInstance().keyboardHandler.setClipboard(build());
    }

    // Report sections
    public static String build() {
        StringBuilder sb = new StringBuilder();
        sb.append("Creative: Re-Tabbed diagnostics\n");
        sb.append("=====================================\n");

        // Versions and loaded mods
        line(sb, "CRT", version(ReTabbed.MODID));
        line(sb, "Minecraft", SharedConstants.getCurrentVersion().getName());
        line(sb, "NeoForge", version("neoforge"));
        line(sb, "Mods loaded", String.valueOf(ModList.get().size()));
        line(sb, "In world", String.valueOf(Minecraft.getInstance().level != null));

        sb.append("\nRelevant mods\n");
        for (String modId : NOTABLE) {
            String found = version(modId);
            line(sb, "  " + modId, found == null ? "absent" : found);
        }
        line(sb, "  KubeJS pack tabs", String.valueOf(KubeJsSupport.isLoaded()));
        line(sb, "  Simulated", String.valueOf(SimulatedSupport.isLoaded()));

        // Organizer state
        sb.append("\nOrganizer state\n");
        line(sb, "  Tabs registered", String.valueOf(BuiltInRegistries.CREATIVE_MODE_TAB.size()));
        line(sb, "  Candidates considered", String.valueOf(ReTabbed.candidatesConsidered()));
        line(sb, "  Default hub", String.valueOf(ReTabbed.defaultHub()));
        ids(sb, "  Managed parents", ReTabbed.MANAGED_PARENTS);
        ids(sb, "  Absorbed sections", AbsorbedTabs.IDS);
        ids(sb, "  Self-built hubs", ReTabbed.selfBuiltHubs());
        ids(sb, "  Empty sections", ReTabbed.emptySections());
        ids(sb, "  Aborted dispatches", ReTabbed.abortedDispatches());
        ids(sb, "  Stale sections", Config.staleSectionIds());
        line(sb, "  Saved tab layouts", String.valueOf(TabLayoutStore.all().size()));
        line(sb, "  Pack script", PackDefaults.isActive() ? PackDefaults.summary() : "none");

        // Skipped tabs
        sb.append("\nSkipped tabs\n");
        Map<SkipRule, List<ResourceLocation>> skipped = ReTabbed.skipExamples();
        if (skipped.isEmpty()) {
            sb.append("  (none recorded, open the creative menu once and copy again)\n");
        } else {
            for (Map.Entry<SkipRule, List<ResourceLocation>> e : skipped.entrySet()) {
                sb.append("  ").append(e.getKey().name()).append(": ").append(e.getValue()).append('\n');
            }
        }

        autoCombines(sb);

        // Config
        sb.append("\nConfig\n");
        line(sb, "  Force-included", String.valueOf(Config.FORCE_INCLUDE.get().size()));
        line(sb, "  Force-excluded", String.valueOf(Config.FORCE_EXCLUDE.get().size()));
        line(sb, "  Routes", String.valueOf(Config.ROUTES.get().size()));
        line(sb, "  Extra main sections", String.valueOf(Config.EXTRA_MAIN_SECTIONS.get().size()));
        line(sb, "  Section order entries", String.valueOf(Config.SECTION_ORDER.get().size()));
        line(sb, "  Classic layout", String.valueOf(Config.classicOrganizerLayout()));
        line(sb, "  Online banners", String.valueOf(Config.fetchOnlineBanners()));

        return sb.toString();
    }

    // Auto-combine section
    private static void autoCombines(StringBuilder sb) {
        AutoPlan plan = AutoCombines.current();
        sb.append("\nAuto-combines\n");
        line(sb, "  Same-mod combines", String.valueOf(Config.sameModDetection()));
        line(sb, "  Classic Create-only", String.valueOf(Config.classicCreateOnlyCombines()));
        line(sb, "  Plan", AutoCombines.isPublished()
                ? (plan.withLevel() ? "built in a world" : "built on the title screen")
                        + (AutoCombines.isStale() ? ", out of date" : "")
                : "not built yet");
        line(sb, "  Hubs off / on / picks", Config.hubsOffEntries() + " / " + Config.hubsOnEntries() + " / "
                + Config.hubPickEntries());
        for (AutoPlan.Hub hub : plan.hubs()) {
            sb.append("  hub ").append(hub.tabId()).append(" [").append(hub.modId()).append(", ")
                    .append(hub.kind().name().toLowerCase(Locale.ROOT)).append(", ")
                    .append(hub.state().name().toLowerCase(Locale.ROOT))
                    .append(hub.handBuilt() ? ", hand-built" : "").append("]\n");
            for (String member : hub.members()) {
                sb.append("    ").append(member).append(": ")
                        .append(AutoCombines.describe(plan.verdict(member))).append('\n');
            }
        }
        if (plan.discovered().isEmpty()) {
            line(sb, "  Discovered bases", "(none)");
        }
        for (AutoPlan.Discovered base : plan.discovered()) {
            sb.append("  discovered ").append(base.modId()).append(base.hosting() ? " (hub)" : " (no hub)")
                    .append(", required by ").append(base.dependents().size()).append(": ")
                    .append(base.dependents()).append('\n');
        }
        List<String> edges = plan.legacyKeyedEdges();
        line(sb, "  Legacy 'mandatory' dependencies", edges.isEmpty() ? "(none)" : String.join(", ", edges));
        List<String> drift = AutoCombines.legacyLaneDrift();
        line(sb, "  Create lane check", drift.isEmpty() ? "unchanged" : drift.size() + " differ: " + drift);
    }

    // Helpers
    private static void line(StringBuilder sb, String label, String value) {
        sb.append(label).append(": ").append(value == null ? "unknown" : value).append('\n');
    }

    private static void ids(StringBuilder sb, String label, Iterable<ResourceLocation> values) {
        List<String> all = new ArrayList<>();
        for (ResourceLocation id : values) {
            all.add(id.toString());
        }
        if (all.isEmpty()) {
            line(sb, label, "(none)");
            return;
        }
        String joined = String.join(", ", all.size() > LIST_CAP ? all.subList(0, LIST_CAP) : all);
        line(sb, label + " (" + all.size() + ")", all.size() > LIST_CAP ? joined + ", ..." : joined);
    }

    private static String version(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse(null);
    }
}
