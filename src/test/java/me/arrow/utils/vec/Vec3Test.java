package me.arrow.utils.vec;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The simulation's vector primitive; wrong maths here skews every prediction. */
class Vec3Test {

    @Test
    void computesSquaredLength() {
        assertEquals(25.0, new Vec3(3.0, 4.0, 0.0).lengthSqr(), 1e-9);
        assertEquals(0.0, Vec3.ZERO.lengthSqr(), 1e-9);
    }

    @Test
    void scalesWithoutMutating() {
        Vec3 original = new Vec3(1.0, -2.0, 0.5);
        Vec3 scaled = original.scale(2.0F);

        assertEquals(2.0, scaled.xCoord, 1e-9);
        assertEquals(-4.0, scaled.yCoord, 1e-9);
        assertEquals(1.0, scaled.zCoord, 1e-9);
        assertEquals(1.0, original.xCoord, 1e-9);
    }

    @Test
    void normalizesToUnitLength() {
        Vec3 normalized = new Vec3(3.0, 4.0, 0.0).normalizeModern();

        assertEquals(0.6, normalized.xCoord, 1e-9);
        assertEquals(0.8, normalized.yCoord, 1e-9);
        assertEquals(0.0, normalized.zCoord, 1e-9);
        assertEquals(1.0, normalized.lengthSqr(), 1e-9);
    }

    @Test
    void leavesTheZeroVectorAlone() {
        assertSame(Vec3.ZERO, Vec3.ZERO.normalizeModern());
    }
}
