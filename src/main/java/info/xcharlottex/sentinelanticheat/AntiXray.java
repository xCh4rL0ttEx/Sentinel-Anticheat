package info.xcharlottex.sentinelanticheat;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Manages Paper's own anti-xray. Paper only reads it on start, so changes need a restart. */
final class AntiXray {

    static final String PATH = "anticheat.anti-xray.";

    /** Off, ores look like stone, hidden areas filled with fake ores, or fake ores in layers. */
    enum Mode {
        OFF("Off"), HIDE("Hide ores"), FAKE("Fake ores"), LAYERED("Layered fake ores");

        final String label;

        Mode(String label) {
            this.label = label;
        }

        static Mode of(boolean enabled, int engine) {
            if (!enabled) return OFF;
            if (engine >= 3) return LAYERED;
            return engine == 2 ? FAKE : HIDE;
        }
    }

    /** How one world is set up: what's running now and what it'll be after a restart. */
    record WorldState(String name, World.Environment environment, Mode now, Mode next) {
    }

    // from Paper's own guide to stopping x-ray
    private static final List<String> OVERWORLD_HIDE = List.of(
            "copper_ore", "deepslate_copper_ore", "raw_copper_block", "gold_ore", "deepslate_gold_ore", "iron_ore",
            "deepslate_iron_ore", "raw_iron_block", "coal_ore", "deepslate_coal_ore", "lapis_ore", "deepslate_lapis_ore",
            "mossy_cobblestone", "obsidian", "chest", "diamond_ore", "deepslate_diamond_ore", "redstone_ore",
            "deepslate_redstone_ore", "clay", "emerald_ore", "deepslate_emerald_ore", "ender_chest");
    private static final List<String> OVERWORLD_HIDE_WITH = List.of("stone", "oak_planks", "deepslate");

    private static final List<String> OVERWORLD_FAKE = List.of(
            "air", "copper_ore", "deepslate_copper_ore", "raw_copper_block", "diamond_ore", "deepslate_diamond_ore",
            "gold_ore", "deepslate_gold_ore", "iron_ore", "deepslate_iron_ore", "raw_iron_block", "lapis_ore",
            "deepslate_lapis_ore", "redstone_ore", "deepslate_redstone_ore");
    private static final List<String> OVERWORLD_FAKE_IN = List.of(
            "chest", "amethyst_block", "andesite", "budding_amethyst", "calcite", "coal_ore", "deepslate_coal_ore",
            "deepslate", "diorite", "dirt", "emerald_ore", "deepslate_emerald_ore", "granite", "gravel", "oak_planks",
            "smooth_basalt", "stone", "tuff");

    private static final List<String> NETHER_HIDE = List.of("ancient_debris", "nether_gold_ore", "nether_quartz_ore");
    private static final List<String> NETHER_HIDE_WITH = List.of("netherrack");

    private static final List<String> NETHER_FAKE = List.of(
            "air", "ancient_debris", "bone_block", "glowstone", "magma_block", "nether_bricks", "nether_gold_ore",
            "nether_quartz_ore", "polished_blackstone_bricks");
    private static final List<String> NETHER_FAKE_IN = List.of("basalt", "blackstone", "gravel", "netherrack", "soul_sand", "soul_soil");

    private final SentinelAnticheat plugin;
    // what Paper loaded when the server started
    private final Map<String, Mode> running = new HashMap<>();

    AntiXray(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    void start() {
        for (World world : protectedWorlds()) running.put(world.getName(), saved(world));
        List<String> off = worlds().stream().filter(w -> w.now() == Mode.OFF).map(WorldState::name).toList();
        if (!off.isEmpty()) {
            plugin.getLogger().warning("Paper's anti-xray is off in " + String.join(", ", off)
                    + ". Turn it on from /sentinel > Anti-Xray to hide ores from x-ray clients.");
        }
    }

    /** The Overworld and Nether worlds. The End has no ores worth hiding. */
    List<World> protectedWorlds() {
        List<World> list = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() == World.Environment.NORMAL || world.getEnvironment() == World.Environment.NETHER) list.add(world);
        }
        return list;
    }

    List<WorldState> worlds() {
        List<WorldState> list = new ArrayList<>();
        for (World world : protectedWorlds()) {
            Mode next = saved(world);
            list.add(new WorldState(world.getName(), world.getEnvironment(), running.getOrDefault(world.getName(), next), next));
        }
        return list;
    }

    /** Whether a restart is needed for saved changes to start working. */
    boolean restartNeeded() {
        return worlds().stream().anyMatch(w -> w.now() != w.next());
    }

    /** Saves the mode for every Overworld and Nether world. Returns false if a file couldn't be written. */
    boolean set(Mode mode) {
        boolean ok = true;
        for (World world : protectedWorlds()) {
            File file = worldFile(world);
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            write(yaml, mode, world.getEnvironment() == World.Environment.NETHER);
            try {
                yaml.save(file);
            } catch (IOException e) {
                plugin.getLogger().warning("Couldn't save anti-xray settings for " + world.getName() + ": " + e.getMessage());
                ok = false;
            }
        }
        return ok;
    }

    static void write(YamlConfiguration yaml, Mode mode, boolean nether) {
        yaml.set(PATH + "enabled", mode != Mode.OFF);
        if (mode == Mode.OFF) return;
        // modes 2 and 3 both use the fake ore lists, 3 places them in layers
        boolean fake = mode == Mode.FAKE || mode == Mode.LAYERED;
        yaml.set(PATH + "engine-mode", mode == Mode.LAYERED ? 3 : fake ? 2 : 1);
        yaml.set(PATH + "max-block-height", nether ? 128 : 64);
        yaml.set(PATH + "update-radius", 2);
        yaml.set(PATH + "lava-obscures", false);
        yaml.set(PATH + "use-permission", false);
        if (nether) {
            yaml.set(PATH + "hidden-blocks", fake ? NETHER_FAKE : NETHER_HIDE);
            yaml.set(PATH + "replacement-blocks", fake ? NETHER_FAKE_IN : NETHER_HIDE_WITH);
        } else {
            yaml.set(PATH + "hidden-blocks", fake ? OVERWORLD_FAKE : OVERWORLD_HIDE);
            yaml.set(PATH + "replacement-blocks", fake ? OVERWORLD_FAKE_IN : OVERWORLD_HIDE_WITH);
        }
    }

    /** What's saved for a world: its own file first, then Paper's defaults. */
    private Mode saved(World world) {
        YamlConfiguration own = YamlConfiguration.loadConfiguration(worldFile(world));
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(defaultsFile());
        boolean enabled = own.isSet(PATH + "enabled") ? own.getBoolean(PATH + "enabled") : defaults.getBoolean(PATH + "enabled", false);
        int engine = own.isSet(PATH + "engine-mode") ? own.getInt(PATH + "engine-mode") : defaults.getInt(PATH + "engine-mode", 1);
        return Mode.of(enabled, engine);
    }

    private static File worldFile(World world) {
        return new File(world.getWorldFolder(), "paper-world.yml");
    }

    private static File defaultsFile() {
        File root = Bukkit.getPluginsFolder().getAbsoluteFile().getParentFile();
        return new File(new File(root, "config"), "paper-world-defaults.yml");
    }

    static String describe(World.Environment environment) {
        return switch (environment) {
            case NETHER -> "Nether";
            case NORMAL -> "Overworld";
            default -> environment.name().charAt(0) + environment.name().substring(1).toLowerCase(Locale.ROOT);
        };
    }
}
