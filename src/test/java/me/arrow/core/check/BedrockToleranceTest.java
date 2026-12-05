package me.arrow.core.check;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BedrockToleranceTest {

    private static final double DEFAULT = 1.5D;

    @Test
    void aMissingOrInvalidMultiplierFallsBackToTheSuppliedDefault() {
        assertEquals(DEFAULT, BedrockTolerance.multiplier(Double.NaN, DEFAULT));
        assertEquals(DEFAULT, BedrockTolerance.multiplier(Double.POSITIVE_INFINITY, DEFAULT));
        assertEquals(DEFAULT, BedrockTolerance.multiplier(0.0D, DEFAULT));
        assertEquals(DEFAULT, BedrockTolerance.multiplier(-2.0D, DEFAULT));
    }

    @Test
    void aMultiplierBelowOneIsClampedSoToleranceNeverShrinks() {
        assertEquals(1.0D, BedrockTolerance.multiplier(0.5D, DEFAULT));
    }

    @Test
    void aConfiguredMultiplierIsUsedAsIs() {
        assertEquals(2.0D, BedrockTolerance.multiplier(2.0D, DEFAULT));
        assertEquals(1.0D, BedrockTolerance.multiplier(1.0D, DEFAULT));
    }

    @Test
    void thresholdsScaleButNeverShrink() {
        assertEquals(0.045D, BedrockTolerance.threshold(0.03D, 1.5D, DEFAULT), 1.0E-9D);
        assertEquals(0.03D, BedrockTolerance.threshold(0.03D, 0.5D, DEFAULT), 1.0E-9D);
    }

    @Test
    void violationLimitsRoundUpAndNeverDropBelowTheJavaLimit() {
        assertEquals(3, BedrockTolerance.maxVl(2, 1.5D, DEFAULT));
        assertEquals(2, BedrockTolerance.maxVl(2, 0.9D, DEFAULT));
        assertEquals(0, BedrockTolerance.maxVl(0, 1.5D, DEFAULT));
    }
}
