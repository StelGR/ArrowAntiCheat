package me.arrow.core.check;

/**
 * Bedrock and Geyser clients report movement differently from Java clients:
 * their input ticks are coarser, their ping is more variable and some actions
 * arrive a tick late. Applying the Java thresholds unchanged flags them
 * constantly, which is why they need a tolerance multiplier.
 *
 * <p>Kept free of Bukkit so the arithmetic can be tested without a server. The
 * fallback multiplier is supplied by the caller (normally the Config default)
 * instead of being a constant here, so server owners can tune it.</p>
 */
public final class BedrockTolerance {

    private BedrockTolerance() {
    }

    // ── Multiplier ───────────────────────────────────────────────────────

    /**
     * Sanitizes the configured multiplier. A missing or nonsensical value uses
     * {@code fallbackMultiplier}, and a value below 1 is clamped to 1 so
     * Bedrock players never get a stricter tolerance than Java players.
     */
    public static double multiplier(double configured, double fallbackMultiplier) {

        double value = (Double.isNaN(configured) || Double.isInfinite(configured) || configured <= 0.0D)
                ? fallbackMultiplier : configured;

        if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0D) value = 1.0D;

        return Math.max(1.0D, value);
    }

    /** Convenience overload using 1.0 as the fallback when no default is available. */
    public static double multiplier(double configured) {
        return multiplier(configured, 1.0D);
    }

    // ── Scaling helpers ───────────────────────────────────────────────────

    /** Scales a Java threshold for a Bedrock client. */
    public static double threshold(double javaThreshold, double configuredMultiplier, double fallbackMultiplier) {
        return javaThreshold * multiplier(configuredMultiplier, fallbackMultiplier);
    }

    public static double threshold(double javaThreshold, double configuredMultiplier) {
        return threshold(javaThreshold, configuredMultiplier, 1.0D);
    }

    /** Scales a violation level limit, rounded up so it never drops below the Java limit. */
    public static int maxVl(int javaMaxVl, double configuredMultiplier, double fallbackMultiplier) {

        if (javaMaxVl <= 0) return javaMaxVl;

        return (int) Math.ceil(javaMaxVl * multiplier(configuredMultiplier, fallbackMultiplier));
    }

    public static int maxVl(int javaMaxVl, double configuredMultiplier) {
        return maxVl(javaMaxVl, configuredMultiplier, 1.0D);
    }
}
