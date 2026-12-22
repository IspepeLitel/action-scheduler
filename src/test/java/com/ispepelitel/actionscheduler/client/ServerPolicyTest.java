package com.ispepelitel.actionscheduler.client;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Modrinth rules: aim assist and automated combat need the server's opt-in outside single player. */
class ServerPolicyTest {
    @Test
    void combatAndAimAreOptInOnServers() {
        Set<String> none = Set.of();
        assertTrue(ServerPolicy.decide("combat", true, none, none), "single player: allowed");
        assertTrue(ServerPolicy.decide("aim", true, none, none));
        assertFalse(ServerPolicy.decide("combat", false, none, none), "a server must opt in");
        assertFalse(ServerPolicy.decide("aim", false, none, none));
        assertTrue(ServerPolicy.decide("combat", false, none, Set.of("combat")), "+combat from the server");
        assertFalse(ServerPolicy.decide("aim", false, none, Set.of("combat")));
    }

    @Test
    void otherFeaturesAreOnUntilTheServerTurnsThemOff() {
        Set<String> none = Set.of();
        assertTrue(ServerPolicy.decide("containers", false, none, none));
        assertTrue(ServerPolicy.decide("chat", false, none, none));
        assertFalse(ServerPolicy.decide("chat", false, Set.of("chat"), none));
        assertFalse(ServerPolicy.decide("movement", true, Set.of("scripts"), none), "scripts turns everything off");
        assertFalse(ServerPolicy.decide("combat", false, Set.of("combat"), Set.of("combat")), "off wins over on");
        assertTrue(ServerPolicy.decide(null, false, none, none));
    }
}
