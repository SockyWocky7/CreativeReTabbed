package com.sockywocky.creativeretabbed;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ReTabbedClientTest {
    @Test
    void warnsOnlyAfterFinalFailure() {
        assertFalse(ReTabbedClient.shouldWarnPlayer(false, false));
        assertFalse(ReTabbedClient.shouldWarnPlayer(true, false));
        assertFalse(ReTabbedClient.shouldWarnPlayer(true, true));
        assertTrue(ReTabbedClient.shouldWarnPlayer(false, true));
    }
}
