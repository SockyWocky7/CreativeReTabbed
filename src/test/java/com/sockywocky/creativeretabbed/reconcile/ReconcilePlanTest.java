package com.sockywocky.creativeretabbed.reconcile;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

class ReconcilePlanTest {
    @Test
    void repeatedNewHubItemIsAddedOnce() {
        var section = new ReconcilePlan.SectionInput<String>("hub", List.of("keep"), true, null, true);
        var hub = new ReconcilePlan.Source<>(List.of("keep", "new", "new"), List.of(), true);

        var result = ReconcilePlan.plan(List.of(section), hub, UnaryOperator.identity(), UnaryOperator.identity());

        assertEquals(List.of(List.of("keep", "new")), result.updated());
        assertEquals(List.of(new ReconcilePlan.Change<>("hub", "new")), result.gained());
    }

    @Test
    void repeatedUnplacedHubItemIsReportedOnce() {
        var hub = new ReconcilePlan.Source<>(List.of("new", "new"), List.of(), true);

        var result = ReconcilePlan.plan(List.of(), hub, UnaryOperator.identity(), UnaryOperator.identity());

        assertEquals(List.of("new"), result.unplaced());
        assertEquals(List.of(), result.gained());
    }
}
