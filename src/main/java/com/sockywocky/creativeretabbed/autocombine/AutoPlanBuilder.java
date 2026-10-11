package com.sockywocky.creativeretabbed.autocombine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AutoPlanBuilder {

    // Input types
    public enum Dep { REQUIRED, OPTIONAL }

    public record TabInfo(String id, String namespace, String path, boolean category, String title) {

        public static TabInfo of(String id, boolean category, String title) {
            int split = id.indexOf(':');
            return new TabInfo(id, id.substring(0, split), id.substring(split + 1), category, title);
        }
    }

    public record ModInfo(String id, String displayName, Map<String, Dep> deps, Set<String> legacyKeyed) {}

    public record LayoutInfo(String tabId, boolean custom, boolean nameOnly, boolean hasSections,
            List<String> sectionSources) {}

    public interface Inputs {
        List<TabInfo> tabs();

        ModInfo mod(String modId);

        boolean legacyOwned(String tabId);

        boolean legacyOwnedMod(String modId);

        boolean outsideLane(String tabId);

        boolean askedForByName(String tabId);

        boolean foldsOnRequest(String tabId);

        boolean foreignFts(String tabId);

        Map<String, LayoutInfo> layouts();

        Set<String> legacyParentSources();

        Map<String, Integer> inboundRoutes();

        int userRoutesInto(String tabId);

        Set<String> extraMainSections();

        boolean forceExcluded(String tabId);

        boolean captureFailed(String tabId);

        boolean builtinExcluded(String tabId);

        Set<String> selfBuiltHubs();

        Set<String> deadHubs();

        boolean classic();

        boolean sameModDetection();

        Boolean hubOverride(String modId);

        boolean packOn(String modId);

        String hubPick(String modId);

        ProfileSet profiles();

        boolean discovery();
    }

    // Constants
    public static final Set<String> NEVER_CLAIMED_NAMESPACES = Set.of("minecraft", "neoforge",
            "creativeretabbed", "fancytabsections");

    public static final Set<String> DISCOVERY_DENY = Set.of("kubejs", "architectury", "balm", "moonlight",
            "cloth_config", "geckolib", "curios", "patchouli", "lodestone", "zeta", "owo", "resourcefullib", "athena",
            "puzzleslib", "bookshelf", "mantle");

    private static final List<String> MAIN_PATHS = List.of("main", "general", "base");

    // State
    private final Inputs in;
    private final Map<String, Integer> registryIndex = new HashMap<>();
    private final Map<String, TabInfo> tabById = new LinkedHashMap<>();
    private final Map<String, List<TabInfo>> byNamespace = new LinkedHashMap<>();
    private final Map<String, Set<String>> sourcedBy = new HashMap<>();
    private final Map<String, LayoutInfo> layouts;
    private final ProfileSet profiles;

    // Construction
    private AutoPlanBuilder(Inputs in) {
        this.in = in;
        this.layouts = in.layouts();
        this.profiles = in.profiles() == null ? ProfileSet.EMPTY : in.profiles();
    }

    // Planning
    public static AutoPlan build(Inputs in) {
        return new AutoPlanBuilder(in).run();
    }

    private AutoPlan run() {
        List<TabInfo> tabs = in.tabs();
        for (int i = 0; i < tabs.size(); i++) {
            registryIndex.put(tabs.get(i).id(), i);
            tabById.put(tabs.get(i).id(), tabs.get(i));
        }
        for (LayoutInfo layout : layouts.values()) {
            for (String source : layout.sectionSources()) {
                if (source != null && !source.equals(layout.tabId())) {
                    sourcedBy.computeIfAbsent(source, k -> new LinkedHashSet<>()).add(layout.tabId());
                }
            }
        }
        for (TabInfo tab : tabs) {
            if (!neverClaimed(tab) && in.mod(tab.namespace()) != null) {
                byNamespace.computeIfAbsent(tab.namespace(), k -> new ArrayList<>()).add(tab);
            }
        }

        Map<String, List<Claim>> curatedClaims = new LinkedHashMap<>();
        for (String mod : byNamespace.keySet()) {
            curatedClaims.put(mod, curatedClaimsFor(mod));
        }
        Map<String, List<String>> dependents = discoverBases();
        Set<String> discoveredBases = in.discovery() ? dependents.keySet() : Set.of();

        Map<String, Claim> winners = new LinkedHashMap<>();
        Map<String, List<String>> alsoClaimed = new LinkedHashMap<>();
        Map<String, String> hubTabByMod = new LinkedHashMap<>();
        Map<String, List<String>> pickOrderByMod = new LinkedHashMap<>();
        Set<String> hubCandidateTabs = new LinkedHashSet<>();
        Set<String> noHub = new HashSet<>();
        for (int round = 0; round <= byNamespace.size(); round++) {
            winners.clear();
            alsoClaimed.clear();
            hubTabByMod.clear();
            pickOrderByMod.clear();
            pickWinners(curatedClaims, dependents, discoveredBases, noHub, winners, alsoClaimed);
            pickHubs(winners, hubTabByMod, pickOrderByMod, hubCandidateTabs);
            Set<String> missing = new LinkedHashSet<>();
            for (Claim winner : winners.values()) {
                if (!hubTabByMod.containsKey(winner.base())) {
                    missing.add(winner.base());
                }
            }
            if (!noHub.addAll(missing)) {
                break;
            }
        }

        Map<String, List<String>> staticClaims = new LinkedHashMap<>();
        Map<String, Claim> claimOfTab = new LinkedHashMap<>();
        for (Map.Entry<String, Claim> e : winners.entrySet()) {
            String hub = hubTabByMod.get(e.getValue().base());
            if (hub == null) {
                continue;
            }
            for (TabInfo tab : byNamespace.get(e.getKey())) {
                if (tab.id().equals(hub)) {
                    continue;
                }
                claimOfTab.put(tab.id(), e.getValue());
                staticClaims.computeIfAbsent(hub, k -> new ArrayList<>()).add(tab.id());
            }
        }

        boolean sameModOn = in.sameModDetection();
        Map<String, AutoPlan.Verdict> verdicts = new LinkedHashMap<>();
        List<AutoPlan.Hub> hubs = new ArrayList<>();
        if (!in.classic()) {
            for (Map.Entry<String, String> e : hubTabByMod.entrySet()) {
                String host = e.getKey();
                String hub = e.getValue();
                List<String> members = new ArrayList<>(staticClaims.getOrDefault(hub, List.of()));
                members.sort(Comparator.comparingInt(this::indexOf));
                if (members.isEmpty()) {
                    continue;
                }
                AutoPlan.HubKind kind = profiles.profile(host) != null ? AutoPlan.HubKind.CURATED
                        : discoveredBases.contains(host) ? AutoPlan.HubKind.DISCOVERED : AutoPlan.HubKind.SAME_MOD;
                AutoPlan.Reason hubOff = hubOffReason(host);
                if (hubOff == null && kind == AutoPlan.HubKind.SAME_MOD && !sameModOn) {
                    hubOff = AutoPlan.Reason.SAME_MOD_OFF;
                }
                boolean handBuilt = handBuilt(hub, members);
                LayoutInfo hubLayout = layouts.get(hub);
                Set<String> sourced = hubLayout == null ? Set.of() : new HashSet<>(hubLayout.sectionSources());
                for (String member : members) {
                    String mod = tabById.get(member).namespace();
                    Claim claim = claimOfTab.get(member);
                    AutoPlan.Claim planClaim = new AutoPlan.Claim(claim.kind(), claim.base(), claim.keyword());
                    List<String> also = alsoClaimed.getOrDefault(mod, List.of());
                    AutoPlan.Reason blocked = blockedReason(member, hub, handBuilt, sourced);
                    AutoPlan.Reason off = hubOff;
                    if (off == null && claim.kind() == AutoPlan.ClaimKind.SAME_MOD && !sameModOn) {
                        off = AutoPlan.Reason.SAME_MOD_OFF;
                    }
                    AutoPlan.Verdict verdict;
                    if (blocked != null) {
                        verdict = new AutoPlan.Verdict(AutoPlan.VerdictKind.BLOCKED, hub, blocked, planClaim, also);
                    } else if (off != null) {
                        verdict = new AutoPlan.Verdict(AutoPlan.VerdictKind.OFF, hub, off, planClaim, also);
                    } else {
                        verdict = new AutoPlan.Verdict(AutoPlan.VerdictKind.FOLD, hub, null, planClaim, also);
                    }
                    verdicts.put(member, verdict);
                }
                hubs.add(new AutoPlan.Hub(host, hub, kind,
                        hubOff == null ? AutoPlan.HubState.ACTIVE : AutoPlan.HubState.OFF, hubOff,
                        List.copyOf(members), pickOrderByMod.get(host), handBuilt, in.userRoutesInto(hub)));
            }
        }

        Set<String> candidateNamespaces = new LinkedHashSet<>();
        for (Map.Entry<String, List<TabInfo>> e : byNamespace.entrySet()) {
            if (e.getValue().size() >= 2 || winners.containsKey(e.getKey())
                    || profiles.profile(e.getKey()) != null || dependents.containsKey(e.getKey())) {
                candidateNamespaces.add(e.getKey());
            }
        }

        List<AutoPlan.Discovered> discovered = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : dependents.entrySet()) {
            boolean hosting = in.discovery() && !in.classic() && hubTabByMod.containsKey(e.getKey());
            discovered.add(new AutoPlan.Discovered(e.getKey(), List.copyOf(e.getValue()), hosting));
        }

        List<String> legacyEdges = new ArrayList<>();
        for (String mod : byNamespace.keySet()) {
            ModInfo info = in.mod(mod);
            for (String target : info.legacyKeyed()) {
                legacyEdges.add(mod + " -> " + target);
            }
        }

        return new AutoPlan(hubs, verdicts, candidateNamespaces, hubCandidateTabs, discovered, legacyEdges, 0L,
                false);
    }

    // Picking winners and hubs
    private void pickWinners(Map<String, List<Claim>> curatedClaims, Map<String, List<String>> dependents,
            Set<String> discoveredBases, Set<String> noHub, Map<String, Claim> winners,
            Map<String, List<String>> alsoClaimed) {
        for (String mod : byNamespace.keySet()) {
            List<Claim> family = new ArrayList<>();
            for (Claim claim : curatedClaims.get(mod)) {
                if (!noHub.contains(claim.base())) {
                    family.add(claim);
                }
            }
            List<Claim> discovered = new ArrayList<>();
            for (String base : discoveredBases) {
                if (!base.equals(mod) && !noHub.contains(base) && dependents.get(base).contains(mod)) {
                    discovered.add(new Claim(AutoPlan.ClaimKind.REQUIRED, base, null, Integer.MAX_VALUE, true));
                }
            }
            discovered.sort(Comparator.comparing(Claim::base));
            Claim winner = null;
            if (!family.isEmpty()) {
                winner = family.get(0);
            } else if (byNamespace.get(mod).size() >= 2 && !noHub.contains(mod)) {
                winner = new Claim(AutoPlan.ClaimKind.SAME_MOD, mod, null, 0, false);
            } else if (!discovered.isEmpty()) {
                winner = discovered.get(0);
            }
            if (winner == null) {
                continue;
            }
            winners.put(mod, winner);
            List<String> others = new ArrayList<>();
            for (Claim claim : curatedClaims.get(mod)) {
                if (!claim.base().equals(winner.base())) {
                    others.add(claim.base());
                }
            }
            for (Claim claim : discovered) {
                if (!claim.base().equals(winner.base()) && !others.contains(claim.base())) {
                    others.add(claim.base());
                }
            }
            alsoClaimed.put(mod, List.copyOf(others));
        }
    }

    private void pickHubs(Map<String, Claim> winners, Map<String, String> hubTabByMod,
            Map<String, List<String>> pickOrderByMod, Set<String> hubCandidateTabs) {
        Set<String> hostMods = new LinkedHashSet<>();
        for (Claim winner : winners.values()) {
            hostMods.add(winner.base());
        }
        for (String host : hostMods) {
            if (!byNamespace.containsKey(host)) {
                continue;
            }
            Claim own = winners.get(host);
            if (own != null && !own.base().equals(host)) {
                continue;
            }
            List<TabInfo> candidates = new ArrayList<>();
            for (TabInfo tab : byNamespace.get(host)) {
                hubCandidateTabs.add(tab.id());
                if (hubEligible(tab.id())) {
                    candidates.add(tab);
                }
            }
            if (candidates.isEmpty()) {
                continue;
            }
            List<String> order = pickOrder(host, candidates);
            String picked = in.hubPick(host);
            hubTabByMod.put(host, picked != null && order.contains(picked) ? picked : order.get(0));
            pickOrderByMod.put(host, order);
        }
    }

    // Claims and eligibility
    private record Claim(AutoPlan.ClaimKind kind, String base, String keyword, int priority, boolean discovered) {}

    private boolean neverClaimed(TabInfo tab) {
        return !tab.category() || NEVER_CLAIMED_NAMESPACES.contains(tab.namespace())
                || in.legacyOwned(tab.id()) || in.outsideLane(tab.id());
    }

    private int indexOf(String tabId) {
        return registryIndex.getOrDefault(tabId, Integer.MAX_VALUE);
    }

    // Curated claims
    private List<Claim> curatedClaimsFor(String mod) {
        ModInfo info = in.mod(mod);
        List<Claim> out = new ArrayList<>();
        for (ProfileSet.Profile profile : profiles.profiles().values()) {
            String base = profile.base();
            if (base.equals(mod) || in.mod(base) == null || mutual(mod, base)) {
                continue;
            }
            Dep dep = info.deps().get(base);
            if (dep == Dep.REQUIRED) {
                out.add(new Claim(AutoPlan.ClaimKind.REQUIRED, base, null, profile.priority(), false));
            } else if (dep == Dep.OPTIONAL) {
                String keyword = keywordMatch(profile.keywords(), info);
                if (keyword != null) {
                    out.add(new Claim(AutoPlan.ClaimKind.KEYWORD, base, keyword, profile.priority(), false));
                }
            }
        }
        out.sort(Comparator.comparingInt((Claim c) -> c.kind() == AutoPlan.ClaimKind.REQUIRED ? 0 : 1)
                .thenComparingInt(Claim::priority)
                .thenComparing(Claim::base));
        return out;
    }

    private boolean mutual(String mod, String base) {
        ModInfo baseInfo = in.mod(base);
        return baseInfo != null && baseInfo.deps().containsKey(mod);
    }

    // Keyword matching
    static String keywordMatch(List<String> keywords, ModInfo mod) {
        if (keywords.isEmpty()) {
            return null;
        }
        Set<String> words = new HashSet<>();
        String name = mod.displayName() == null ? "" : mod.displayName().toLowerCase(Locale.ROOT);
        for (String word : name.split("[^\\p{L}]+")) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        String id = mod.id().toLowerCase(Locale.ROOT);
        for (String part : id.split("[_-]+")) {
            if (!part.isEmpty()) {
                words.add(part);
            }
        }
        for (String keyword : keywords) {
            if (words.contains(keyword) || words.contains(keyword + "s") || id.endsWith(keyword)) {
                return keyword;
            }
        }
        return null;
    }

    // Discovering bases
    private Map<String, List<String>> discoverBases() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (String base : byNamespace.keySet()) {
            if (profiles.profile(base) != null || DISCOVERY_DENY.contains(base) || in.legacyOwnedMod(base)) {
                continue;
            }
            List<String> requiring = new ArrayList<>();
            for (String mod : byNamespace.keySet()) {
                if (mod.equals(base) || mutual(mod, base) || in.mod(mod).deps().get(base) != Dep.REQUIRED) {
                    continue;
                }
                for (TabInfo tab : byNamespace.get(mod)) {
                    if (memberEligible(tab.id(), null)) {
                        requiring.add(mod);
                        break;
                    }
                }
            }
            if (requiring.size() >= 2) {
                out.put(base, requiring);
            }
        }
        return out;
    }

    // Eligibility checks
    private boolean memberEligible(String tabId, String hub) {
        if (in.askedForByName(tabId) || in.foldsOnRequest(tabId) || in.foreignFts(tabId)
                || layouts.containsKey(tabId) || in.legacyParentSources().contains(tabId)) {
            return false;
        }
        Set<String> owners = sourcedBy.getOrDefault(tabId, Set.of());
        for (String owner : owners) {
            if (!owner.equals(hub)) {
                return false;
            }
        }
        return true;
    }

    private boolean hubEligible(String tabId) {
        if (!sourcedBy.getOrDefault(tabId, Set.of()).isEmpty() || in.foreignFts(tabId)) {
            return false;
        }
        return !in.forceExcluded(tabId) && !in.captureFailed(tabId) && !in.builtinExcluded(tabId)
                && !in.selfBuiltHubs().contains(tabId) && !in.deadHubs().contains(tabId);
    }

    // Blocked and off reasons
    private AutoPlan.Reason blockedReason(String member, String hub, boolean handBuilt, Set<String> sourced) {
        if (in.foreignFts(member)) {
            return AutoPlan.Reason.DRAWS_OWN_SECTIONS;
        }
        if (!memberEligible(member, hub)) {
            return AutoPlan.Reason.OWN_LAYOUT;
        }
        if (handBuilt && !sourced.contains(member)) {
            return AutoPlan.Reason.HAND_BUILT;
        }
        return null;
    }

    private boolean handBuilt(String hub, List<String> claims) {
        LayoutInfo layout = layouts.get(hub);
        if (layout == null) {
            return false;
        }
        Set<String> claimed = new HashSet<>(claims);
        for (String source : layout.sectionSources()) {
            if (source == null) {
                return true;
            }
            if (!source.equals(hub) && tabById.containsKey(source) && !claimed.contains(source)) {
                return true;
            }
        }
        return false;
    }

    private AutoPlan.Reason hubOffReason(String mod) {
        Boolean override = in.hubOverride(mod);
        if (override != null) {
            return override ? null : AutoPlan.Reason.HUB_OFF;
        }
        return in.packOn(mod) ? null : AutoPlan.Reason.PACK_OFF;
    }

    // Hub ordering
    private List<String> pickOrder(String mod, List<TabInfo> candidates) {
        ModInfo info = in.mod(mod);
        String displayName = info == null || info.displayName() == null ? "" : info.displayName().trim();
        String seed = profiles.sameModHubs().get(mod);
        ProfileSet.Profile profile = profiles.profile(mod);
        if (seed == null && profile != null) {
            seed = profile.hub();
        }
        Map<String, Integer> inbound = in.inboundRoutes();
        Set<String> extra = in.extraMainSections();
        String strippedNamespace = strip(mod);
        Map<String, int[]> rank = new HashMap<>();
        for (TabInfo tab : candidates) {
            String id = tab.id();
            LayoutInfo layout = layouts.get(id);
            boolean usedAsHub = inbound.containsKey(id) || extra.contains(id)
                    || (layout != null && !layout.custom() && (layout.hasSections() || layout.nameOnly()));
            int[] key;
            if (usedAsHub) {
                key = new int[] { 0, -inbound.getOrDefault(id, 0) };
            } else if (id.equals(seed)) {
                key = new int[] { 1, 0 };
            } else if (!displayName.isEmpty() && tab.title() != null
                    && tab.title().trim().equalsIgnoreCase(displayName)) {
                key = new int[] { 2, 0 };
            } else if (strip(tab.path()).equals(strippedNamespace)) {
                key = new int[] { 3, 0 };
            } else if (MAIN_PATHS.contains(tab.path())) {
                key = new int[] { 4, MAIN_PATHS.indexOf(tab.path()) };
            } else {
                key = new int[] { 5, 0 };
            }
            rank.put(id, key);
        }
        List<String> order = new ArrayList<>();
        for (TabInfo tab : candidates) {
            order.add(tab.id());
        }
        order.sort(Comparator.<String>comparingInt(id -> rank.get(id)[0])
                .thenComparingInt(id -> rank.get(id)[1])
                .thenComparingInt(this::indexOf));
        return List.copyOf(order);
    }

    // Helpers
    private static String strip(String text) {
        return text.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
    }
}
