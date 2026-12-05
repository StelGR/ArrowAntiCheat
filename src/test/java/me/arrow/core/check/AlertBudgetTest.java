package me.arrow.core.check;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertBudgetTest {

    @Test
    void recordsUpToTheLimit() {
        AlertBudget budget = new AlertBudget(16);

        for (int i = 0; i < 16; i++) {
            assertTrue(budget.tryRecord("Check" + i));
        }

        assertEquals(0, budget.takeDropped());
    }

    @Test
    void countsTheChecksDroppedPastTheLimit() {
        AlertBudget budget = new AlertBudget(2);

        assertTrue(budget.tryRecord("A"));
        assertTrue(budget.tryRecord("B"));
        assertFalse(budget.tryRecord("C"));
        assertFalse(budget.tryRecord("D"));

        assertEquals(2, budget.takeDropped());
        assertEquals("D", budget.getLastDropped());
    }

    @Test
    void theDroppedCountIsTakenOnceAndThenCleared() {
        AlertBudget budget = new AlertBudget(1);

        assertTrue(budget.tryRecord("A"));
        assertFalse(budget.tryRecord("B"));

        assertEquals(1, budget.takeDropped());
        assertEquals(0, budget.takeDropped());
    }

    @Test
    void resetStartsAFreshPacket() {
        AlertBudget budget = new AlertBudget(1);

        assertTrue(budget.tryRecord("A"));
        assertFalse(budget.tryRecord("B"));

        budget.reset();

        assertNull(budget.getLastDropped());
        assertEquals(0, budget.takeDropped());
        assertTrue(budget.tryRecord("C"));
    }

    @Test
    void aNonsensicalLimitStillAllowsOneCheck() {
        AlertBudget budget = new AlertBudget(0);

        assertTrue(budget.tryRecord("A"));
        assertFalse(budget.tryRecord("B"));
    }
}
