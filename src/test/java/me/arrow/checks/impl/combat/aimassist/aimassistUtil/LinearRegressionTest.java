package me.arrow.checks.impl.combat.aimassist.aimassistUtil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Golden values for the regression used by the aim checks. These numbers are
 * part of the detection thresholds, so a silent change to the maths changes
 * who gets flagged.
 */
class LinearRegressionTest {

    @Test
    void fitsAnExactLine() {
        Double[] x = {1.0, 2.0, 3.0, 4.0};
        Double[] y = {5.0, 7.0, 9.0, 11.0}; // y = 2x + 3

        LinearRegression regression = new LinearRegression(x, y);

        assertEquals(2.0, regression.slope(), 1e-9);
        assertEquals(3.0, regression.intercept(), 1e-9);
        assertEquals(1.0, regression.R2(), 1e-9);
        assertEquals(13.0, regression.predict(5.0), 1e-9);
    }

    @Test
    void fitsAFlatLine() {
        Double[] x = {1.0, 2.0, 3.0, 4.0};
        Double[] y = {4.0, 4.0, 4.0, 4.0};

        LinearRegression regression = new LinearRegression(x, y);

        assertEquals(0.0, regression.slope(), 1e-9);
        assertEquals(4.0, regression.intercept(), 1e-9);
        assertEquals(4.0, regression.predict(anyX()), 1e-9);
    }

    @Test
    void reportsSlopeAndInterceptErrorsForNoisyData() {
        Double[] x = {1.0, 2.0, 3.0, 4.0, 5.0};
        Double[] y = {2.1, 4.2, 5.8, 8.1, 10.2}; // ~2x

        LinearRegression regression = new LinearRegression(x, y);

        assertEquals(2.0, regression.slope(), 0.05);
        assertEquals(0.0, regression.intercept(), 0.15);
        // A near-perfect linear fit must produce a high coefficient of determination.
        assertEquals(true, regression.R2() > 0.99);
        assertEquals(true, regression.slopeStdErr() >= 0.0);
        assertEquals(true, regression.interceptStdErr() >= 0.0);
    }

    @Test
    void rejectsMismatchedArrays() {
        assertThrows(IllegalArgumentException.class,
                () -> new LinearRegression(new Double[]{1.0}, new Double[]{1.0, 2.0}));
    }

    private static double anyX() {
        return 17.5;
    }
}
