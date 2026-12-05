package me.arrow.playerdata;

import lombok.Getter;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An immutable view of the parts of a {@link Player} that checks read.
 *
 * <p>Bukkit entities may only be touched from the thread that owns them, while
 * the checks run on the connection's packet thread. Rather than reading the
 * live player there, {@link Player} state is captured once per tick on the main
 * (or owning region) thread and handed over through this snapshot.</p>
 *
 * <p>Everything in here is a copy or an immutable reference: item stacks are
 * cloned, the location is cloned and the potion effects are copied into an
 * unmodifiable list. A caller may read any value from any thread, but must not
 * mutate the returned location or item stacks.</p>
 */
@Getter
public final class PlayerSnapshot {

    /** Stand-in used when there is no player to read yet. */
    public static final PlayerSnapshot EMPTY = new PlayerSnapshot(
            false, false, false, false, false, false, false, false,
            GameMode.SURVIVAL, null, null, null,
            0.0F, 0, 0.0F, 0, -1,
            air(), air(), air(), air(), air(), air(),
            Collections.<PotionEffect>emptyList(),
            0L);

    private final boolean online, dead, insideVehicle, flying, allowFlight, sprinting, sneaking, blocking;

    private final GameMode gameMode;
    private final World world;
    private final Location location;
    private final Entity vehicle;

    private final float fallDistance, walkSpeed;
    private final int foodLevel, maximumNoDamageTicks, entityId;

    private final ItemStack helmet, chestplate, leggings, boots, mainHand, offHand;

    private final List<PotionEffect> potionEffects;

    private final long capturedAtMillis;

    private PlayerSnapshot(boolean online, boolean dead, boolean insideVehicle, boolean flying,
                           boolean allowFlight, boolean sprinting, boolean sneaking, boolean blocking,
                           GameMode gameMode, World world, Location location, Entity vehicle,
                           float fallDistance, int foodLevel, float walkSpeed, int maximumNoDamageTicks,
                           int entityId, ItemStack helmet, ItemStack chestplate, ItemStack leggings,
                           ItemStack boots, ItemStack mainHand, ItemStack offHand,
                           List<PotionEffect> potionEffects, long capturedAtMillis) {
        this.online = online;
        this.dead = dead;
        this.insideVehicle = insideVehicle;
        this.flying = flying;
        this.allowFlight = allowFlight;
        this.sprinting = sprinting;
        this.sneaking = sneaking;
        this.blocking = blocking;
        this.gameMode = gameMode;
        this.world = world;
        this.location = location;
        this.vehicle = vehicle;
        this.fallDistance = fallDistance;
        this.foodLevel = foodLevel;
        this.walkSpeed = walkSpeed;
        this.maximumNoDamageTicks = maximumNoDamageTicks;
        this.entityId = entityId;
        this.helmet = helmet;
        this.chestplate = chestplate;
        this.leggings = leggings;
        this.boots = boots;
        this.mainHand = mainHand;
        this.offHand = offHand;
        this.potionEffects = potionEffects;
        this.capturedAtMillis = capturedAtMillis;
    }

    /**
     * Reads the player's current state.
     *
     * <p>Must be called on the thread that owns the player: the main thread, or
     * the player's region thread on Folia. Nothing here writes to the player.</p>
     */
    public static PlayerSnapshot capture(Player player) {
        if (player == null) return EMPTY;

        final PlayerInventory inventory = player.getInventory();
        final java.util.Collection<PotionEffect> effects = player.getActivePotionEffects();

        return new PlayerSnapshot(
                player.isOnline(),
                player.isDead(),
                player.isInsideVehicle(),
                player.isFlying(),
                player.getAllowFlight(),
                player.isSprinting(),
                player.isSneaking(),
                player.isBlocking(),
                player.getGameMode(),
                player.getWorld(),
                player.getLocation() == null ? null : player.getLocation().clone(),
                player.getVehicle(),
                player.getFallDistance(),
                player.getFoodLevel(),
                player.getWalkSpeed(),
                player.getMaximumNoDamageTicks(),
                player.getEntityId(),
                copy(inventory == null ? null : inventory.getHelmet()),
                copy(inventory == null ? null : inventory.getChestplate()),
                copy(inventory == null ? null : inventory.getLeggings()),
                copy(inventory == null ? null : inventory.getBoots()),
                copy(inventory == null ? null : inventory.getItemInMainHand()),
                copy(inventory == null ? null : inventory.getItemInOffHand()),
                effects == null
                        ? Collections.<PotionEffect>emptyList()
                        : Collections.unmodifiableList(new ArrayList<>(effects)),
                System.currentTimeMillis());
    }

    private static ItemStack copy(ItemStack stack) {
        return stack == null ? air() : stack.clone();
    }

    private static ItemStack air() {
        return new ItemStack(Material.AIR);
    }

    /** True when the player is in a game mode that cannot be checked normally. */
    public boolean isSpectator() {
        return this.gameMode == GameMode.SPECTATOR;
    }

    public boolean isCreative() {
        return this.gameMode == GameMode.CREATIVE;
    }
}
