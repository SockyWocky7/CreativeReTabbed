package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ItemShakeTest {
    private static final int FLOOR = 200;

    private enum Kind { SLIME, FEATHER, STONE }

    private static ItemShake.Loose loose(Kind kind, float x, float y) {
        ItemShake.Loose loose = new ItemShake.Loose();
        loose.x = loose.px = x;
        loose.y = loose.py = y;
        loose.slime = kind == Kind.SLIME;
        loose.feather = kind == Kind.FEATHER;
        return loose;
    }

    private static ItemShake drop(Kind kind) {
        ItemShake shake = new ItemShake();
        shake.piles.add(new ArrayList<>(List.of(loose(kind, 100, 48))));
        return shake;
    }

    private static final List<ItemShake.Pane> PANES = List.of(new ItemShake.Pane(List.of(), 0, 0, 200, FLOOR));

    private static int fall(ItemShake shake) {
        ItemShake.Loose loose = shake.piles.getFirst().getFirst();
        for (int i = 1; i < 5000; i++) {
            shake.step(PANES);
            if (loose.touching) {
                return i;
            }
        }
        throw new AssertionError("never landed");
    }

    private static float rebound(Kind kind) {
        ItemShake shake = drop(kind);
        ItemShake.Loose loose = shake.piles.getFirst().getFirst();
        fall(shake);
        float floor = loose.y;
        float top = floor;
        for (int i = 0; i < 300; i++) {
            shake.step(PANES);
            top = Math.min(top, loose.y);
        }
        return floor - top;
    }

    @Test
    void slimeBouncesAndStoneDoesNot() {
        float slime = rebound(Kind.SLIME);
        float stone = rebound(Kind.STONE);
        System.out.println("rebound slime " + slime + " stone " + stone);
        assertTrue(slime > 60 && slime < 145, "slime " + slime);
        assertTrue(stone < 20, "stone " + stone);
    }

    @Test
    void feathersDriftDown() {
        int feather = fall(drop(Kind.FEATHER));
        int stone = fall(drop(Kind.STONE));
        System.out.println("fall feather " + feather * ItemShake.STEP + "s stone " + stone * ItemShake.STEP + "s");
        assertTrue(feather > stone * 4);
    }

    @Test
    void pileWithSlimeAndFeathersSettles() {
        List<ItemShake.Loose> pile = new ArrayList<>();
        for (int i = 0; i < 90; i++) {
            Kind kind = i % 5 == 0 ? Kind.SLIME : i % 7 == 0 ? Kind.FEATHER : Kind.STONE;
            pile.add(loose(kind, i % 10 * 18 + 8, i / 10 * 18 + 8));
        }
        ItemShake shake = new ItemShake();
        shake.piles.add(pile);
        shake.kick();
        for (int i = 0; i < 120 * 12; i++) {
            shake.step(PANES);
        }
        float total = 0;
        for (ItemShake.Loose loose : shake.piles.getFirst()) {
            assertTrue(Float.isFinite(loose.x) && loose.x >= 0 && loose.x <= 200 && loose.y <= FLOOR);
            total += (float) Math.hypot(loose.x - loose.px, loose.y - loose.py) / ItemShake.STEP;
        }
        System.out.println("average speed after 12s " + total / 90);
        assertTrue(total / 90 < 15, "still moving at " + total / 90);
    }
}
