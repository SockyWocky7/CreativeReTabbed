package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.sockywocky.creativeretabbed.AutoCombines;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.PackDefaults;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModList;

public final class AutoCombineRows {

    // Constants
    public static final String CATEGORY = "autoCombines";
    private static final String KEY = ReTabbed.MODID + ".autoCombines.";
    private static final String WHY = ReTabbed.MODID + ".autoCombines.why.";

    // Row states
    public enum State { ON, OFF, NOT_POSSIBLE }

    // Row data
    public record Row(String key, Component title, Component description, Component tip, int indent,
            boolean member, String modId, String tabId, String search, List<String> choices) {

        // Picker
        public boolean isPicker() {
            return choices != null;
        }

        public String picked() {
            ResourceLocation pick = Config.hubPick(modId);
            return pick != null && choices.contains(pick.toString()) ? pick.toString() : choices.get(0);
        }

        public void pick(String tab) {
            Config.setHubPick(modId, ResourceLocation.tryParse(tab), ResourceLocation.tryParse(choices.get(0)));
        }

        // State and clicks
        public State state() {
            return member ? memberState(modId, tabId) : hubState(modId);
        }

        public boolean clickable() {
            return member ? memberClickable(modId, tabId) : true;
        }

        public boolean isDefault() {
            if (isPicker()) {
                return Config.hubPick(modId) == null;
            }
            if (!member) {
                return Config.hubOverride(modId) == null;
            }
            ResourceLocation id = ResourceLocation.tryParse(tabId);
            return id == null || !Config.isForceExcluded(id) || PackDefaults.excludes(id);
        }

        public Component hoverReason() {
            if (member) {
                Component why = memberReason(modId, tabId);
                return why != null ? why : tip;
            }
            return tip;
        }

        // Changes
        public void toggle() {
            if (!member) {
                Config.setHubOn(modId, !Config.hubOn(modId));
                return;
            }
            ResourceLocation id = ResourceLocation.tryParse(tabId);
            if (id == null || !memberClickable(modId, tabId)) {
                return;
            }
            if (Config.isForceExcluded(id)) {
                Config.removeForceExclude(id);
            } else {
                Config.addForceExclude(id);
            }
        }

        public void reset() {
            if (isPicker()) {
                Config.setHubPick(modId, null, null);
                return;
            }
            if (!member) {
                Config.setHubOn(modId, Config.packOn(modId));
                return;
            }
            ResourceLocation id = ResourceLocation.tryParse(tabId);
            if (id != null) {
                Config.removeForceExclude(id);
            }
        }
    }

    // Construction
    private AutoCombineRows() {}

    static List<Object> savedChoices() {
        return List.of(Config.HUBS_OFF.get(), Config.HUBS_ON.get(), Config.HUB_PICKS.get(),
                Config.FORCE_EXCLUDE.get());
    }

    static void reset(List<Row> rows) {
        Config.batch(() -> rows.forEach(Row::reset));
    }

    // Row building
    public static List<Row> build() {
        List<Row> rows = new ArrayList<>();
        if (Config.classicCreateOnlyCombines()) {
            return rows;
        }
        AutoPlan plan = AutoCombines.current();
        List<AutoPlan.Hub> hubs = new ArrayList<>(plan.hubs());
        hubs.removeIf(hub -> hub.kind() == AutoPlan.HubKind.SAME_MOD && !Config.sameModDetection());
        hubs.sort(Comparator.comparing(hub -> modName(hub.modId()).toLowerCase(Locale.ROOT)));
        for (AutoPlan.Hub hub : hubs) {
            String hubTitle = titleWithMod(hub.tabId(), hub.modId());
            List<String> inside = new ArrayList<>();
            for (String member : hub.members()) {
                AutoPlan.Verdict verdict = plan.verdict(member);
                if (verdict != null && verdict.isFold()) {
                    inside.add(tabTitle(member));
                }
            }
            Component holds = hub.placedByYou() > 0
                    ? Component.translatable(KEY + "hub.placedByYou", inside.size(), hub.placedByYou())
                    : Component.translatable(KEY + "hub.holds", inside.size());
            Component description = "farmersdelight".equals(hub.modId())
                    ? Component.empty().append(holds).append(" ")
                            .append(Component.translatable(KEY + "hub.createNote"))
                    : holds;
            String search = String.join(" ", hubTitle, hub.modId(), hub.tabId(), modName(hub.modId()),
                    String.join(" ", inside)).toLowerCase(Locale.ROOT);
            rows.add(new Row("hub:" + hub.modId(), Component.literal(hubTitle), description,
                    Component.translatable(KEY + "tip.hub"), 0, false, hub.modId(), hub.tabId(), search, null));
            if (hub.pickCandidates().size() > 1) {
                rows.add(new Row("pick:" + hub.modId(), Component.translatable(KEY + "picker.title"),
                        Component.translatable(KEY + "picker.description"),
                        Component.translatable(KEY + "picker.tip"), 1, false, hub.modId(), hub.tabId(),
                        search, hub.pickCandidates()));
            }
            for (String member : hub.members()) {
                AutoPlan.Verdict verdict = plan.verdict(member);
                if (verdict == null) {
                    continue;
                }
                String memberMod = namespaceOf(member);
                String title = titleWithMod(member, memberMod);
                Component reason = claimReason(verdict);
                if (!verdict.alsoClaimedBy().isEmpty()) {
                    List<String> names = new ArrayList<>();
                    for (String base : verdict.alsoClaimedBy()) {
                        names.add(modName(base));
                    }
                    reason = Component.empty().append(reason).append(". ")
                            .append(Component.translatable(KEY + "alsoNeeds", String.join(", ", names)));
                }
                String memberSearch = String.join(" ", title, member, memberMod, modName(memberMod), hubTitle)
                        .toLowerCase(Locale.ROOT);
                rows.add(new Row("member:" + member, Component.literal(title), reason,
                        Component.translatable(KEY + "tip.member", tabTitle(hub.tabId())), 1, true, hub.modId(),
                        member, memberSearch, null));
            }
        }
        return rows;
    }

    // Reason text
    private static Component claimReason(AutoPlan.Verdict verdict) {
        AutoPlan.Claim claim = verdict.claim();
        return switch (claim.kind()) {
            case REQUIRED -> Component.translatable(KEY + "reason.required", modName(claim.base()));
            case KEYWORD -> Component.translatable(KEY + "reason.keyword", claim.keyword());
            case SAME_MOD -> Component.translatable(KEY + "reason.sameMod");
        };
    }

    // State helpers
    private static State hubState(String modId) {
        return Config.hubOn(modId) ? State.ON : State.OFF;
    }

    private static State memberState(String modId, String tabId) {
        AutoPlan.Verdict verdict = AutoCombines.current().verdict(tabId);
        if (verdict == null || verdict.kind() == AutoPlan.VerdictKind.BLOCKED) {
            return State.NOT_POSSIBLE;
        }
        ResourceLocation id = ResourceLocation.tryParse(tabId);
        if (id == null || Config.isForceExcluded(id) || !Config.hubOn(modId)) {
            return State.OFF;
        }
        if (verdict.claim().kind() == AutoPlan.ClaimKind.SAME_MOD && !Config.sameModDetection()) {
            return State.OFF;
        }
        return State.ON;
    }

    private static boolean memberClickable(String modId, String tabId) {
        AutoPlan.Verdict verdict = AutoCombines.current().verdict(tabId);
        if (verdict == null || verdict.kind() == AutoPlan.VerdictKind.BLOCKED) {
            return false;
        }
        ResourceLocation id = ResourceLocation.tryParse(tabId);
        if (id != null && PackDefaults.excludes(id) && !Config.isForceIncluded(id)) {
            return false;
        }
        return Config.hubOn(modId)
                && (verdict.claim().kind() != AutoPlan.ClaimKind.SAME_MOD || Config.sameModDetection());
    }

    // Hover reasons
    private static Component memberReason(String modId, String tabId) {
        AutoPlan.Verdict verdict = AutoCombines.current().verdict(tabId);
        if (verdict == null) {
            return null;
        }
        if (verdict.kind() == AutoPlan.VerdictKind.BLOCKED) {
            return why(verdict.reason());
        }
        ResourceLocation id = ResourceLocation.tryParse(tabId);
        if (!Config.hubOn(modId)) {
            return Component.translatable(WHY + (Config.hubOverride(modId) != null ? "hubOff" : "packOff"));
        }
        if (verdict.claim().kind() == AutoPlan.ClaimKind.SAME_MOD && !Config.sameModDetection()) {
            return Component.translatable(WHY + "sameModOff");
        }
        if (id != null && Config.isForceExcluded(id)) {
            return Component.translatable(WHY + (PackDefaults.excludes(id) && !Config.isForceIncluded(id)
                    ? "packExcluded" : "userExcluded"));
        }
        return null;
    }

    public static Component why(AutoPlan.Reason reason) {
        String key = switch (reason) {
            case HUB_OFF -> "hubOff";
            case PACK_OFF -> "packOff";
            case SAME_MOD_OFF -> "sameModOff";
            case HAND_BUILT -> "handBuilt";
            case OWN_LAYOUT -> "ownLayout";
            case DRAWS_OWN_SECTIONS -> "drawsOwnSections";
            case UNAVAILABLE -> "unavailable";
        };
        return Component.translatable(WHY + key);
    }

    // Name helpers
    private static String namespaceOf(String tabId) {
        int split = tabId.indexOf(':');
        return split < 0 ? tabId : tabId.substring(0, split);
    }

    public static String modName(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(modId);
    }

    public static String tabTitle(String tabId) {
        ResourceLocation id = ResourceLocation.tryParse(tabId);
        CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab == null) {
            return tabId;
        }
        Component override = TabLayoutStore.nameOverride(id);
        return override != null ? override.getString() : tab.getDisplayName().getString();
    }

    private static String titleWithMod(String tabId, String modId) {
        String title = tabTitle(tabId);
        String mod = modName(modId);
        return title.equalsIgnoreCase(mod) ? title
                : Component.translatable(KEY + "hub.title", title, mod).getString();
    }
}
