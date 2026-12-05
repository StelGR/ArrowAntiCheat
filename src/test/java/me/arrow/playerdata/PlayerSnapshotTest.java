package me.arrow.playerdata;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerSnapshotTest {

    @Test
    void capturingNoPlayerReturnsTheEmptySnapshot() {
        assertSame(PlayerSnapshot.EMPTY, PlayerSnapshot.capture(null));
    }

    @Test
    void theEmptySnapshotIsOfflineAndHarmless() {
        PlayerSnapshot empty = PlayerSnapshot.EMPTY;

        assertFalse(empty.isOnline());
        assertFalse(empty.isDead());
        assertFalse(empty.isInsideVehicle());
        assertFalse(empty.isFlying());
        assertFalse(empty.isAllowFlight());
        assertEquals(GameMode.SURVIVAL, empty.getGameMode());
        assertNull(empty.getLocation());
        assertNull(empty.getWorld());
        assertNull(empty.getVehicle());
        assertEquals(0.0F, empty.getFallDistance());
        assertEquals(-1, empty.getEntityId());
    }

    @Test
    void itemsAreNeverNullSoChecksCanReadTheirType() {
        PlayerSnapshot empty = PlayerSnapshot.EMPTY;

        assertEquals(Material.AIR, empty.getHelmet().getType());
        assertEquals(Material.AIR, empty.getChestplate().getType());
        assertEquals(Material.AIR, empty.getLeggings().getType());
        assertEquals(Material.AIR, empty.getBoots().getType());
        assertEquals(Material.AIR, empty.getMainHand().getType());
        assertEquals(Material.AIR, empty.getOffHand().getType());
    }

    @Test
    void potionEffectsCannotBeMutatedByChecks() {
        assertTrue(PlayerSnapshot.EMPTY.getPotionEffects().isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> PlayerSnapshot.EMPTY.getPotionEffects().add(null));
    }
}
