package com.sockywocky.creativeretabbed.autocombine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AutoPlan {

    // Types
    public enum HubKind { SAME_MOD, CURATED, DISCOVERED }

    public enum ClaimKind { REQUIRED, KEYWORD, SAME_MOD }

    public enum VerdictKind { FOLD, OFF, BLOCKED }

    public enum Reason { HUB_OFF, PACK_OFF, SAME_MOD_OFF, HAND_BUILT, OWN_LAYOUT, DRAWS_OWN_SECTIONS, UNAVAILABLE }

    public enum HubState { ACTIVE, OFF, DEMOTED }

    public record Claim(ClaimKind kind, String base, String keyword) {}

    public record Verdict(VerdictKind kind, String hub, Reason reason, Claim claim, List<String> alsoClaimedBy) {

        public boolean isFold() {
            return kind == VerdictKind.FOLD;
        }

        Verdict blocked(Reason why) {
            return new Verdict(VerdictKind.BLOCKED, hub, why, claim, alsoClaimedBy);
        }
    }

    public record Hub(String modId, String tabId, HubKind kind, HubState state, Reason offReason,
            List<String> members, List<String> pickCandidates, boolean handBuilt, int placedByYou) {

        Hub demoted() {
            return new Hub(modId, tabId, kind, HubState.DEMOTED, Reason.UNAVAILABLE, members, pickCandidates,
                    handBuilt, placedByYou);
        }
    }

    public record Discovered(String modId, List<String> dependents, boolean hosting) {}

    // Constants
    public static final AutoPlan EMPTY = new AutoPlan(List.of(), Map.of(), Set.of(), Set.of(), List.of(),
            List.of(), 0L, false);

    // State
    private final List<Hub> hubs;
    private final Map<String, Hub> hubByMod = new LinkedHashMap<>();
    private final Map<String, Hub> hubByTab = new LinkedHashMap<>();
    private final Map<String, Verdict> verdicts;
    private final Set<String> candidateNamespaces;
    private final Set<String> hubCandidateTabs;
    private final List<Discovered> discovered;
    private final List<String> legacyKeyedEdges;
    private final long fingerprint;
    private final boolean withLevel;

    // Construction
    AutoPlan(List<Hub> hubs, Map<String, Verdict> verdicts, Set<String> candidateNamespaces,
            Set<String> hubCandidateTabs, List<Discovered> discovered, List<String> legacyKeyedEdges,
            long fingerprint, boolean withLevel) {
        this.hubs = List.copyOf(hubs);
        for (Hub hub : this.hubs) {
            hubByMod.put(hub.modId(), hub);
            hubByTab.put(hub.tabId(), hub);
        }
        this.verdicts = Collections.unmodifiableMap(new LinkedHashMap<>(verdicts));
        this.candidateNamespaces = Set.copyOf(candidateNamespaces);
        this.hubCandidateTabs = Set.copyOf(hubCandidateTabs);
        this.discovered = List.copyOf(discovered);
        this.legacyKeyedEdges = List.copyOf(legacyKeyedEdges);
        this.fingerprint = fingerprint;
        this.withLevel = withLevel;
    }

    // Hub queries
    public List<Hub> hubs() {
        return hubs;
    }

    public Hub hubForMod(String modId) {
        return hubByMod.get(modId);
    }

    public Hub hubAt(String tabId) {
        return hubByTab.get(tabId);
    }

    public boolean isHub(String tabId) {
        return hubByTab.containsKey(tabId);
    }

    // Verdict queries
    public Verdict verdict(String tabId) {
        return verdicts.get(tabId);
    }

    public Map<String, Verdict> verdicts() {
        return verdicts;
    }

    public String claimedHub(String tabId) {
        Verdict verdict = verdicts.get(tabId);
        return verdict == null ? null : verdict.hub();
    }

    public boolean claims(String tabId) {
        return verdicts.containsKey(tabId);
    }

    public boolean hasFold() {
        for (Verdict verdict : verdicts.values()) {
            if (verdict.isFold()) {
                return true;
            }
        }
        return false;
    }

    public boolean isEmpty() {
        return hubs.isEmpty() && verdicts.isEmpty();
    }

    // Fold queries
    public List<String> foldMembers(String hubTab) {
        List<String> out = new ArrayList<>();
        Hub hub = hubByTab.get(hubTab);
        if (hub == null || hub.state() != HubState.ACTIVE) {
            return out;
        }
        for (String member : hub.members()) {
            Verdict verdict = verdicts.get(member);
            if (verdict != null && verdict.isFold()) {
                out.add(member);
            }
        }
        return out;
    }

    // Plan data
    public Set<String> candidateNamespaces() {
        return candidateNamespaces;
    }

    public Set<String> hubCandidateTabs() {
        return hubCandidateTabs;
    }

    public List<Discovered> discovered() {
        return discovered;
    }

    public List<String> legacyKeyedEdges() {
        return legacyKeyedEdges;
    }

    public long fingerprint() {
        return fingerprint;
    }

    public boolean withLevel() {
        return withLevel;
    }

    // Derived plans
    public AutoPlan withMeta(long newFingerprint, boolean newWithLevel) {
        return new AutoPlan(hubs, verdicts, candidateNamespaces, hubCandidateTabs, discovered, legacyKeyedEdges,
                newFingerprint, newWithLevel);
    }

    public AutoPlan settled(Set<String> unavailableMembers, Set<String> demotedHubs) {
        if (unavailableMembers.isEmpty() && demotedHubs.isEmpty()) {
            return this;
        }
        Set<String> unavailable = new LinkedHashSet<>(unavailableMembers);
        List<Hub> newHubs = new ArrayList<>(hubs.size());
        for (Hub hub : hubs) {
            if (demotedHubs.contains(hub.tabId()) && hub.state() == HubState.ACTIVE) {
                newHubs.add(hub.demoted());
                for (String member : hub.members()) {
                    Verdict verdict = verdicts.get(member);
                    if (verdict != null && verdict.isFold()) {
                        unavailable.add(member);
                    }
                }
            } else {
                newHubs.add(hub);
            }
        }
        Map<String, Verdict> newVerdicts = new LinkedHashMap<>(verdicts);
        for (String member : unavailable) {
            Verdict verdict = newVerdicts.get(member);
            if (verdict != null && verdict.isFold()) {
                newVerdicts.put(member, verdict.blocked(Reason.UNAVAILABLE));
            }
        }
        return new AutoPlan(newHubs, newVerdicts, candidateNamespaces, hubCandidateTabs, discovered,
                legacyKeyedEdges, fingerprint, withLevel);
    }
}
