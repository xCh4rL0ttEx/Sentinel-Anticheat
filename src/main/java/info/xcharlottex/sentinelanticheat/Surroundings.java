package info.xcharlottex.sentinelanticheat;

import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.entity.Vehicle;
import org.bukkit.util.BoundingBox;

import java.util.List;
import java.util.function.Predicate;

/** Looks at the blocks around a player. */
final class Surroundings {

    /** Blocks that let players float, climb, bounce or swim. */
    private static final List<String> TRICKY = List.of(
            "WATER", "LAVA", "LADDER", "VINE", "SCAFFOLDING", "POWDER_SNOW", "COBWEB",
            "HONEY", "SLIME", "BUBBLE", "KELP", "SEAGRASS", "_BED");

    private Surroundings() {
    }

    /** Standing on a block, or on a boat, minecart or shulker. */
    static boolean onGround(Player player) {
        BoundingBox box = player.getBoundingBox();
        if (any(player.getWorld(), box.getMinX() - 0.05, box.getMaxX() + 0.05, box.getMinY() - 0.6, box.getMinY() - 0.01,
                box.getMinZ() - 0.05, box.getMaxZ() + 0.05, block -> !block.isPassable())) return true;
        for (Entity entity : player.getNearbyEntities(1, 1.5, 1)) {
            if (entity instanceof Vehicle || entity instanceof Shulker) return true;
        }
        return false;
    }

    /** Like onGround, but for a box somewhere else, such as where a player just moved to. */
    static boolean groundAt(World world, BoundingBox box, Entity self) {
        if (any(world, box.getMinX() - 0.05, box.getMaxX() + 0.05, box.getMinY() - 0.6, box.getMinY() - 0.01,
                box.getMinZ() - 0.05, box.getMaxZ() + 0.05, block -> !block.isPassable())) return true;
        for (Entity entity : world.getNearbyEntities(box.clone().expand(1, 1.5, 1))) {
            if (entity != self && (entity instanceof Vehicle || entity instanceof Shulker)) return true;
        }
        return false;
    }

    /** Water or lava just under the box. */
    static boolean liquidUnder(World world, BoundingBox box) {
        return any(world, box.getMinX(), box.getMaxX(), box.getMinY() - 0.2, box.getMinY() - 0.01,
                box.getMinZ(), box.getMaxZ(), Block::isLiquid);
    }

    /** Anything a boat could be resting on or floating in. */
    static boolean holdsUpBoat(Entity boat) {
        BoundingBox box = boat.getBoundingBox();
        return any(boat.getWorld(), box.getMinX() - 0.1, box.getMaxX() + 0.1, box.getMinY() - 0.6, box.getMaxY(),
                box.getMinZ() - 0.1, box.getMaxZ() + 0.1, block -> !block.isPassable() || block.isLiquid() || matches(block, TRICKY));
    }

    /** A solid block right next to the box, like a wall someone is climbing. */
    static boolean besideWall(World world, BoundingBox box) {
        return any(world, box.getMinX() - 0.1, box.getMaxX() + 0.1, box.getMinY() + 0.1, box.getMaxY() - 0.1,
                box.getMinZ() - 0.1, box.getMaxZ() + 0.1, block -> !block.isPassable());
    }

    static boolean nearTrickyBlocks(Player player) {
        BoundingBox box = player.getBoundingBox();
        return any(player.getWorld(), box.getMinX() - 0.4, box.getMaxX() + 0.4, box.getMinY() - 1, box.getMaxY() + 0.5,
                box.getMinZ() - 0.4, box.getMaxZ() + 0.4, block -> block.isLiquid() || matches(block, TRICKY));
    }

    /** Ice and soul sand make players faster. */
    static boolean onSlipperyBlocks(Player player) {
        BoundingBox box = player.getBoundingBox();
        return any(player.getWorld(), box.getMinX(), box.getMaxX(), box.getMinY() - 0.6, box.getMinY() - 0.01,
                box.getMinZ(), box.getMaxZ(), block -> matches(block, List.of("ICE", "SOUL_")));
    }

    private static boolean matches(Block block, List<String> names) {
        String name = block.getType().name();
        for (String part : names) {
            if (name.contains(part)) return true;
        }
        return false;
    }

    private static boolean any(World world, double minX, double maxX, double minY, double maxY,
                               double minZ, double maxZ, Predicate<Block> test) {
        for (int x = floor(minX); x <= floor(maxX); x++) {
            for (int y = floor(minY); y <= floor(maxY); y++) {
                for (int z = floor(minZ); z <= floor(maxZ); z++) {
                    if (test.test(world.getBlockAt(x, y, z))) return true;
                }
            }
        }
        return false;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
