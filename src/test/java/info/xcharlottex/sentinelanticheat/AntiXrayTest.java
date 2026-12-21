package info.xcharlottex.sentinelanticheat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AntiXrayTest {

    private static final String P = AntiXray.PATH;

    @Test
    void hideModeUsesEngineOne() {
        YamlConfiguration yaml = new YamlConfiguration();
        AntiXray.write(yaml, AntiXray.Mode.HIDE, false);
        assertTrue(yaml.getBoolean(P + "enabled"));
        assertEquals(1, yaml.getInt(P + "engine-mode"));
        assertEquals(64, yaml.getInt(P + "max-block-height"));
        assertTrue(yaml.getStringList(P + "hidden-blocks").contains("diamond_ore"));
    }

    @Test
    void netherGetsNetherOres() {
        YamlConfiguration yaml = new YamlConfiguration();
        AntiXray.write(yaml, AntiXray.Mode.FAKE, true);
        assertEquals(2, yaml.getInt(P + "engine-mode"));
        assertEquals(128, yaml.getInt(P + "max-block-height"));
        assertTrue(yaml.getStringList(P + "hidden-blocks").contains("ancient_debris"));
        assertTrue(yaml.getStringList(P + "replacement-blocks").contains("netherrack"));
    }

    @Test
    void offOnlyTurnsItOff() {
        YamlConfiguration yaml = new YamlConfiguration();
        AntiXray.write(yaml, AntiXray.Mode.FAKE, false);
        AntiXray.write(yaml, AntiXray.Mode.OFF, false);
        assertFalse(yaml.getBoolean(P + "enabled"));
        assertEquals(2, yaml.getInt(P + "engine-mode"));
    }

    @Test
    void modesReadBack() {
        assertEquals(AntiXray.Mode.OFF, AntiXray.Mode.of(false, 2));
        assertEquals(AntiXray.Mode.HIDE, AntiXray.Mode.of(true, 1));
        assertEquals(AntiXray.Mode.FAKE, AntiXray.Mode.of(true, 2));
        assertEquals(AntiXray.Mode.LAYERED, AntiXray.Mode.of(true, 3));
    }

    @Test
    void layeredUsesEngineThreeWithFakeOres() {
        YamlConfiguration yaml = new YamlConfiguration();
        AntiXray.write(yaml, AntiXray.Mode.LAYERED, false);
        assertEquals(3, yaml.getInt(P + "engine-mode"));
        assertTrue(yaml.getStringList(P + "hidden-blocks").contains("air"));
    }
}
