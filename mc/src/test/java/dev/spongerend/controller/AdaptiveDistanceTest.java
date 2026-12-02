package dev.spongerend.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AdaptiveDistanceTest {
    @Test
    void dropsOneChunkAfterThreeSecondsBelowTarget() {
        AdaptiveDistance a = new AdaptiveDistance();
        int rd = 8;
        for (int i = 0; i < 59; i++) {
            rd = a.tick(40, 60, rd, 4, 8);
        }
        assertEquals(8, rd);
        assertEquals(7, a.tick(40, 60, rd, 4, 8));
    }

    @Test
    void climbsBackAfterFiveSecondsAboveTarget() {
        AdaptiveDistance a = new AdaptiveDistance();
        int rd = 6;
        for (int i = 0; i < 99; i++) {
            rd = a.tick(120, 60, rd, 4, 8);
        }
        assertEquals(6, rd);
        assertEquals(7, a.tick(120, 60, rd, 4, 8));
    }

    @Test
    void respectsFloorAndCeiling() {
        AdaptiveDistance a = new AdaptiveDistance();
        int rd = 4;
        for (int i = 0; i < 200; i++) {
            rd = a.tick(20, 60, rd, 4, 8);
        }
        assertEquals(4, rd);
        rd = 8;
        for (int i = 0; i < 300; i++) {
            rd = a.tick(120, 60, rd, 4, 8);
        }
        assertEquals(8, rd);
    }

    @Test
    void neutralZoneResetsHysteresis() {
        AdaptiveDistance a = new AdaptiveDistance();
        for (int i = 0; i < 50; i++) {
            a.tick(40, 60, 8, 4, 8);
        }
        a.tick(60, 60, 8, 4, 8);
        for (int i = 0; i < 50; i++) {
            assertEquals(8, a.tick(40, 60, 8, 4, 8));
        }
    }
}
