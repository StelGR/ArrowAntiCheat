package me.arrow.core.check;

/**
 * Bedrock and Geyser clients report movement differently from Java clients:
 * their input ticks are coarser, their ping is more variable and some actions
 * arrive a tick late. Applying the Java thresholds unchanged flags them
 * constantly, which is why they need a tolerance multiplier.
 *
 * <p>Kept free of Bukkit so the arithmetic can be tested without a server.</p>
 */
public final class BedrockTolerance {

    /** Used when the configured multiplier is missing or nonsensical. */
    public static final double DEFAULT_MULTIPLIER = 1.5D;

    private BedrockTolerance() {
    }

    /**
     * Sanitizes the configured multiplier. A missing or nonsensical value uses the
     * default, and a value below 1 is clamped to 1 so Bedrock players never get
     * a stricter tolerance than Java players.
     */
    public static double multiplier(double configured) {

        if (Double.isNaN(configured) || Double.isInfinite(configured) || configured <= 0.0D) {
            return DEFAULT_MULTIPLIER;
        }

        return Math.max(1.0D, configured);
    }

    /** Scales a Java threshold for a Bedrock client. */
    public static double threshold(double javaThreshold, double configuredMultiplier) {
        return javaThreshold * multiplier(configuredMultiplier);
    }

    /** Scales a violation level limit, rounded up so it never drops below the Java limit. */
    public static int maxVl(int javaMaxVl, double configuredMultiplier) {

        if (javaMaxVl <= 0) return javaMaxVl;

        return (int) Math.ceil(javaMaxVl * multiplier(configuredMultiplier));
    }
}
