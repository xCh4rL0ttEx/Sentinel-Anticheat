package info.xcharlottex.sentinelanticheat;

/** The checks, with the name staff see and where each one is in config.yml. */
enum Check {
    REACH("Reach", "reach"),
    FAST_BREAK("Fast break", "fast-break"),
    SPAM("Chat spam", "spam"),
    FLY("Fly", "fly"),
    SPEED("Speed", "speed"),
    KILLAURA("Killaura", "killaura"),
    CRITICALS("Criticals", "criticals"),
    BOAT_FLY("Boat fly", "boat-fly"),
    NO_FALL("No fall", "no-fall"),
    JESUS("Jesus", "jesus"),
    STEP("Step", "step"),
    NO_SLOW("No slow", "no-slow"),
    FAST_PLACE("Fast place", "fast-place"),
    AUTO_CLICKER("Auto clicker", "auto-clicker"),
    TIMER("Timer", "timer"),
    SPIDER("Spider", "spider"),
    HIGH_JUMP("High jump", "high-jump"),
    GLIDE("Glide", "glide"),
    PHASE("Phase", "phase"),
    VELOCITY("Velocity", "velocity"),
    ELYTRA_FLY("Elytra fly", "elytra-fly"),
    FAST_LADDER("Fast ladder", "fast-ladder"),
    FAST_BOW("Fast bow", "fast-bow"),
    FAST_EAT("Fast eat", "fast-eat"),
    AUTO_TOTEM("Auto totem", "auto-totem"),
    SCAFFOLD("Scaffold", "scaffold"),
    NUKER("Nuker", "nuker"),
    GHOST_HAND("Ghost hand", "ghost-hand"),
    XRAY("X-ray", "xray"),
    IMPOSSIBLE_LOOK("Impossible look", "impossible-look"),
    INVALID_MOVEMENT("Invalid movement", "invalid-movement"),
    HORSE_FLY("Horse fly", "horse-fly"),
    DAMAGE("Damage", "damage"),
    ILLEGAL_WEAPON("Illegal weapon", "illegal-weapon");

    final String label;
    final String path;

    Check(String label, String path) {
        this.label = label;
        this.path = path;
    }
}
