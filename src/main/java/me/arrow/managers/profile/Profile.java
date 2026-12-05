package me.arrow.managers.profile;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import io.github.retrooper.packetevents.adventure.serializer.legacy.LegacyComponentSerializer;
import lombok.Getter;
import lombok.Setter;
import me.arrow.Arrow;
import me.arrow.checks.impl.movement.speed.SpeedMath.MovementMath;
import me.arrow.checks.types.TrustFactor;
import me.arrow.core.event.CoreProfile;
import me.arrow.files.Config;
import me.arrow.backend.bukkit.listener.ClientBrandListener;
import me.arrow.api.events.AlertBundle;
import me.arrow.api.events.AlertBundleEvent;
import me.arrow.core.check.AlertBudget;
import me.arrow.core.check.AlertThrottle;
import me.arrow.managers.errors.ErrorMonitor;
import me.arrow.playerdata.PlayerSnapshot;
import me.arrow.playerdata.TickSnapshot;
import me.arrow.playerdata.data.CheckHolder;
import me.arrow.playerdata.data.impl.*;
import me.arrow.playerdata.data.impl.worldcomp.BlockProcessor;
import me.arrow.playerdata.data.impl.worldcomp.ClientWorldTracker;
import me.arrow.playerdata.data.impl.worldcomp.GeysersTracker;
import me.arrow.playerdata.processors.impl.NMSProcessor;
import me.arrow.playerdata.processors.impl.TransactionProcessor;
import me.arrow.utils.ChatUtils;
import me.arrow.utils.CollisionUtils;
import me.arrow.utils.TaskUtils;
import me.arrow.utils.custom.BoundingBox;
import me.arrow.utils.custom.CustomLocation;
import me.arrow.utils.custom.Exempt;
import me.arrow.utils.custom.materials.MaterialType;
import me.arrow.utils.customutils.EventTimer;
import me.arrow.utils.customutils.EvictingMap;
import me.arrow.utils.customutils.OtherUtility;
import me.arrow.utils.versionutils.VersionUtils;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPosition;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.geyser.api.GeyserApi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.github.retrooper.packetevents.adventure.serializer.legacy.LegacyComponentSerializer.*;

/**
 * A profile class containing every single information we need
 */
@Getter
@Setter
public class Profile implements CoreProfile {

    LegacyComponentSerializer LEGACY_COMPONENT_SERIALIZER =
            legacySection();

    //-------------------------------------------
    private final ActionData actionData;
    private final CombatData combatData;
    private final ConnectionData connectionData;
    private final MovementData movementData;
    private final RotationData rotationData;
    private final TeleportData teleportData;
    private final VelocityData velocityData;
    private final RodData rodData;
    private final VehicleData vehicleData;
    private final PredictionData predictionData;
    private final PotionData potionData;
    private final ReachEntityTracker reachEntityTracker;
    //private final LocationData locationData;
    private final ClientBrandListener clientBrandListener;
    private final BlockProcessor blockProcessor;
    private final ClientWorldTracker clientWorldTracker;
    private final NMSProcessor nmsProcessor;
    private final GeysersTracker geysersTracker;
    private final DamageData damageData;
    private final MovementMath simulation;
    //-------------------------------------------

    //--------------------------------------
    private final CheckHolder checkHolder;
    TransactionProcessor transactionProcessor;
    @Getter
    private final TrustFactor trustFactor;

    //--------------------------------------

    //--------------------------------------
    @Setter
    @Getter
    private ClientVersion version;
    @Setter
    private String client = "Unknown";

    @Getter
    @Setter
    private String lastFlaggedCheck = "";
    //--------------------------------------

    @Setter
    private BoundingBox boundingBox = new BoundingBox(0f, 0f, 0f, 0f, 0f, 0f);

    @Getter
    @Setter
    boolean isSwimming, isSneaking, isCrawling, isSleeping, isBouncingOnSlime, hasTeleportedOnce;
    private boolean flaggedThisPacket;

    @Getter
    @Setter
    float attackCooldown;
    double reachDistance;

    @Getter @Setter
    private double trustScore = 70;

    @Getter @Setter
    private int totalLogs;

    @Getter @Setter
    private volatile boolean velocityAlerts = true;

    //------------------------------------------
    private final Player player;
    private final UUID uuid;

    /**
     * The player's Bukkit state as of the last tick. Captured on the thread that
     * owns the player, read from the packet thread, so it must never be mutated.
     */
    private volatile PlayerSnapshot snapshot;

    /** Cached Floodgate/Geyser answer; it cannot change during a session. */
    private volatile Boolean bedrockPlayer;

    /**
     * Per-tick state published by {@link me.arrow.tasks.TickTask} on the thread
     * that owns the player and read by the checks on the packet thread. It is
     * replaced, never modified, so the main thread no longer writes a field the
     * packet thread reads.
     *
     * <p>Declared before the {@link EventTimer} fields below: their constructors
     * call {@link #getTick()} while this instance is still being built.</p>
     */
    private volatile TickSnapshot tickState = TickSnapshot.START;

    /** Checks that flagged during the packet being handled; only touched by the packet thread. */
    private final List<AlertBundle.Entry> pendingAlerts = new ArrayList<>(4);

    /** A single packet should never be able to queue an unbounded alert. */
    private static final int MAX_ALERTS_PER_PACKET = 16;

    /** Counts the checks this packet dropped, so they are reported instead of lost. */
    private final AlertBudget alertBudget = new AlertBudget(MAX_ALERTS_PER_PACKET);

    /** Per-player alert throttling: one cooldown per check and a bundle budget. */
    private final AlertThrottle alertThrottle = new AlertThrottle(
            Config.Setting.CHECK_SETTINGS_ALERT_CHECK_COOLDOWN_MS.getInt(),
            Config.Setting.CHECK_SETTINGS_ALERT_BUNDLES_PER_SECOND.getInt());
    //------------------------------------------


    //---------------------------

    Map<Short, Long> transactionMap = new HashMap<>(100);
    Map<Long, Long> keepAliveMap = new HashMap<>(100);

    boolean hasReceivedTransaction = false;

//    private final ConnectionProcessor connectionProcessor = new ConnectionProcessor();

    private final Exempt exempt;

    EventTimer lastFlightToggleTimer = new EventTimer(40, this),
            lastBlockBreakTimer = new EventTimer(20, this),
            lastExplosionTimer = new EventTimer(40, this),
            lastShotByArrowTimer = new EventTimer(20, this),
            lastAttackByEntityTimer = new EventTimer(20, this),
            sinceDeathTimer = new EventTimer(40, this),
            vehicleTicks = new EventTimer(20, this),
            reelingTicks = new EventTimer(40, this);

    private int flyingTicks;
    private Vector3d lastFlyingPosition;
    private boolean lastFlyingOnGround;

    private final Map<Long, Long> sentKeepAlives = new EvictingMap<>(100);
    private final Map<Integer, Long> iSentTransactions = new EvictingMap<>(100);
    private final Map<Short, Long> sSentTransactions = new EvictingMap<>(100);

    // Volatile: written by admin commands on the main thread, read by checks on
    // the packet thread. Swapping the reference/flag is atomic; no lock needed.
    volatile boolean verbose = false, alerts = false, banned = false, setbackDebug = false, pingkicked = false;
    volatile String verbosingClass = "None";

    private final PacketRateTracker clientPacketTracker = new PacketRateTracker();
    private final PacketRateTracker serverPacketTracker = new PacketRateTracker();
    //---------------------------

    public Profile(Player player) {

        //Player Object
        this.player = player;

        //UUID
        this.uuid = player.getUniqueId();

        //Bukkit state, captured here because the join event runs on the main thread
        this.snapshot = PlayerSnapshot.capture(player);

        //Version
        version  = VersionUtils.getClientVersion(player);

        //this.keepAliveProcessor = new KeepAliveProcessor();
        this.transactionProcessor = new TransactionProcessor(this);

        //Data
        this.connectionData = new ConnectionData(this);
        this.actionData = new ActionData(this);
        this.velocityData = new VelocityData(this);
        this.rotationData = new RotationData(this);
        this.movementData = new MovementData(this);
        this.teleportData = new TeleportData(this);
        this.combatData = new CombatData(this);
        this.rodData = new RodData(this, Arrow.getInstance().getHost());
        this.predictionData = new PredictionData(this);
        this.potionData = new PotionData(this);
        this.reachEntityTracker = new ReachEntityTracker(this);
        this.vehicleData = new VehicleData(this);
        //this.locationData = new LocationData(this);
        this.nmsProcessor = new NMSProcessor(this);
        this.clientWorldTracker = new ClientWorldTracker(this);
        this.blockProcessor = new BlockProcessor(this);
        this.clientBrandListener = new ClientBrandListener(Arrow.getInstance(), this);
        this.geysersTracker = new GeysersTracker(this);
        this.damageData = new DamageData(this);
        this.simulation = new MovementMath(this);


        //Check Holder
        this.checkHolder = new CheckHolder(this);

        //Exempt
        this.exempt = new Exempt(this);

        //Initialize Checks
        reloadChecks();

        this.trustFactor = new TrustFactor(this);

    }

    @Override
    public UUID playerId() {
        return uuid;
    }

    @Override
    public int entityId() {
        return player == null ? -1 : player.getEntityId();
    }

    @Override
    public void trackEntity(int entityId, UUID playerId) {
        getCombatData().getTrackedEntities().put(entityId, playerId);
    }

    @Override
    public void untrackEntity(int entityId) {
        getCombatData().getTrackedEntities().remove(entityId);
    }

    @Override
    public void clearTrackedEntities() {
        getCombatData().getTrackedEntities().clear();
    }

    @Override
    public void setInventoryOpen(boolean open) {
        getActionData().setInInventory(open);
    }

    @Override
    public void resetDeathTimer() {
        getSinceDeathTimer().reset();
    }

    /** Re-reads the player's Bukkit state. Must run on the thread that owns the player. */
    public void refreshSnapshot() {
        this.snapshot = PlayerSnapshot.capture(this.player);
    }

    /** Records a flagged check for the alert bundle of the packet being handled. */
    public void recordAlert(AlertBundle.Entry alert) {

        if (alert == null) return;
        if (!this.alertBudget.tryRecord(alert.getCheckName())) return;

        this.pendingAlerts.add(alert);
    }

    /**
     * Sends the checks that flagged during this packet as one alert bundle.
     *
     * <p>Called at the end of packet handling, and only for this profile's
     * packet thread, so the pending list needs no synchronization.</p>
     */
    public void flushAlerts() {

        this.reportDroppedAlerts();

        if (this.pendingAlerts.isEmpty()) return;

        final List<AlertBundle.Entry> entries = new ArrayList<>(this.pendingAlerts);
        this.pendingAlerts.clear();
        this.alertBudget.reset();

        final List<AlertBundle.Entry> admitted =
                this.alertThrottle.admit(entries, System.currentTimeMillis());

        if (!admitted.isEmpty()) {
            /*
             * The listener alerts once per bundle and ignores cancelled events, so
             * cancelling this suppresses the alert. There is no direct listener call:
             * the Bukkit backend reports isFabric() as false.
             */
            try {
                Bukkit.getPluginManager().callEvent(new AlertBundleEvent(new AlertBundle(this.player, admitted)));
            } catch (Throwable failure) {
                ErrorMonitor.report("Profile", "fire-alert-bundle", failure,
                        "player=" + (this.player == null ? "Unknown" : this.player.getName())
                                + ", checks=" + admitted.size());
            }
        }

        this.reportThrottledAlerts();
    }

    /** Reports the checks this packet held back because of alert throttling. */
    private void reportThrottledAlerts() {

        final int suppressed = this.alertThrottle.takeSuppressed();

        if (suppressed == 0) return;

        final String playerName = this.player == null ? "Unknown" : this.player.getName();

        ErrorMonitor.reportMessage("Profile", "alert-throttle",
                "Held back " + suppressed + " flagged check(s): per-check cooldown of "
                        + Config.Setting.CHECK_SETTINGS_ALERT_CHECK_COOLDOWN_MS.getInt() + "ms, at most "
                        + Config.Setting.CHECK_SETTINGS_ALERT_BUNDLES_PER_SECOND.getInt() + " bundle(s) per second",
                "player=" + playerName + ", last=" + this.alertThrottle.getLastSuppressedCheck());
    }

    /** Reports the checks this packet dropped because its alert bundle was full. */
    private void reportDroppedAlerts() {

        final int dropped = this.alertBudget.takeDropped();

        if (dropped == 0) return;

        final String playerName = this.player == null ? "Unknown" : this.player.getName();

        ErrorMonitor.reportMessage("Profile", "alert-bundle-overflow",
                "Dropped " + dropped + " flagged check(s): a packet's alert bundle holds at most "
                        + MAX_ALERTS_PER_PACKET,
                "player=" + playerName + ", last=" + this.alertBudget.getLastDropped());
    }

    public void handleReceive(PacketReceiveEvent event) {

        if (this.player == null) return;

        this.flaggedThisPacket = false;

        // Duplicate movement packet cancellation for 1.17+ clients (e.g. item use, attack, bow spam)
        if (isDuplicateMovementPacket(event)) {
            event.setCancelled(true);
            this.rotationData.processReceive(event);
            return;
        }

        this.clientPacketTracker.addPacket();

        this.clientBrandListener.processReceive(event);

        this.connectionData.processReceive(event);
        this.velocityData.processReceive(event);
        this.teleportData.processReceive(event);
        this.actionData.processReceive(event);
        this.movementData.processReceive(event);
        this.rotationData.processReceive(event);
        this.combatData.processReceive(event);
        this.rodData.processReceive(event);
        this.predictionData.processReceive(event);
        this.potionData.processReceive(event);
        this.vehicleData.processReceive(event);
        this.clientWorldTracker.processReceive(event);
        this.blockProcessor.processReceive(event);

        this.nmsProcessor.processReceive(event);

        this.exempt.handleExempts(event.getTimestamp());

        if (OtherUtility.isFlying(event.getPacketType())) {
            simulation.simulateMovement(0, 0, false);
            movementData.updateWaterPrediction(this);
        }

        this.checkHolder.handleFastBreak(event);
        this.checkHolder.runChecks(event);
        this.reachEntityTracker.processReceive(event);

        if (OtherUtility.isFlying(event.getPacketType())) {
            if (this.movementData != null && this.movementData.getSetbackProcessor() != null) {
                this.movementData.getSetbackProcessor().recordSafeGroundPostCheck();
            }
        }

        this.flushAlerts();
    }

    public void handleSend(PacketSendEvent event) {

        if (this.player == null) return;

        this.serverPacketTracker.addPacket();

        this.clientBrandListener.processSend(event);

        this.connectionData.processSend(event);
        this.reachEntityTracker.processSend(event);
        this.velocityData.processSend(event);
        this.actionData.processSend(event);
        this.movementData.processSend(event);
        this.combatData.processSend(event);
        this.rotationData.processSend(event);
        this.rodData.processSend(event);
        this.teleportData.processSend(event);
        this.predictionData.processSend(event);
        this.potionData.processSend(event);
        this.vehicleData.processSend(event);
        this.clientWorldTracker.processSend(event);
        this.blockProcessor.processSend(event);

        this.nmsProcessor.processSend(event);

       // if (OtherUtility.isFlying(event.getPacketType())) simulation.simulateMovement(0, 0, true);

        this.exempt.handleExempts(event.getTimestamp());

        this.checkHolder.runChecks(event);

        this.flushAlerts();
    }

    private boolean isDuplicateMovementPacket(PacketReceiveEvent event) {
        if (!Config.Setting.CANCEL_DUPLICATE_PACKET.getBoolean()) {
            return false;
        }

        if (getVersion() == null || getVersion().isOlderThan(ClientVersion.V_1_17)) {
            return false;
        }

        if (!OtherUtility.isFlying(event.getPacketType())) {
            return false;
        }

        WrapperPlayClientPlayerFlying flying = getWrapperPlayClientPlayerFlying(event);

        // Teleports can never be duplicate packets
        if (getTeleportData().hasConfirmedTeleport() || getTeleportData().isTeleporting() || getTeleportData().getTeleportTicks() <= 1) {
            if (flying.hasPositionChanged()) {
                this.lastFlyingPosition = new Vector3d(
                        flying.getLocation().getX(),
                        flying.getLocation().getY(),
                        flying.getLocation().getZ()
                );
                this.lastFlyingOnGround = flying.isOnGround();
            }
            return false;
        }

        boolean inVehicle = (this.player != null && this.player.isInsideVehicle())
                || (this.vehicleData != null && this.vehicleData.getVehicleTicks() > 0);

        if (flying.hasPositionChanged()) {
            Vector3d currentPos = new Vector3d(
                    flying.getLocation().getX(),
                    flying.getLocation().getY(),
                    flying.getLocation().getZ()
            );

            // If player was in a vehicle, has pos & look, and wasn't a teleport, it's the 1.17 duplicate packet
            if (inVehicle) {
                return false;
            }

            if (this.lastFlyingPosition != null) {
                double threshold = getVersion().isOlderThan(ClientVersion.V_1_18_2) ? 0.03 : 0.0002;
                double dx = this.lastFlyingPosition.getX() - currentPos.getX();
                double dy = this.lastFlyingPosition.getY() - currentPos.getY();
                double dz = this.lastFlyingPosition.getZ() - currentPos.getZ();
                double distSq = dx * dx + dy * dy + dz * dz;

                // Check for 1.17+ duplicate movement packet:
                // Mojang sends PosRot on item interaction (attack, use item, bow spam)
                // where ground state does not change and position delta is less than threshold
                if (flying.hasRotationChanged()
                        && flying.isOnGround() == this.lastFlyingOnGround
                        && distSq < threshold * threshold) {
                    return true;
                }
            }

            // Valid non-duplicate movement with position update
            this.lastFlyingPosition = currentPos;
            this.lastFlyingOnGround = flying.isOnGround();
            return false;
        }

        // Packet does not have position (PLAYER_ROTATION or PLAYER_FLYING)
        this.lastFlyingOnGround = flying.isOnGround();
        return false;
    }

    public WrapperPlayClientPlayerFlying getWrapperPlayClientPlayerFlying(PacketReceiveEvent event) {
        if (event.getLastUsedWrapper() instanceof WrapperPlayClientPlayerFlying) {
            return (WrapperPlayClientPlayerFlying) event.getLastUsedWrapper();
        }
        WrapperPlayClientPlayerFlying flying;
        if (event.getPacketType().equals(PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION)) {
            flying = new WrapperPlayClientPlayerPositionAndRotation(event);
        } else if (event.getPacketType().equals(PacketType.Play.Client.PLAYER_POSITION)) {
            flying = new WrapperPlayClientPlayerPosition(event);
        } else if (event.getPacketType().equals(PacketType.Play.Client.PLAYER_ROTATION)) {
            flying = new WrapperPlayClientPlayerRotation(event);
        } else {
            flying = new WrapperPlayClientPlayerFlying(event);
        }
        return flying;
    }

    public void kick(String reason) {
        final Player target = this.player;

        if (target == null) return;

        final String formattedReason = ChatUtils.format(reason);

        Runnable disconnect = () -> {
            if (!target.isOnline()) return;

            try {
                target.kickPlayer(formattedReason);
            } catch (Throwable ignored) {
                forceCloseConnection(target, formattedReason);
                return;
            }

            // PlayerKickEvent can be cancelled by another plugin. Verify the Bukkit
            // kick completed, then close the connection directly if it did not.
            TaskUtils.playerLater(target, 1L, () -> {
                if (target.isOnline()) {
                    forceCloseConnection(target, formattedReason);
                }
            });
        };

        if (TaskUtils.isOwnedByCurrentRegion(target)) {
            disconnect.run();
        } else {
            TaskUtils.player(target, disconnect);
        }
    }

    private void forceCloseConnection(Player target, String formattedReason) {
        try {
            User user = PacketEvents.getAPI().getPlayerManager().getUser(target);

            if (user == null) return;

            user.sendPacketSilently(new WrapperPlayServerDisconnect(
                    LEGACY_COMPONENT_SERIALIZER.deserialize(formattedReason)
            ));
            user.closeConnection();
        } catch (Throwable ignored) {
        }
    }

    public UUID getUUID() {
        return this.uuid;
    }

    public void reloadChecks() {
        this.checkHolder.registerAll();
    }

    /**
     * Publishes the next tick. Called by {@link me.arrow.tasks.TickTask} on the
     * main thread; the packet thread only ever reads the published instance.
     */
    public void handleTick(long currentTime) {
        this.tickState = this.tickState.next(currentTime);

        if (Config.Setting.DEBUG.getBoolean()) player.sendMessage("CurrentTime: " + currentTime);
    }

    /**
     * The number of ticks this profile has been alive for.
     *
     * <p>{@code 0} while the instance is still being constructed: other field
     * initializers (the {@link EventTimer}s) call this before {@code tickState}
     * is assigned.</p>
     */
    public int getTick() {
        final TickSnapshot state = this.tickState;

        return state == null ? 0 : state.getTick();
    }

    public Exempt isExempt() {
        return exempt;
    }

    public boolean shouldCancel() {

        if (player.getAllowFlight() && player.isFlying()) {
            if (Config.Setting.DEBUG.getBoolean()) OtherUtility.log("Profile: cancelling for flying");
        }

        if (getLastFlightToggleTimer().hasNotPassed(40)) {
            if (Config.Setting.DEBUG.getBoolean()) OtherUtility.log("Profile: cancelling for flying timer, " + getLastFlightToggleTimer().getTick());
        }

        if (player.getGameMode() == GameMode.CREATIVE
                || player.getGameMode() == GameMode.SPECTATOR) {
            if (Config.Setting.DEBUG.getBoolean()) OtherUtility.log("Profile: cancelling for gamemode " + player.getGameMode());
        }

        return (player.getAllowFlight() && player.isFlying())
                || getLastFlightToggleTimer().hasNotPassed(40)
                || player.getGameMode() == GameMode.CREATIVE
                || player.getGameMode() == GameMode.SPECTATOR
                //|| !Arrow.getInstance().getNmsManager().getNmsInstance().isChunkLoaded(movementData.getLocation().getWorld(), (int) movementData.getLocation().getX(), (int) movementData.getLocation().getZ())
                //|| isExempt().isSetback()
                ;
    }

    public boolean isSword(ItemStack itemStack) {
        return itemStack.getType() == Material.WOODEN_SWORD
                || itemStack.getType() == Material.STONE_SWORD
                || itemStack.getType() == Material.GOLDEN_SWORD
                || itemStack.getType() == Material.IRON_SWORD
                || itemStack.getType() == Material.DIAMOND_SWORD
                || itemStack.getType() == Material.NETHERITE_SWORD;
    }

    public ItemStack getPlayerHead() {
        ItemStack item = new ItemStack(Material.SKELETON_SKULL, 1, (short) 3);
        SkullMeta skull = (SkullMeta) item.getItemMeta();
        skull.setOwner(player.getName());
        item.setItemMeta(skull);
        return item;
    }

    private volatile boolean airBridging;

    public boolean isAirBridging(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }

        Location checkLocation = location.clone().subtract(0.0D, 3.0D, 0.0D);

        Material mat = CollisionUtils.getMaterial(new CustomLocation(checkLocation));;
        return MaterialType.isMaterial(mat.name(), MaterialType.AIR);
    }

    public void sendPacket(WrapperPlayServerWindowConfirmation wrapperPlayServerPing) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(getPlayer(), wrapperPlayServerPing);
        //Bukkit.broadcastMessage(getPlayer().getName()+", sent transaction. ActionID: "+wrapperPlayServerPing.getActionId() + " Window ID: " + wrapperPlayServerPing.getWindowId() + " clientVer " + wrapperPlayServerPing.getClientVersion());
    }
    public void sendPacket(WrapperPlayServerMultiBlockChange wrapperPlayServerMultiBlockChange) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(getPlayer(), wrapperPlayServerMultiBlockChange);
        //Bukkit.broadcastMessage(getPlayer().getName()+", sent transaction. ActionID: "+wrapperPlayServerPing.getActionId() + " Window ID: " + wrapperPlayServerPing.getWindowId() + " clientVer " + wrapperPlayServerPing.getClientVersion());
    }

    public void sendPacket(WrapperPlayServerPing wrapperPlayServerPing) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(getPlayer(), wrapperPlayServerPing);
        //Bukkit.broadcastMessage(getPlayer().getName()+", sent ping. id: "+wrapperPlayServerPing.getId()  + " clientVer " + wrapperPlayServerPing.getClientVersion());
    }

    public void sendPacket(WrapperPlayServerParticle wrapperPlayServerParticle) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(getPlayer(), wrapperPlayServerParticle);
    }

    public boolean isOnGhostBlock() {

        if ( (movementData.getFallDistance() > 1.3 && (movementData.getCustomAirTicks() > 5 && movementData.getClientAirTicks() == 0))
                || (movementData.getLastFallDistance() > 1.3 && ( movementData.getCustomAirTicks() > 5 && movementData.getClientAirTicks() == 0))) return false;

        //if (CollisionUtils.isNearEdge(movementData.getLocation()) && movementData.getCustomAirTicks() < 3) isGhostBlock = false;

        return movementData.isCustomInAir()
                && movementData.isOnGround()
                && getTick() > 20
                && movementData.getCustomAirTicks() >= 4
                && !isExempt().isTeleports()
                && isExempt().isRespawned()
                && !isExempt().isDead()
                && !isBouncingOnSlime()

                && (movementData.getLocation().getY() - Math.floor(movementData.getLocation().getY()) != 0.60000002384186
                        ||
                        (
                                (movementData.getLocation().getY() - Math.floor(movementData.getLocation().getY()) == 0)
                                && movementData.getCustomAirTicks() >= 10
                        )
                );
    }


    //1.8

    public int getPing() {
        Player player = getPlayer();

        if (player == null) {
            return 0;
        }

        try {
            Object value = player.getClass().getMethod("getPing").invoke(player);

            if (value instanceof Number) {
                return Math.max(0, ((Number) value).intValue());
            }
        } catch (Throwable ignored) {
        }

        try {
            Object handle = player.getClass().getMethod("getHandle").invoke(player);

            try {
                Object value = handle.getClass().getField("ping").get(handle);

                if (value instanceof Number) {
                    return Math.max(0, ((Number) value).intValue());
                }
            } catch (Throwable ignored) {
            }

            try {
                Object value = handle.getClass().getField("latency").get(handle);

                if (value instanceof Number) {
                    return Math.max(0, ((Number) value).intValue());
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }

        return 0;
    }

    public boolean isWearingFunctionalElytra() {
        try {
            ServerVersion serverVersion = PacketEvents.getAPI().getServerManager().getVersion();
            if (serverVersion.isNewerThanOrEquals(ServerVersion.V_1_9)) {
                ItemStack chestplate = this.snapshot.getChestplate();

                return chestplate != null &&
                        chestplate.getType() == Material.ELYTRA;
            }
            return false;
        } catch (NoSuchFieldError ignored) {
            return false;
        }
    }

    public boolean isBedrockPlayer() {

        Boolean cached = this.bedrockPlayer;

        if (cached != null) return cached;

        boolean bedrock = detectBedrockPlayer();

        this.bedrockPlayer = bedrock;

        return bedrock;
    }

    /**
     * Floodgate and Geyser look the player up through their APIs. Checks ask this
     * for every flagged packet, so the answer is detected once and cached.
     */
    private boolean detectBedrockPlayer() {

        if (Arrow.getInstance().isFloodgatePresent()) {
            FloodgateApi api = FloodgateApi.getInstance();
            if (api != null && api.isFloodgatePlayer(getUUID())) return true;
        }

        if (Arrow.getInstance().isGeyserPresent()) {
            try {
                return GeyserApi.api().isBedrockPlayer(getUUID());
            } catch (Throwable ignored) {}
        }

        return this.player != null && this.player.getName().contains(".");
    }

    public int getClientPPS() {
        return clientPacketTracker.getPPS();
    }

    public int getServerPPS() {
        return serverPacketTracker.getPPS();
    }

    public long getTotalClientPackets() {
        return clientPacketTracker.getTotalPackets();
    }

    public long getTotalServerPackets() {
        return serverPacketTracker.getTotalPackets();
    }

    public static class PacketRateTracker {
        private final int[] buckets = new int[10];
        private final long[] bucketTimes = new long[10];
        private final Object lock = new Object();
        private long totalPackets = 0;

        public void addPacket() {
            long now = System.currentTimeMillis();
            long slot = now / 100L;
            int idx = (int) (slot % 10);

            synchronized (lock) {
                totalPackets++;
                if (bucketTimes[idx] != slot) {
                    bucketTimes[idx] = slot;
                    buckets[idx] = 1;
                } else {
                    buckets[idx]++;
                }
            }
        }

        public int getPPS() {
            long now = System.currentTimeMillis();
            long currentSlot = now / 100L;
            int total = 0;

            synchronized (lock) {
                for (int i = 0; i < 10; i++) {
                    if (currentSlot - bucketTimes[i] < 10) {
                        total += buckets[i];
                    }
                }
            }
            return total;
        }

        public long getTotalPackets() {
            synchronized (lock) {
                return totalPackets;
            }
        }
    }

}
