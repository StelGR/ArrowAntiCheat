package me.arrow.core.check;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BedrockToleranceTest {

    @Test
    void aMissingOrInvalidMultiplierFallsBackToTheDefault() {
        assertEquals(BedrockTolerance.DEFAULT_MULTIPLIER, BedrockTolerance.multiplier(Double.NaN));
        assertEquals(BedrockTolerance.DEFAULT_MULTIPLIER, BedrockTolerance.multiplier(Double.POSITIVE_INFINITY));
        assertEquals(BedrockTolerance.DEFAULT_MULTIPLIER, BedrockTolerance.multiplier(0.0D));
        assertEquals(BedrockTolerance.DEFAULT_MULTIPLIER, BedrockTolerance.multiplier(-2.0D));
    }

    @Test
    void aMultiplierBelowOneIsClampedSoToleranceNeverShrinks() {
        assertEquals(1.0D, BedrockTolerance.multiplier(0.5D));
    }

    @Test
    void aConfiguredMultiplierIsUsedAsIs() {
        assertEquals(2.0D, BedrockTolerance.multiplier(2.0D));
        assertEquals(1.0D, BedrockTolerance.multiplier(1.0D));
    }

    @Test
    void thresholdsScaleButNeverShrink() {
        assertEquals(0.045D, BedrockTolerance.threshold(0.03D, 1.5D), 1.0E-9D);
        assertEquals(0.03D, BedrockTolerance.threshold(0.03D, 0.5D), 1.0E-9D);
    }

    @Test
    void violationLimitsRoundUpAndNeverDropBelowTheJavaLimit() {
        assertEquals(3, BedrockTolerance.maxVl(2, 1.5D));
        assertEquals(2, BedrockTolerance.maxVl(2, 0.9D));
        assertEquals(0, BedrockTolerance.maxVl(0, 1.5D));
    }
}
