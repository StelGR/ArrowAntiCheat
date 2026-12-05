package me.arrow.backend.bukkit.listener;

import me.arrow.Arrow;
import me.arrow.checks.impl.misc.interact.InteractB;
import me.arrow.checks.types.Check;
import me.arrow.core.event.CoreEventProcessor;
import me.arrow.enums.MsgType;
import me.arrow.enums.Permissions;
import me.arrow.files.Config;
import me.arrow.managers.profile.Profile;
import me.arrow.backend.bukkit.PlatformBackend;
import me.arrow.utils.CollisionUtils;
import me.arrow.utils.TaskUtils;
import me.arrow.utils.custom.materials.MaterialType;
import me.arrow.utils.versionutils.VersionUtils;
import me.arrow.utils.versionutils.impl.VelocityClientVersionBridge;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static me.arrow.utils.customutils.OtherUtility.*;


//only really using it for the test server mode, but it needs alot of clean up, also using it for Interact B cus it's much harder to make that on a packet specific check, but yet again, i may just be retarded

public class GeneralEventListener implements Listener {

    private final CoreEventProcessor coreEvents = new CoreEventProcessor();

    /**
     * Death, respawn and teleport change state that checks read from the
     * packet thread. Refresh the snapshot here so those flags do not lag a tick.
     */
    private static void refreshSnapshot(Player player) {
        if (player == null) return;
        Arrow arrow = Arrow.getInstance();
        if (arrow == null || arrow.getProfileManager() == null) return;
        Profile profile = arrow.getProfileManager().getProfile(player);
        if (profile != null) profile.refreshSnapshot();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent event) {
        this.processEvent(event);
        refreshSnapshot(event.getEntity() instanceof Player ? (Player) event.getEntity() : null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent event) {
        this.processEvent(event);
        refreshSnapshot(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!event.isCancelled()) {
            Profile profile = Arrow.getInstance().getProfileManager().getProfile(event.getPlayer());
            if (profile != null) {
                Block placedBlock = event.getBlockPlaced();
                if (profile.getActionData() != null) {
                    profile.getActionData().confirmAcceptedUnderPlace(
                            placedBlock.getX(), placedBlock.getY(), placedBlock.getZ(),
                            placedBlock.getType(), placedBlock.getWorld()
                    );
                }
                if (profile.getBlockProcessor() != null) {
                    profile.getBlockProcessor().confirmAcceptedBlockPlacement(
                            placedBlock.getX(), placedBlock.getY(), placedBlock.getZ()
                    );
                }
            }
        }
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockBreak(BlockBreakEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClickEvent(InventoryClickEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onOpenEvent(InventoryOpenEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onReel(PlayerFishEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteractEvent(PlayerInteractEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        this.processEvent(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        this.processEvent(event);
        refreshSnapshot(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        this.processEvent(event);
        refreshSnapshot(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerPreJoin(AsyncPlayerPreLoginEvent event) {
        this.processEvent(event);
    }

//    @EventHandler(priority = EventPriority.MONITOR)
//    public void onPlayerPreJoin(PlayerPreLoginEvent event) {
//        this.processEvent(event);
//    }

    void processEvent(Event event) {
        process(event);
    }

    private final java.util.Set<UUID> sentJoinVersionAlert = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.Map<UUID, TaskUtils.CancellableTask> joinVersionTasks = new java.util.concurrent.ConcurrentHashMap<>();

    void process(Event event) {
//        if (event instanceof PlayerPreLoginEvent) {
//            if (!Arrow.getInstance().isHasLoaded() && !Arrow.isReloading()) ((PlayerPreLoginEvent) event).disallow(PlayerPreLoginEvent.Result.KICK_OTHER,"Server is still loading, please try again later");
//        }

        if (event instanceof PlayerJoinEvent) {
            PlayerJoinEvent joinEvent = (PlayerJoinEvent) event;
            final Player joiningPlayer = joinEvent.getPlayer();
            final UUID joiningUuid = joiningPlayer.getUniqueId();

            sentJoinVersionAlert.remove(joiningUuid);

            TaskUtils.CancellableTask oldTask = joinVersionTasks.remove(joiningUuid);
            if (oldTask != null) {
                oldTask.cancel();
            }

            final TaskUtils.CancellableTask[] retryTask = new TaskUtils.CancellableTask[1];

            retryTask[0] = TaskUtils.playerTimer(joiningPlayer, 1L, 2L, new Runnable() {
                private int tries = 0;

                @Override
                public void run() {
                    Player p = PlatformBackend.get().getServer().getPlayer(joiningUuid);

                    if (p == null || !p.isOnline()) {
                        cancelSelf();
                        return;
                    }

                    Profile joiningProfile = Arrow.getInstance().getProfileManager().getProfile(p);

                    if (joiningProfile == null) {
                        tries++;

                        if (tries >= 40) {
                            cancelSelf();
                        }

                        return;
                    }

                    tries++;

                    if (!VelocityClientVersionBridge.hasVersion(p) && tries < 40) {
                        return;
                    }

                    if (!sentJoinVersionAlert.add(joiningUuid)) {
                        cancelSelf();
                        return;
                    }

                    joiningProfile.setVersion(VersionUtils.getClientVersion(p));

                    String displayName = p.getDisplayName();
                    String client = joiningProfile.getClient();

                    String version = joiningProfile.getVersion() == null
                            ? "Unknown"
                            : joiningProfile.getVersion().getReleaseName();

                    for (Player receiver : PlatformBackend.get().getServer().getOnlinePlayers()) {
                        if (receiver == null) continue;

                        TaskUtils.player(receiver, () -> {
                            if (!receiver.isOnline()) return;

                            if (receiver.hasPermission(Permissions.ALERTS.getPermission())) {
                                receiver.sendMessage(translate(Arrow.getInstance().getThemeManager().getTheme().getPrefix()
                                        + MsgType.MAIN_THEME_COLOR.getMessage() + displayName
                                        + MsgType.SECOND_THEME_COLOR.getMessage() + " is joining with "
                                        + MsgType.MAIN_THEME_COLOR.getMessage() + client
                                        + MsgType.SECOND_THEME_COLOR.getMessage() + " on "
                                        + MsgType.MAIN_THEME_COLOR.getMessage() + version));
                            }

                            if (receiver.equals(p)) return;

                            Profile otherProfile = Arrow.getInstance().getProfileManager().getProfile(receiver);
                            if (otherProfile == null) return;

                            coreEvents.trackEachOther(joiningProfile, otherProfile);
                        });
                    }

                    cancelSelf();
                }

                private void cancelSelf() {
                    TaskUtils.CancellableTask task = joinVersionTasks.remove(joiningUuid);

                    if (task != null) {
                        task.cancel();
                    }

                    if (retryTask[0] != null) {
                        retryTask[0].cancel();
                    }
                }
            });

            joinVersionTasks.put(joiningUuid, retryTask[0]);
        }

        if (event instanceof PlayerQuitEvent) {
            Player quitting = ((PlayerQuitEvent) event).getPlayer();
            Profile quittingProfile = Arrow.getInstance().getProfileManager().getProfile(quitting);



            if (quittingProfile != null) {
                coreEvents.clearTrackedEntities(quittingProfile);
                VelocityClientVersionBridge.remove(quitting);
            }

            sentJoinVersionAlert.remove(quitting.getUniqueId());

            TaskUtils.CancellableTask task = joinVersionTasks.remove(quitting.getUniqueId());
            if (task != null) {
                task.cancel();
            }

            // Remove quitting player from all other players' trackedEntities
            for (Player online : PlatformBackend.get().getServer().getOnlinePlayers()) {
                if (online.equals(quitting)) continue; // skip self (already offline anyway)

                Profile otherProfile = Arrow.getInstance().getProfileManager().getProfile(online);
                if (otherProfile == null) continue;

                coreEvents.playerLeft(quitting.getUniqueId(), quitting.getEntityId(), otherProfile);
            }

           // OtherUtility.log("Removed " + quitting.getName() + " from all trackedEntities.");
        }

        if (event instanceof PlayerFishEvent) {
            try {
                if (((PlayerFishEvent) event).getState() == PlayerFishEvent.State.REEL_IN && ((PlayerFishEvent) event).getHook().getHookedEntity() instanceof Player) {
                    Player target = (Player) ((PlayerFishEvent) event).getHook().getHookedEntity();
                    Profile user = Arrow.getInstance().getProfileManager().getProfile(target);
                    if (user != null) {
                        user.getReelingTicks().reset();
                    }
                }
            } catch (NoSuchFieldError | NoSuchMethodError ignored) {}
        }


        if (event instanceof EntityDamageEvent) {
            EntityDamageEvent damageEvent = (EntityDamageEvent) event;
            if (!(damageEvent.getEntity() instanceof Player)) return;

            Profile user = Arrow.getInstance().getProfileManager().getProfile((Player) damageEvent.getEntity());

            if (user != null) {
                user.getDamageData().record(damageEvent);

                if (damageEvent.getCause() == EntityDamageEvent.DamageCause.PROJECTILE) {
                    user.getLastShotByArrowTimer().reset();
                }

                if (damageEvent.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                    user.getLastAttackByEntityTimer().reset();
                    int ticks = user.getCombatData().getCancelTicks();
                    if (damageEvent.isCancelled()) {
                        ticks += (ticks < 20 ? 1 : 0);
                    } else {
                        ticks -= (ticks > 0 ? 5 : 0);
                    }
                    user.getCombatData().setCancelTicks(ticks);
                }

            }

        }

        if (event instanceof PlayerRespawnEvent) {
            Profile user = Arrow.getInstance().getProfileManager().getProfile(((PlayerRespawnEvent) event).getPlayer());

            if (user != null) {
                coreEvents.playerRespawned(user);
            }
        }

        if (event instanceof BlockBreakEvent) {
            BlockBreakEvent blockBreakEvent = (BlockBreakEvent) event;
            Profile user = Arrow.getInstance().getProfileManager().getProfile(blockBreakEvent.getPlayer());

            if (user != null) {
                user.getLastBlockBreakTimer().reset();

                for (Check check : user.getCheckHolder().getChecks()) {
                    String classname = check.getCheckName() + check.getCheckType();

                    if (classname.equals(InteractB.class.getSimpleName())) {
                        if (check.isEnabled()) {
                            Player player = user.getPlayer();
                            Block targetBlock = blockBreakEvent.getBlock();

                            if (isBedBlock(targetBlock)) {
                                BedBreakRayResult rayResult = getBedBreakRayResult(player, targetBlock, 8.0D);

                                if (!rayResult.allowed()) {
                                    blockBreakEvent.setCancelled(true);

                                    TaskUtils.taskAsync(() -> check.fail("Breaking bed through block",
                                            "eyeLocation " + MsgType.MAIN_THEME_COLOR.getMessage() + player.getEyeLocation().toVector()
                                                    + "\ntargetLocation " + MsgType.MAIN_THEME_COLOR.getMessage() + new Vector(targetBlock.getX() + 0.5D, targetBlock.getY() + 0.5D, targetBlock.getZ() + 0.5D)
                                                    + "\nhitBlock " + MsgType.MAIN_THEME_COLOR.getMessage() + (rayResult.hitBlock() == null ? "none" : rayResult.hitBlock().getType().name())
                                                    + "\nhitLocation " + MsgType.MAIN_THEME_COLOR.getMessage() + rayResult.hitLocation()
                                                    + "\ntargetBlock " + MsgType.MAIN_THEME_COLOR.getMessage() + targetBlock.getType().name()
                                                    + "\ndistance " + MsgType.MAIN_THEME_COLOR.getMessage() + player.getEyeLocation().distance(targetBlock.getLocation().add(0.5D, 0.5D, 0.5D))));

                                }
                            }
                        }

                        break;
                    }
                }
            }
        }

        if (event instanceof InventoryClickEvent) {
            try {
                // getWhoClicked() returns HumanEntity — use reflection to avoid direct InventoryView type usage
                Object whoClicked = ((InventoryClickEvent) event).getWhoClicked();

                // call getOpenInventory()
                Method getOpenInv = whoClicked.getClass().getMethod("getOpenInventory");
                Object view = getOpenInv.invoke(whoClicked);
                if (view == null) return;

                // call getTitle() on the view
                Method getTitle = view.getClass().getMethod("getTitle");
                String title = (String) getTitle.invoke(view);

                if (title != null && (title.contains("Arrow") || title.contains("Player: "))) {
                    ((InventoryClickEvent) event).setCancelled(true);
                }
            } catch (ReflectiveOperationException ex) {
                // reflection failed — fallback: try event.getView().getTitle() if available
                try {
                    String title = ((InventoryClickEvent) event).getView().getTitle(); // may throw LinkageError on mismatch
                    if (title.contains("Arrow") || title.contains("Player: ")) {
                        ((InventoryClickEvent) event).setCancelled(true);
                    }
                } catch (Throwable t) {
                    me.arrow.managers.errors.ErrorMonitor.report("GeneralEventListener", "caught-exception", t);
                }
            }
        }

        if (event instanceof InventoryOpenEvent) {
            Player player = (Player) ((InventoryOpenEvent) event).getPlayer();
            Profile user = Arrow.getInstance().getProfileManager().getProfile(player.getUniqueId());

            if (user != null) {
                coreEvents.setInventoryOpen(user, true);
            }
        }
        if (event instanceof InventoryCloseEvent) {
            Player player = (Player) ((InventoryCloseEvent) event).getPlayer();
            Profile user = Arrow.getInstance().getProfileManager().getProfile(player.getUniqueId());

            if (user != null) {
                coreEvents.setInventoryOpen(user, false);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        try {
            Player player = event.getPlayer();

            TaskUtils.playerLater(player, 40L, () -> {
                if (!player.isOnline()) return;

                if (!Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
                    return;
                }

                String worldName = Config.Setting.TEST_SERVER_MODE_WORLD.getString();
                World testWorld = PlatformBackend.get().getServer().getWorld(worldName);
                if (testWorld == null) {
                    player.sendMessage(translate("&cTest server mode is enabled, but its configured world '"
                            + worldName + "' is not loaded. Set test_server_mode.world to an existing world."));
                    Bukkit.getLogger().warning("[Arrow] Test server mode is enabled, but configured world '"
                            + worldName + "' is not loaded.");
                    return;
                }

                Location spawn = parseLocation(
                        Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_SPAWN.getString(),
                        worldName
                );

                TaskUtils.teleport(player, spawn, PlayerTeleportEvent.TeleportCause.PLUGIN, () -> {
                    if (!player.isOnline()) return;

                    player.sendMessage(translate("&7Test server mode is &cENABLED&7. You have been warned."));

                    if (Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean()
                            && Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ITEMS.getBoolean()) {
                        giveTestItems(player);
                        player.setGameMode(GameMode.SURVIVAL);
                    }
                });
            });

        } catch (Exception exception) {
            me.arrow.managers.errors.ErrorMonitor.report("GeneralEventListener", "caught-exception", exception);
        }
    }


    @EventHandler
    public void onBlockPlace2(BlockPlaceEvent event) {
        if (Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean() && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
            String[] corners = Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_REGION.getString().split(" \\| ");
            if (event.getPlayer().getWorld().getName().equals(Config.Setting.TEST_SERVER_MODE_WORLD.getString())
                    && event.getPlayer().getGameMode() == GameMode.SURVIVAL
                    && !isLocationInRegion(event.getBlockPlaced().getLocation(),
                    parseLocation(corners[0], Config.Setting.TEST_SERVER_MODE_WORLD.getString()),
                    parseLocation(corners[1], Config.Setting.TEST_SERVER_MODE_WORLD.getString()))) {
                event.setCancelled(true);
            }
            else if (event.getPlayer().getWorld().getName().equals(Config.Setting.TEST_SERVER_MODE_WORLD.getString())
                    && event.getPlayer().getGameMode() == GameMode.SURVIVAL
                    && Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ITEMS.getBoolean()
                    && isLocationInRegion(event.getBlockPlaced().getLocation(),
                    parseLocation(corners[0], Config.Setting.TEST_SERVER_MODE_WORLD.getString()),
                    parseLocation(corners[1], Config.Setting.TEST_SERVER_MODE_WORLD.getString()))
                    && !event.isCancelled()) {
                Player player = event.getPlayer();
                Block placedBlock = event.getBlockPlaced();

                if (placedBlock.getType() == Material.DIAMOND_BLOCK) {
                    Location placedLocation = placedBlock.getLocation();

                    TaskUtils.regionLater(placedLocation, 100L, () -> {
                        placedBlock.setType(Material.AIR);

                        TaskUtils.player(player, () -> {
                            if (!player.isOnline()) return;
                            player.getInventory().addItem(new ItemStack(Material.DIAMOND_BLOCK, 1));
                        });
                    });
                }
            }
        }
    }

    @EventHandler
    public void onItemUse(PlayerInteractEvent event) {
        if (!Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean()
                || !Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
            return;
        }

        Player player = event.getPlayer();
        String worldName = Config.Setting.TEST_SERVER_MODE_WORLD.getString();

        if (!player.getWorld().getName().equals(worldName) || player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }

        String[] corners = Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_REGION.getString().split(" \\| ");
        Location corner1 = parseLocation(corners[0], worldName);
        Location corner2 = parseLocation(corners[1], worldName);

        boolean insideRegion = isLocationInRegion(player.getLocation(), corner1, corner2);
        if (insideRegion) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null) {
            return;
        }

        Material type = item.getType();

        Material waterBucket = Material.matchMaterial("WATER_BUCKET");
        Material lavaBucket = Material.matchMaterial("LAVA_BUCKET");
        Material flintAndSteel = Material.matchMaterial("FLINT_AND_STEEL");
        Material fireCharge = Material.matchMaterial("FIRE_CHARGE");
        Material powderSnowBucket = Material.matchMaterial("POWDER_SNOW_BUCKET");

        if ((waterBucket != null && type == waterBucket)
                || (lavaBucket != null && type == lavaBucket)
                || (flintAndSteel != null && type == flintAndSteel)
                || (fireCharge != null && type == fireCharge)
                || (powderSnowBucket != null && type == powderSnowBucket)) {
            event.setCancelled(true);
        }
    }



    private void giveTestItems(Player player) {
        player.getInventory().clear();

        // Always available
        addUnbreakableItem(player, "DIAMOND_SWORD");
        addUnbreakableItem(player, "FISHING_ROD");
        addUnbreakableItemWithEnchantments(player, new String[]{"BOW"}, new String[]{"INFINITY", "ARROW_INFINITE"}, 1);

        player.getInventory().setItem(9, new ItemStack(Material.ARROW, 1));
        addItem(player, 64, "DIAMOND_BLOCK");
        addItem(player, 1, "WATER_BUCKET");
        addItem(player, 1, "LAVA_BUCKET");

        // 1.9+
        addUnbreakableItem(player, "SHIELD");
        addUnbreakableItem(player, "DIAMOND_AXE");
        addItem(player, 64, "FIREWORK_ROCKET", "FIREWORK"); // 1.8 fallback
        addUnbreakableItemWithEnchantments(player, new String[]{"ELYTRA"}, new String[]{"UNBREAKING", "DURABILITY"}, 3);

        // 1.13+
        addUnbreakableItemWithEnchantments(player, new String[]{"TRIDENT"}, new String[]{"RIPTIDE"}, 3);

        // 1.16+
        addUnbreakableItemWithEnchantments(player, new String[]{"NETHERITE_BOOTS"}, new String[]{"DEPTH_STRIDER"}, 3);

        // 1.17+
        addUnbreakableItem(player, "POWDER_SNOW_BUCKET");

        // 1.21+
        addItem(player, 64, "WIND_CHARGE");
        addUnbreakableItemWithEnchantments(player, new String[]{"MACE"}, new String[]{"WIND_BURST"}, 3);

        // 1.21.1+
        addUnbreakableItemWithEnchantments(player, new String[]{"WOODEN_SPEAR"}, new String[]{"LUNGE"}, 3);
        addUnbreakableItemWithEnchantments(player, new String[]{"NETHERITE_SPEAR"}, new String[]{"LUNGE"}, 3);
    }

    private void addItem(Player player, int amount, String... materialNames) {
        Material material = firstMaterial(materialNames);
        if (material == null) return;
        player.getInventory().addItem(new ItemStack(material, amount));
    }

    private void addUnbreakableItem(Player player, String... materialNames) {
        Material material = firstMaterial(materialNames);
        if (material == null) return;
        player.getInventory().addItem(createUnbreakableItem(material));
    }

    private void addUnbreakableItemWithEnchantments(Player player, String[] materialNames, String[] enchantNames, int level) {
        Material material = firstMaterial(materialNames);
        if (material == null) return;

        ItemStack itemStack = createUnbreakableItem(material);
        org.bukkit.inventory.meta.ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) return;

        Enchantment enchantment = firstEnchantment(enchantNames);
        if (enchantment != null) {
            boolean added = itemMeta.addEnchant(enchantment, level, true);
            itemStack.setItemMeta(itemMeta);

            if (!added || !itemStack.containsEnchantment(enchantment)) {
                itemStack.addUnsafeEnchantment(enchantment, level);
            }
        }

        // Re-apply after every metadata/enchantment mutation. Modern item
        // components may otherwise lose the unbreakable component when meta is
        // replaced by another plugin/API implementation.
        itemStack = ensureUnbreakableItem(itemStack);

        player.getInventory().addItem(itemStack);
    }

    private Material firstMaterial(String... names) {
        for (String name : names) {
            Material material = Material.matchMaterial(name);

            if (material == null) {
                try {
                    material = Material.getMaterial(name);
                } catch (Throwable ignored) {
                }
            }

            if (material != null) return material;
        }

        return null;
    }

    private Enchantment firstEnchantment(String... names) {
        for (String name : names) {
            Enchantment enchantment = Enchantment.getByName(name);
            if (enchantment != null) return enchantment;

            if (name.equalsIgnoreCase("INFINITY")) {
                enchantment = Enchantment.getByName("ARROW_INFINITE");
                if (enchantment != null) return enchantment;
            }

            if (name.equalsIgnoreCase("UNBREAKING")) {
                enchantment = Enchantment.getByName("DURABILITY");
                if (enchantment != null) return enchantment;
            }
        }

        return null;
    }

    @EventHandler
    public void onBlockBreak2(BlockBreakEvent event) {
        if (Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean() && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
            String[] corners = Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_REGION.getString().split(" \\| ");
            if (event.getPlayer().getWorld().getName().equals(Config.Setting.TEST_SERVER_MODE_WORLD.getString())
                    && event.getPlayer().getGameMode() == GameMode.SURVIVAL
                    && !isLocationInRegion(event.getBlock().getLocation(),
                    parseLocation(corners[0], Config.Setting.TEST_SERVER_MODE_WORLD.getString()),
                    parseLocation(corners[1], Config.Setting.TEST_SERVER_MODE_WORLD.getString()))) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLowTrustDiamondMine(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Profile profile = Arrow.getInstance().getProfileManager().getProfile(player);
        if (profile == null || profile.getTrustFactor().getTrust() >= -50.0) return;

        String blockType = event.getBlock().getType().name();
        if (!blockType.equals("DIAMOND_ORE") && !blockType.equals("DEEPSLATE_DIAMOND_ORE")) return;
        if (ThreadLocalRandom.current().nextDouble() >= 0.30D) return;

        event.setDropItems(false);
        Location spawnLocation = event.getBlock().getLocation().add(0.5D, 0.5D, 0.5D);
        TaskUtils.regionLater(spawnLocation, 1L, () -> {
            if (spawnLocation.getWorld() == null) return;
            String remainingBlock = spawnLocation.getBlock().getType().name();
            if (remainingBlock.equals("DIAMOND_ORE") || remainingBlock.equals("DEEPSLATE_DIAMOND_ORE")) return;
            spawnLocation.getWorld().spawnEntity(spawnLocation, EntityType.CREEPER);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        try {
            if (Config.Setting.NEURAL_DAMAGE_REDUCTION.getBoolean()) {
                Player attacker = findPlayerAttacker(event.getDamager(), 0);
                if (attacker != null) {
                    Profile attackerProfile = Arrow.getInstance().getProfileManager().getProfile(attacker);
                    if (attackerProfile != null) {
                        double trust = attackerProfile.getTrustFactor().getTrust();
                        if (trust < 50.0) {
                            // Full damage at 50 trust, declining linearly to zero at -50.
                            double multiplier = Math.max(0.0, Math.min(1.0, (50.0 + trust) / 100.0));
                            event.setDamage(event.getDamage() * multiplier);
                        }
                    }
                }
            }

            if (event.getEntity() instanceof Player && event.getDamager() instanceof Player
                    && Config.Setting.TEST_SERVER_MODE_PREVENT_DAMAGE.getBoolean()
                    && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()
                    && event.getDamager().getWorld().getName().equals(Config.Setting.TEST_SERVER_MODE_WORLD.getString())) {
                event.setDamage(0.0);
            }

            if (event.getEntity() instanceof Player
                    && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                    && Config.Setting.TEST_SERVER_MODE_PREVENT_DAMAGE.getBoolean()
                    && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()
                    && event.getDamager().getWorld().getName().equals(Config.Setting.TEST_SERVER_MODE_WORLD.getString())) {
                event.setDamage(0.0);
            }
        } catch (Exception ignored) {
        }
    }

    private Player findPlayerAttacker(Entity entity, int depth) {
        if (entity == null || depth > 5) return null;
        if (entity instanceof Player) return (Player) entity;

        if (entity instanceof org.bukkit.entity.Projectile) {
            try {
                ProjectileSource shooter = ((org.bukkit.entity.Projectile) entity).getShooter();
                if (shooter instanceof Player) return (Player) shooter;
                if (shooter instanceof Entity) {
                    Player player = findPlayerAttacker((Entity) shooter, depth + 1);
                    if (player != null) return player;
                }
            } catch (Throwable ignored) {
            }
        }

        for (String methodName : new String[]{"getSource", "getOwner", "getShooter"}) {
            try {
                Object source = entity.getClass().getMethod(methodName).invoke(entity);
                if (source instanceof Player) return (Player) source;
                if (source instanceof Entity) {
                    Player player = findPlayerAttacker((Entity) source, depth + 1);
                    if (player != null) return player;
                }
            } catch (Throwable ignored) {
            }
        }

        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void Damage(EntityDamageEvent event) {
        if (event.getEntity().getType() == EntityType.PLAYER && event.getCause() != EntityDamageEvent.DamageCause.FALL){
            if (Config.Setting.TEST_SERVER_MODE_PREVENT_DAMAGE.getBoolean() && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()){
                if (event.getEntity().getWorld().equals(PlatformBackend.get().getServer().getWorld(Config.Setting.TEST_SERVER_MODE_WORLD.getString())))
                    event.setDamage(0.0);
            }
        }
        if (event.getEntity() instanceof Player && event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            if (Config.Setting.TEST_SERVER_MODE_PREVENT_DAMAGE.getBoolean() && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
                if (event.getEntity().getWorld().equals(PlatformBackend.get().getServer().getWorld(Config.Setting.TEST_SERVER_MODE_WORLD.getString()))){
                    event.getEntity().sendMessage(translate("&7You would have taken &c" + event.getDamage() + " &7fall damage."));
                    event.setDamage(0.0);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onServerPing(ServerListPingEvent event) {

        if (Config.Setting.TEST_SERVER_MODE_ENABLED_MOTD.getBoolean() && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
            event.setMotd(translate("&6Arrow AntiCheat &7test server mode\n&7This server is now set up to test &6Arrow"));
        }
    }

    @EventHandler
    public void onRocketUse(PlayerInteractEvent event) {
        if (!Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean()
                || !Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()
                || !Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ITEMS.getBoolean()) {
            return;
        }

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Material rocketMaterial = getMaterial("FIREWORK_ROCKET", "FIREWORK");
        if (rocketMaterial == null) return;

        ItemStack item = event.getItem();
        if (item == null || item.getType() != rocketMaterial) return;

        Player player = event.getPlayer();
        int slot = player.getInventory().getHeldItemSlot();

        TaskUtils.playerLater(player, 1L, () -> {
            if (!player.isOnline()) return;

            ItemStack inHand = player.getInventory().getItem(slot);
            if (inHand == null || inHand.getType() != rocketMaterial) return;

            inHand.setAmount(64);
            player.getInventory().setItem(slot, inHand);
            player.updateInventory();
        });
    }

    @EventHandler
    public void onWindChargeUse(PlayerInteractEvent event) {
        if (!Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean()
                || !Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()
                || !Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ITEMS.getBoolean()) {
            return;
        }

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Material windChargeMaterial = getMaterial("WIND_CHARGE");
        if (windChargeMaterial == null) return;

        ItemStack item = event.getItem();
        if (item == null || item.getType() != windChargeMaterial) return;

        Player player = event.getPlayer();
        int slot = player.getInventory().getHeldItemSlot();

        TaskUtils.taskLater(() -> {
            if (!player.isOnline()) return;

            ItemStack inHand = player.getInventory().getItem(slot);
            if (inHand == null || inHand.getType() != windChargeMaterial) return;

            inHand.setAmount(64);
            player.getInventory().setItem(slot, inHand);
            player.updateInventory();
        }, 1L);
    }


    private Material getMaterial(String... names) {
        for (String name : names) {
            Material material = Material.matchMaterial(name);
            if (material != null) return material;
        }
        return null;
    }

    @EventHandler
    public void onArrowUse(PlayerItemConsumeEvent event) {
        if (Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean() && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean() && Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ITEMS.getBoolean()) {
            Player player = event.getPlayer();
            // Ensure slot 9 always has 1 arrow
            ItemStack slot = player.getInventory().getItem(9);
            if (slot == null || slot.getType() != Material.ARROW || slot.getAmount() != 1) {
                player.getInventory().setItem(9, new ItemStack(Material.ARROW, 1));
            }
        }
    }


    @EventHandler
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (Config.Setting.TEST_SERVER_MODE_PREVENT_DAMAGE.getBoolean() && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
            if (event.getEntity() instanceof org.bukkit.entity.Player) {
                event.setCancelled(true);
                try {
                    event.getEntity().setFoodLevel(20);
                    event.getEntity().setSaturation(20);
                } catch (NoSuchMethodError ignored) {

                }
            }
        }
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!isTestServerBuildZoneEnabled()) return;

        event.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!isTestServerBuildZoneEnabled()) return;
        event.blockList().clear();
    }



    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!isTestServerBuildZoneEnabled()) return;

        try {
            if (event.getHitBlock() != null && event.getHitBlock().getType() == Material.DECORATED_POT) {
                event.setCancelled(true);
            }
        }
        catch (NoSuchFieldError | NoSuchMethodError ignored) {}
    }

    private boolean isTestServerBuildZoneEnabled() {
        return Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean() &&
                Config.Setting.TEST_SERVER_MODE_BUILD_ZONE_ENABLE.getBoolean();
    }

    private BedBreakRayResult getBedBreakRayResult(Player player, Block targetBlock, double maxDistance) {
        if (player == null || targetBlock == null) {
            return new BedBreakRayResult(false, null, null);
        } else {
            targetBlock.getWorld();
        }

        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();

        if (direction.lengthSquared() <= 0.0D) {
            return new BedBreakRayResult(false, null, null);
        }

        direction.normalize();

        BedBreakRayResult precise = getPreciseBukkitRayResult(player, targetBlock, eye, direction, maxDistance);

        if (precise != null) {
            return precise;
        }

        if (MaterialType.isMaterial(targetBlock.getType().name(), MaterialType.AIR)) return new BedBreakRayResult(true, null, null);

        return getFallbackRayResult(player, targetBlock, eye, direction, maxDistance);
    }

    private BedBreakRayResult getPreciseBukkitRayResult(Player player, Block targetBlock, Location eye, Vector direction, double maxDistance) {
        try {
            World world = player.getWorld();

            Class<?> fluidCollisionModeClass = Class.forName("org.bukkit.FluidCollisionMode");
            Object never = Enum.valueOf((Class<Enum>) fluidCollisionModeClass.asSubclass(Enum.class), "NEVER");

            java.lang.reflect.Method rayTraceBlocks = world.getClass().getMethod(
                    "rayTraceBlocks",
                    Location.class,
                    Vector.class,
                    double.class,
                    fluidCollisionModeClass,
                    boolean.class
            );

            Object result = rayTraceBlocks.invoke(world, eye, direction, maxDistance, never, true);

            if (result == null) {
                return new BedBreakRayResult(false, null, null);
            }

            java.lang.reflect.Method getHitBlock = result.getClass().getMethod("getHitBlock");
            java.lang.reflect.Method getHitPosition = result.getClass().getMethod("getHitPosition");

            Object hitBlockObject = getHitBlock.invoke(result);
            Object hitPositionObject = getHitPosition.invoke(result);

            Block hitBlock = hitBlockObject instanceof Block ? (Block) hitBlockObject : null;
            Vector hitPosition = hitPositionObject instanceof Vector ? (Vector) hitPositionObject : null;

            boolean allowed = isAllowedBedHit(hitBlock, targetBlock);

            return new BedBreakRayResult(allowed, hitBlock, hitPosition);
        } catch (Throwable ignored) {
        }

        try {
            World world = player.getWorld();

            java.lang.reflect.Method rayTraceBlocks = world.getClass().getMethod(
                    "rayTraceBlocks",
                    Location.class,
                    Vector.class,
                    double.class
            );

            Object result = rayTraceBlocks.invoke(world, eye, direction, maxDistance);

            if (result == null) {
                return new BedBreakRayResult(false, null, null);
            }

            java.lang.reflect.Method getHitBlock = result.getClass().getMethod("getHitBlock");
            java.lang.reflect.Method getHitPosition = result.getClass().getMethod("getHitPosition");

            Object hitBlockObject = getHitBlock.invoke(result);
            Object hitPositionObject = getHitPosition.invoke(result);

            Block hitBlock = hitBlockObject instanceof Block ? (Block) hitBlockObject : null;
            Vector hitPosition = hitPositionObject instanceof Vector ? (Vector) hitPositionObject : null;

            boolean allowed = isAllowedBedHit(hitBlock, targetBlock);

            return new BedBreakRayResult(allowed, hitBlock, hitPosition);
        } catch (Throwable ignored) {
        }

        return null;
    }

    private BedBreakRayResult getFallbackRayResult(Player player, Block targetBlock, Location eye, Vector direction, double maxDistance) {
        World world = player.getWorld();

        double step = 0.025D;
        Block lastBlock = null;

        for (double travelled = 0.0D; travelled <= maxDistance; travelled += step) {
            double x = eye.getX() + direction.getX() * travelled;
            double y = eye.getY() + direction.getY() * travelled;
            double z = eye.getZ() + direction.getZ() * travelled;

            if (!CollisionUtils.isChunkLoaded(new Location(world, floor(x), floor(y), floor(z)))) continue;

            Block block = world.getBlockAt(floor(x), floor(y), floor(z));

            if (block.equals(lastBlock)) {
                continue;
            }

            lastBlock = block;

            if (isIgnoredRayBlock(block)) {
                continue;
            }

            boolean allowed = isAllowedBedHit(block, targetBlock);
            return new BedBreakRayResult(allowed, block, new Vector(x, y, z));
        }

        return new BedBreakRayResult(false, null, null);
    }

    private boolean isAllowedBedHit(Block hitBlock, Block targetBlock) {
        if (hitBlock == null || targetBlock == null) {
            return false;
        }

        if (targetBlock.getType().name().equals(MaterialType.AIR.name())
                || hitBlock.getType().name().equals(MaterialType.AIR.name())
        ) return true;

        if (hitBlock.equals(targetBlock)) {
            return true;
        }

        if (!isBedBlock(hitBlock) || !isBedBlock(targetBlock)) {
            return false;
        }

        if (!hitBlock.getWorld().equals(targetBlock.getWorld())) {
            return false;
        }



        return hitBlock.getLocation().distanceSquared(targetBlock.getLocation()) <= 2.01D;
    }

    private boolean isIgnoredRayBlock(Block block) {
        if (block == null) {
            return true;
        }

        Material type = block.getType();

        if (type == Material.AIR) {
            return true;
        }

        String name = type.name();

        if (name.equals("CAVE_AIR") || name.equals("VOID_AIR")) {
            return true;
        }

        if (name.equals("LIGHT") || name.equals("STRUCTURE_VOID")) {
            return true;
        }

        if (block.isLiquid()) {
            return true;
        }

        return name.contains("TALL_GRASS")
                || name.endsWith("_GRASS")
                || name.contains("FLOWER")
                || name.contains("SAPLING")
                || name.contains("MUSHROOM")
                || name.contains("CARPET")
                || name.contains("TORCH")
                || name.contains("BUTTON")
                || name.contains("PRESSURE_PLATE")
                || name.contains("SIGN")
                || name.contains("BANNER");
    }

    private int floor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    private static class BedBreakRayResult {
        boolean allowed;
        Block hitBlock;
        Vector hitLocation;

        private BedBreakRayResult(boolean allowed, Block hitBlock, Vector hitLocation) {
            this.allowed = allowed;
            this.hitBlock = hitBlock;
            this.hitLocation = hitLocation;
        }

        private boolean allowed() {
            return allowed;
        }

        private Block hitBlock() {
            return hitBlock;
        }

        private Vector hitLocation() {
            return hitLocation;
        }
    }

    private boolean isBedBlock(Block block) {
        if (block == null) {
            return false;
        }

        String name = block.getType().name();

        return name.equals("BED_BLOCK")
                || name.equals("BED")
                || name.endsWith("_BED");
    }
}
