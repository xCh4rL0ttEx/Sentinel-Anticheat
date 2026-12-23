package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForcesTest {

    // the most a sprinting player can average over 10 moves before it's a strike
    private static final double LIMIT = 0.52;

    /** Highest 10 move average while lunging in the air every so many ticks. */
    private static double fastest(int level, int every, boolean jabs, int lateTicks) {
        LungeBoost boost = new LungeBoost();
        double[] moves = new double[200];
        double[] push = new double[240];
        double speed = 0.28;
        double most = 0;
        for (int i = 0; i < 200; i++) {
            long now = 10_000 + i * 50L;
            if (i % every == 0) {
                push[i + lateTicks] = 0.458 * level;
                if (jabs) boost.push(level, now, lateTicks * 50L);
            }
            speed += push[i];
            moves[i] = boost.without(speed, now);
            speed = speed * 0.91 + 0.026;
            if (i < 9) continue;
            double sum = 0;
            for (int j = i - 9; j <= i; j++) sum += moves[j];
            most = Math.max(most, sum / 10);
        }
        return most;
    }

    @Test
    void lungingIsAllowed() {
        for (int level = 1; level <= 3; level++) {
            for (int late = 0; late <= 5; late++) {
                assertTrue(fastest(level, 20, true, late) < LIMIT, level + " " + late);
                assertTrue(fastest(level, 5, true, late) < LIMIT, "swapping " + level + " " + late);
            }
        }
        // the same speed with no jab is still caught
        assertTrue(fastest(3, 20, false, 0) > LIMIT);
    }

    @Test
    void totemTimingAllowsForPing() {
        // already on its way when the totem popped
        assertEquals(null, FairPlay.reaction(40, 200));
        // straight after seeing it, which nobody can do
        assertEquals(10L, FairPlay.reaction(210, 200));
        assertEquals(300L, FairPlay.reaction(350, 50));
    }

    @Test
    void steppingDownIsARealFall() {
        assertTrue(FairPlay.steppedDown(63.92, 64));
        // the usual criticals hack hops
        assertFalse(FairPlay.steppedDown(64.0625, 64));
        assertFalse(FairPlay.steppedDown(64, 64));
    }

    @Test
    void jumpHeights() {
        assertEquals(1.25, Jumps.height(0.42), 0.01);
        // Jump Boost 2, then 10
        assertEquals(2.52, Jumps.height(0.62), 0.05);
        assertTrue(Jumps.height(1.42) > 9);
    }

    @Test
    void lungeWearsOff() {
        LungeBoost boost = new LungeBoost();
        boost.push(3, 10_000, 0);
        double left = 0;
        for (int i = 0; i < 80; i++) left = boost.without(1.1, 10_000 + i * 50L);
        assertTrue(left > 1.0);
    }

    @Test
    void realFallsMatch() {
        FallTracker fall = new FallTracker();
        fall.tick(100, 0);
        double y = 100;
        for (int i = 1; i <= 10; i++) {
            y -= i * 0.3;
            fall.tick(y, 100 - y);
        }
        assertEquals(100 - y + 2, fall.real(y - 2), 0.001);
        fall.tick(y, 0);
        assertEquals(0, fall.real(y), 0.001);
    }

    @Test
    void fakeFallsDoNotShow() {
        FallTracker fall = new FallTracker();
        // up 20 and back down inside one tick
        for (int i = 0; i < 20; i++) fall.tick(64, 0);
        assertEquals(0, fall.real(64), 0.001);
        fall.tick(64, 20);
        assertEquals(0, fall.real(64), 0.001);
    }

    private static int caught(double jump, double hover, int ticks) {
        AirTime air = new AirTime();
        double y = 100;
        double speed = jump;
        int caught = 0;
        for (int i = 0; i < ticks; i++) {
            if (i % 2 == 0 && air.tick(false, y, 2, 40)) caught++;
            y += Double.isNaN(hover) ? speed : hover;
            speed = (speed - 0.08) * 0.98;
        }
        return caught;
    }

    @Test
    void horsesCanJumpAndFall() {
        for (double jump = 0; jump <= 1.4; jump += 0.1) assertEquals(0, caught(jump, Double.NaN, 200), "jump " + jump);
    }

    private static int caughtSlowFalling(double jump, boolean hovers) {
        AirTime air = new AirTime();
        double y = 100;
        double speed = jump;
        int caught = 0;
        for (int i = 0; i < 200; i++) {
            if (i % 2 == 0 && air.tick(false, y, 2, 40, AirTime.SLOW_DROP)) caught++;
            if (hovers) continue;
            y += speed;
            speed = (speed - (speed <= 0 ? 0.01 : 0.08)) * 0.98;
        }
        return caught;
    }

    @Test
    void slowFallingHorses() {
        for (double jump = 0; jump <= 1.4; jump += 0.1) assertEquals(0, caughtSlowFalling(jump, false), "jump " + jump);
        assertTrue(caughtSlowFalling(0, true) >= 2);
    }

    @Test
    void flyingHorsesAreCaught() {
        assertTrue(caught(0, 0, 100) >= 2);
        assertTrue(caught(0, 0.5, 100) >= 2);
        // sinking slowly to look like falling
        assertTrue(caught(0, -0.1, 100) >= 2);
        AirTime air = new AirTime();
        for (int i = 0; i < 200; i++) assertFalse(air.tick(true, 64, 2, 40));
    }
}
