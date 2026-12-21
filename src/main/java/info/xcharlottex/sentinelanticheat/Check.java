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
    INVALID_MOVEMENT("Invalid movement", "invalid-movement");

    final String label;
    final String path;

    Check(String label, String path) {
        this.label = label;
        this.path = path;
    }
}
