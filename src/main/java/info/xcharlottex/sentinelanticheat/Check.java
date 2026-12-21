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
    INVALID_MOVEMENT("Invalid movement", "invalid-movement");

    final String label;
    final String path;

    Check(String label, String path) {
        this.label = label;
        this.path = path;
    }
}
