package me.arrow.checks.impl.movement.prediction;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks the directional classification and angle helpers that movement checks
 * use to decide how much tolerance a packet is allowed (forward strafe in
 * {@code SpeedA}, for example). A change here shifts speed thresholds, so the
 * boundaries are asserted explicitly.
 */
class MovementPredictionUtilTest {

    private static final float YAW_SOUTH = 0.0F; // yaw 0 faces +Z

    @Test
    void classifiesCardinalDirections() {
        assertEquals(MovementPredictionUtil.MovementSector.FORWARD,
                predict(0.0, 1.0).getSector());
        assertEquals(MovementPredictionUtil.MovementSector.BACKWARD,
                predict(0.0, -1.0).getSector());
        assertEquals(MovementPredictionUtil.MovementSector.LEFT,
                predict(1.0, 0.0).getSector());
        assertEquals(MovementPredictionUtil.MovementSector.RIGHT,
                predict(-1.0, 0.0).getSector());
    }

    @Test
    void classifiesDiagonalStrafes() {
        MovementPredictionUtil.DirectionalMovement forwardRight = predict(-1.0, 1.0);
        assertEquals(MovementPredictionUtil.MovementSector.FORWARD_RIGHT, forwardRight.getSector());
        assertTrue(forwardRight.isForward());
        assertTrue(forwardRight.isForwardStrafe());
        assertFalse(forwardRight.isSideways());

        MovementPredictionUtil.DirectionalMovement forwardLeft = predict(1.0, 1.0);
        assertEquals(MovementPredictionUtil.MovementSector.FORWARD_LEFT, forwardLeft.getSector());
        assertTrue(forwardLeft.isForwardStrafe());
    }

    @Test
    void treatsStandingStillAsStationary() {
        MovementPredictionUtil.DirectionalMovement still = predict(0.0, 0.0);

        assertEquals(MovementPredictionUtil.MovementSector.STATIONARY, still.getSector());
        assertFalse(still.isMoving());
        assertEquals(MovementPredictionUtil.RelativeMove.STATIONARY, still.toSimpleRelativeMove());
        assertEquals(0.0, still.getSignedAngle(), 1e-9);
    }

    @Test
    void simpleRelativeMoveCollapsesToFourDirections() {
        assertEquals(MovementPredictionUtil.RelativeMove.FORWARD,
                MovementPredictionUtil.predictRelativeMove(0.0, 1.0, YAW_SOUTH));
        assertEquals(MovementPredictionUtil.RelativeMove.BACKWARD,
                MovementPredictionUtil.predictRelativeMove(0.0, -1.0, YAW_SOUTH));
        assertEquals(MovementPredictionUtil.RelativeMove.RIGHT,
                MovementPredictionUtil.predictRelativeMove(-1.0, 0.0, YAW_SOUTH));
        assertEquals(MovementPredictionUtil.RelativeMove.LEFT,
                MovementPredictionUtil.predictRelativeMove(1.0, 0.0, YAW_SOUTH));
    }

    @Test
    void wrapsDegreesIntoTheCanonicalRange() {
        assertEquals(-170.0F, MovementPredictionUtil.wrapDegrees(190.0F), 1e-4);
        assertEquals(170.0F, MovementPredictionUtil.wrapDegrees(-190.0F), 1e-4);
        assertEquals(10.0F, MovementPredictionUtil.wrapDegrees(370.0F), 1e-4);
        assertEquals(-180.0F, MovementPredictionUtil.wrapDegrees(180.0F), 1e-4);
        assertEquals(0.0F, MovementPredictionUtil.wrapDegrees(360.0F), 1e-4);
    }

    @Test
    void measuresTheShortestWayAroundTheCircle() {
        assertEquals(20.0F, MovementPredictionUtil.yawDifference(350.0F, 10.0F), 1e-4);
        assertEquals(20.0F, MovementPredictionUtil.yawDifference(10.0F, 350.0F), 1e-4);
        assertEquals(180.0F, MovementPredictionUtil.yawDifference(0.0F, 180.0F), 1e-4);
    }

    @Test
    void convertsDeltaBackToTheYawThatWouldProduceIt() {
        for (float yaw : new float[]{0.0F, 45.0F, 90.0F, -120.0F, 179.0F}) {
            double radians = Math.toRadians(yaw);
            double deltaX = -Math.sin(radians);
            double deltaZ = Math.cos(radians);

            assertEquals(yaw, MovementPredictionUtil.movementYawFromDelta(deltaX, deltaZ), 1e-4);
        }
    }

    private static MovementPredictionUtil.DirectionalMovement predict(double deltaX, double deltaZ) {
        return MovementPredictionUtil.predictDirectionalMovement(deltaX, deltaZ, YAW_SOUTH);
    }
}
