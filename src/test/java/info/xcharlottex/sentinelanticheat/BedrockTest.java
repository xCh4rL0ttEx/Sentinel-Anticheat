package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockTest {

    @Test
    void looseSkipsMovementChecksThatMisfire() {
        assertFalse(Bedrock.allowed(Bedrock.Mode.LOOSE, false, Check.TIMER));
        assertFalse(Bedrock.allowed(Bedrock.Mode.LOOSE, false, Check.VELOCITY));
        assertTrue(Bedrock.allowed(Bedrock.Mode.LOOSE, false, Check.FLY));
        assertTrue(Bedrock.allowed(Bedrock.Mode.LOOSE, false, Check.REACH));
    }

    @Test
    void touchPlayersSkipAimChecks() {
        assertFalse(Bedrock.allowed(Bedrock.Mode.LOOSE, true, Check.SCAFFOLD));
        assertTrue(Bedrock.allowed(Bedrock.Mode.LOOSE, false, Check.SCAFFOLD));
    }

    @Test
    void offAndFullDoWhatTheySay() {
        assertFalse(Bedrock.allowed(Bedrock.Mode.OFF, false, Check.FLY));
        assertTrue(Bedrock.allowed(Bedrock.Mode.FULL, true, Check.TIMER));
    }

    @Test
    void unknownModesFallBackToLoose() {
        assertEquals(Bedrock.Mode.LOOSE, Bedrock.Mode.from("banana"));
        assertEquals(Bedrock.Mode.OFF, Bedrock.Mode.from("Off"));
    }
}
