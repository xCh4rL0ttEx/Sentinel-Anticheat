package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import static info.xcharlottex.sentinelanticheat.WaterWalk.Place.AIR;
import static info.xcharlottex.sentinelanticheat.WaterWalk.Place.GROUND;
import static info.xcharlottex.sentinelanticheat.WaterWalk.Place.IN_LIQUID;
import static info.xcharlottex.sentinelanticheat.WaterWalk.Place.ON_TOP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaterWalkTest {

    // the top of the water, and the top of the block it's in
    private static final double WATER = 62.888;
    private static final double BLOCK = 63;

    private static WaterWalk.Place place(double y) {
        return y < WATER ? IN_LIQUID : y - 0.2 < BLOCK ? ON_TOP : AIR;
    }

    @Test
    void standingStillCounts() {
        WaterWalk walk = new WaterWalk();
        int caught = 0;
        for (int i = 0; i < 40; i++) if (walk.tick(ON_TOP, BLOCK)) caught++;
        assertEquals(2, caught);
    }

    @Test
    void bobbingDoesNotReset() {
        WaterWalk walk = new WaterWalk();
        int caught = 0;
        for (int i = 0; i < 40; i++) if (walk.tick(ON_TOP, BLOCK + (i % 2 == 0 ? 0.05 : -0.05))) caught++;
        assertEquals(2, caught);
    }

    @Test
    void jumpingOnWaterCounts() {
        WaterWalk walk = new WaterWalk();
        int caught = 0;
        double y = BLOCK;
        double speed = 0;
        for (int i = 0; i < 80; i++) {
            if (walk.tick(place(y), y)) caught++;
            if (y <= BLOCK) speed = 0.42;
            y = Math.max(BLOCK, y + speed);
            speed = (speed - 0.08) * 0.98;
        }
        assertTrue(caught >= 2, "caught " + caught);
    }

    // holding jump in deep water, like anyone keeping afloat
    @Test
    void floatingIsFine() {
        WaterWalk walk = new WaterWalk();
        double y = 61;
        double speed = 0;
        for (int i = 0; i < 2000; i++) {
            assertEquals(false, walk.tick(place(y), y), "tick " + i);
            if (y < WATER) speed += 0.04;
            y += speed;
            speed = y < WATER ? speed * 0.8 - 0.005 : (speed - 0.08) * 0.98;
        }
    }

    @Test
    void slowFallingSwimmersAreFine() {
        WaterWalk walk = new WaterWalk();
        double y = 61;
        double speed = 0;
        for (int i = 0; i < 2000; i++) {
            assertEquals(false, walk.tick(place(y), y, true), "tick " + i);
            if (y < WATER) speed += 0.04;
            y += speed;
            double gravity = speed <= 0 ? 0.01 : 0.08;
            speed = y < WATER ? speed * 0.8 - 0.005 : (speed - gravity) * 0.98;
        }
    }

    @Test
    void slowFallingDoesNotHideIt() {
        WaterWalk walk = new WaterWalk();
        int caught = 0;
        for (int i = 0; i < 40; i++) if (walk.tick(ON_TOP, BLOCK, true)) caught++;
        assertEquals(2, caught);
    }

    @Test
    void jumpingInAndOverIsFine() {
        WaterWalk walk = new WaterWalk();
        for (int i = 0; i < 200; i++) {
            assertEquals(false, walk.tick(GROUND, 64));
            assertEquals(false, walk.tick(AIR, 64.4));
            assertEquals(false, walk.tick(ON_TOP, 63.1));
            for (int t = 0; t < 10; t++) assertEquals(false, walk.tick(IN_LIQUID, 62));
            // popping out of a bubble column
            assertEquals(false, walk.tick(ON_TOP, 63.1));
            assertEquals(false, walk.tick(AIR, 63.9));
        }
    }
}
