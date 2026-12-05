package me.arrow;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import lombok.Getter;
import lombok.Setter;
import me.arrow.api.internal.ArrowAPIImpl;
import me.arrow.backend.bukkit.command.CommandManager;
import me.arrow.backend.bukkit.command.Stuck;
import me.arrow.files.Checks;
import me.arrow.files.Config;
import me.arrow.files.commentedfiles.CommentedFileConfiguration;
import me.arrow.backend.bukkit.listener.GeneralEventListener;
import me.arrow.backend.bukkit.listener.NetworkListener;
import me.arrow.backend.bukkit.listener.ProfileListener;
import me.arrow.backend.bukkit.listener.ViolationListener;
import me.arrow.managers.AlertManager;
import me.arrow.managers.errors.ErrorMonitor;
import me.arrow.managers.logs.LogManager;
import me.arrow.managers.profile.ProfileManager;
import me.arrow.managers.profiler.Profiler;
import me.arrow.managers.themes.ThemeManager;
import me.arrow.backend.bukkit.nms.NmsManager;
import me.arrow.playerdata.cache.ChunkCache;import me.arrow.playerdata.data.impl.RodData;
import me.arrow.playerdata.processors.impl.CollisionProcessor;
import me.arrow.tasks.LogsTask;
import me.arrow.tasks.TickTask;
import me.arrow.tasks.ViolationTask;
import me.arrow.utils.MiscUtils;
import me.arrow.utils.ReflectionUtils;
import me.arrow.utils.TaskUtils;
import me.arrow.utils.customutils.GeyserConfigEnforcer;
import me.arrow.utils.customutils.GuiStuff.GuiListener;
import me.arrow.utils.customutils.GuiStuff.GuiManager;
import me.arrow.utils.customutils.OtherUtility;
import me.arrow.utils.customutils.animationSystem.AnimationManager;
import me.arrow.backend.bukkit.PlatformBackend;
import me.arrow.utils.versionutils.impl.VelocityClientVersionBridge;
import me.arrow.utils.versionutils.impl.VelocityAlertBridge;
import me.stel.API.ArrowAPIProvider;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import static me.arrow.utils.customutils.OtherUtility.log;
import static me.arrow.utils.customutils.OtherUtility.translate;
// static import removed, use PlatformBackend.get().getServer()

// this is gonna be where i say my reasoning for open sourcing so early
// but anyway, it was a private project and i wanted to help smaller servers
// while preventing retards from having access to code they will just mock because it's not perfectly written like they want
// but if you use a tool like GPT to do that for you, then you are being spoon fed or lazy,
// because all it matters, is that they are satisfied with the way you write your code, and you must credit everything on every single class
// the minecraft community is an insanely toxic place, but that wont stop me from making a very good, free anticheat, to help the people who can't afford polar
// obviously, if you can afford polar, then you should buy polar, as i know it's currently the best public anticheat, and much better than this, especially for combat
// will i make velocity checks? i don't know, as i don't want to push checks that wont work on ALL versions, that's why i didn't wanna make inventory checks, but
// apparently it's impossible to detect, from packets, if the player is in his own inventory, so for modern i just made an inventory stealer check
// and will improve it later on, also will detect autoarmor, such as when breaking or totem popping, it should be easy to flag for instant swaps
// such as lower than 10 ms, anyway, the goal here was to make a good movement anticheat that does not lazily exempt every scenario i can't be asked
// while that is happening in some cases right now, it's simply because i don't know how to solve it yet, but i want to, i want to account for every minecraft scenario
// and not lazily ignore them, like verus does, i don't want to bash them too much, as it seems like people will buy anything anyway
// but i am not here for the money, i am here to help people wherever i can (Galatians 6:1-2)

// i am gonna post credits here as well, because probably not everyone will read the readme on github,
// also, there will still be a loader, for the people who wish to not be asked to load through code, and want to get automatic updates
// i will make the loader, as well, open source, thank you everyone for helping me improve this project over the years, if you got any ideas you can always
// talk to me on discord: stel9178, or telegram @stel9178
// i hope we can lower the toxicity of the community and come together to fight cheaters, i also want to support forge and fabric in the future
// but i know this will be insanely difficult without a full physics check, and what would also be fun would be
// minecraft beta and alpha versions support, and older than 1.7 support as well :)
// have a good day, and God bless you all.

// all comments on the classes were written on 13/05/2026, 2:42:30 AM GMT+2. :D


//Credits:
//
//https://modrinth.com/plugin/packetevents
//
//https://github.com/NikV2/AnticheatBase

public class Arrow {
    @Getter
    private static Arrow instance;

    @Getter
    @Setter
    private boolean floodgatePresent;
    @Getter
    @Setter
    private boolean geyserPresent;

    @Getter
    private static final GuiManager guiManager = new GuiManager();

    @Getter
    private final JavaPlugin host;     // the Bukkit plugin entrypoint
    private final File dataFolder;     // where configs/checks are stored

    private Config configuration;
    private Checks checks;

    @Getter
    private ProfileManager profileManager;

    @Getter
    private final NmsManager nmsManager = new NmsManager();

    @Getter
    private LogManager logManager;

    @Getter
    public String serverEdition;

    @Getter
    private AlertManager alertManager;

    @Getter
    private ViolationListener violationListener;

    @Getter
    private ThemeManager themeManager;

    @Getter
    private final ChunkCache chunkCache = ChunkCache.get();

    @Getter
    private AnimationManager animationManager;

    @Getter
    public boolean hasLoaded;

    @Getter
    private volatile boolean shuttingDown;

    private PacketListenerCommon networkPacketListener;
    private PacketListenerCommon chunkCachePacketListener;

    @Getter
    public static boolean reloading = false;

        /**
     * Sets the reloading flag to true.
     */
    public static void setReloadingTrue() {
        reloading = true;
        OtherUtility.log("Reloading has been set to " + reloading);
    }

    /**
     * Resets the reloading flag to false.
     */
    public static void resetReloading() {
        reloading = false;
        OtherUtility.log("Reloading has been set to " + reloading);
    }


    public Arrow(JavaPlugin host, File dataFolder) {
        this.host = host;
        this.dataFolder = dataFolder;
    }

    public File getDataFolder() {
        if (dataFolder != null) return dataFolder;
        if (host != null) return host.getDataFolder();
        return new File("config/arrow");
    }

    public String getVersion() {
        String packagedVersion = getPackagedVersion();
        if (packagedVersion != null && !packagedVersion.trim().isEmpty()) {
            return packagedVersion.trim();
        }
        return host != null ? host.getDescription().getVersion() : "dev";
    }

    private String getPackagedVersion() {
        try {
            URL source = Arrow.class.getProtectionDomain().getCodeSource().getLocation();
            File sourceFile = new File(source.toURI());
            if (sourceFile.isFile()) {
                try (JarFile jar = new JarFile(sourceFile)) {
                    JarEntry entry = jar.getJarEntry("plugin.yml");
                    if (entry != null) {
                        try (InputStream stream = jar.getInputStream(entry);
                             InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                            return YamlConfiguration.loadConfiguration(reader).getString("version");
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        try (InputStream stream = Arrow.class.getResourceAsStream("/plugin.yml")) {
            if (stream == null) return null;
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader).getString("version");
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    // Called by the Bukkit plugin entrypoint.
    public void onEnable() {
        long startTime = System.currentTimeMillis();

        // /updatearrow creates a fresh profiling session; discard measurements
        // left by the previous classloader before any startup work begins.
        Profiler.clear();
        instance = this;
        shuttingDown = false;
        hasLoaded = false;
        PlatformBackend.initialize(host);
        (this.configuration = new Config(getHost())).initialize();

        PluginManager pm = PlatformBackend.get().getPluginManager();

        if (pm != null) {
            floodgatePresent =
                    pm.getPlugin("floodgate") != null
                            || pm.getPlugin("Floodgate") != null
                            || pm.getPlugin("Floodgate-Spigot") != null
                            || pm.getPlugin("floodgate-spigot") != null;

            geyserPresent =
                    pm.getPlugin("geyser") != null ||
                            pm.getPlugin("Geyser") != null ||
                            pm.getPlugin("Geyser-Spigot") != null ||
                            pm.getPlugin("Geyser-Velocity") != null ||
                            pm.getPlugin("Geyser-Velocity-Plugin") != null;
        } else {
            floodgatePresent = false;
            geyserPresent = false;
        }


        TaskUtils.taskLater(() -> {
            PacketEvents.setAPI(SpigotPacketEventsBuilder.build(Arrow.getInstance().getHost()));
            PacketEvents.getAPI().load();
            PacketEvents.getAPI().init();

            if (PacketEvents.getAPI().getServerManager().getVersion().isOlderThan(ServerVersion.V_1_8)) {
                OtherUtility.log(translate("&cUNSUPPORTED MINECRAFT VERSION, DISABLING"));
                getInstance().onDisable();
                return;
            }

            this.chunkCache.preloadLoadedChunksAsync(preloadedChunks -> {
                try {
                log("");
                final String[] HEADER = new String[]{
                        " $$$$$$\\   $$$$$$\\   $$$$$$\\   $$$$$$\\  $$\\  $$\\  $$\\ ",
                        " \\____$$\\ $$  __$$\\ $$  __$$\\ $$  __$$\\ $$ | $$ | $$ |",
                        " $$$$$$$ |$$ |  \\__|$$ |  \\__|$$ /  $$ |$$ | $$ | $$ |",
                        "$$  __$$ |$$ |      $$ |      $$ |  $$ |$$ | $$ | $$ | ",
                        "\\$$$$$$$ |$$ |      $$ |      \\$$$$$$  |\\$$$$$\\$$$$  |",
                        " \\_______|\\__|      \\__|       \\______/  \\_____\\____/ "
                };
                List<String> printMessage = new ArrayList<>(Arrays.asList(HEADER));
                printMessage.forEach(msg -> log(translate("&6" + msg)));
                printMessage.removeAll(Arrays.asList(HEADER));
                log("");
                log(translate("&6" + "=================================================================="));
                log(translate("&6" + "➪  Version&7: &b" + getVersion()));
                log(translate("&6" + "➪  Platform&7: &b" + PlatformBackend.get().getPlatformType().getFriendlyName()));
                log(translate("&6" + "➪  Server Version&7: &b" + PacketEvents.getAPI().getServerManager().getVersion().getReleaseName()));
                log(translate("&6" + "➪  Java Version&7: &b" + System.getProperty("java.version")));
                log("");

                log(translate("&6" + "➪  Config file Initialized"));
                log(translate("&6" + "➪  Enforcement&7: &b" + enforcementMode()));
                (this.checks = new Checks(getHost())).initialize();
                log(translate("&6" + "➪  Checks file Initialized"));

                (this.profileManager = new ProfileManager()).initialize();
                log(translate("&6" + "➪  Profile Manager Initialized"));

                // Register only after ProfileManager exists. PacketEvents may
                // deliver immediately, which previously caused a null-manager
                // exception during a live reload.
                this.networkPacketListener = PacketEvents.getAPI().getEventManager()
                        .registerListener(new NetworkListener(this));
                log(translate("&6" + "➪  NetworkListener Initialized"));

                (this.alertManager = new AlertManager()).initialize();
                log(translate("&6" + "➪  Alert Manager Initialized"));

                (this.themeManager = new ThemeManager(getHost())).initialize();
                log(translate("&6" + "➪  Theme Manager Initialized"));
                (this.logManager = new LogManager(getHost())).initialize();
                log(translate("&6" + "➪  Log Manager Initialized"));
                try {
                    this.serverEdition = PlatformBackend.get().getServer().getClass().getPackage().getName().substring(22);
                } catch (Throwable ignored) {
                    this.serverEdition = "Unknown";
                }

                logBedrockSupport();

                if (getInstance().getHost() != null) {
                    VelocityClientVersionBridge.register(getInstance().getHost());
                    VelocityAlertBridge.register(getInstance().getHost());
                    VelocityAlertBridge.syncOnlinePreferences();
                    log(translate("&6" + "➪  Velocity Bridge Channels Initialized"));
                }

                TickTask tickTask = new TickTask(this);
                TaskUtils.taskTimer(
                        tickTask,
                        1L,
                        1L
                );
                log(translate("&6" + "➪  TickTask Initialized"));
                if (Config.Setting.LOGS_ENABLED.getBoolean()) {
                    LogsTask logsTask = new LogsTask(this);
                    TaskUtils.taskTimerAsync(
                            logsTask,
                            6000L,
                            6000L
                    );
                    log(translate("&6" + "➪  LogTask Initialized"));
                }

                ViolationTask violationTask = new ViolationTask(this);
                TaskUtils.taskTimerAsync(
                        violationTask,
                        Config.Setting.CHECK_SETTINGS_VIOLATION_RESET_INTERVAL.getLong() * 1200L,
                        Config.Setting.CHECK_SETTINGS_VIOLATION_RESET_INTERVAL.getLong() * 1200L
                );
                this.violationListener = new ViolationListener(this);
                PlatformBackend.get().registerListener(new ProfileListener(this));
                PlatformBackend.get().registerListener(this.violationListener);
                PlatformBackend.get().registerListener(new GeneralEventListener());
                PlatformBackend.get().registerListener(new GuiListener());
                me.arrow.playerdata.cache.ChunkCacheListener chunkCacheListener =
                        new me.arrow.playerdata.cache.ChunkCacheListener(this.chunkCache);
                PlatformBackend.get().registerListener(chunkCacheListener);
                this.chunkCachePacketListener = PacketEvents.getAPI().getEventManager()
                        .registerListener(chunkCacheListener);

                log(translate("&6" + "➪  Listeners Initialized"));

                ArrowAPIProvider.set(new ArrowAPIImpl(profileManager));

                log(translate("&6" + "➪  API Initialized"));

                if (getHost() != null) {
                    Objects.requireNonNull(getHost().getCommand("arrow")).setExecutor(new CommandManager(this));
                    log(translate("&6" + "➪  Command Manager Initialized"));
                }

                if (getHost() != null && Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean() && getHost().getCommand("stuck") != null) {
                    Objects.requireNonNull(getHost().getCommand("stuck")).setExecutor(new Stuck());
                }

                if (PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_13)) {
                    System.setProperty("com.viaversion.handlePingsAsInvAcknowledgements", "true");
                }
                try {
                    MiscUtils.initializeClasses(
                            "me.arrow.utils.fastmath.FastMath",
                            "me.arrow.utils.fastmath.NumbersUtils",
                            "me.arrow.utils.fastmath.FastMathLiteralArrays",
                            "me.arrow.utils.minecraft.MathHelper",
                            "me.arrow.utils.CollisionUtils",
                            "me.arrow.utils.MoveUtils"
                    );
                    log(translate("&6" + "➪  MathUtil Initialized"));
                } catch (ClassNotFoundException e) {
                    ErrorMonitor.report("Lifecycle", "initialize-math-classes", e,
                            "classList=fastmath,MathHelper,CollisionUtils,MoveUtils");
                }

                this.animationManager = new AnimationManager(getHost());
                log(translate("&6" + "➪  Animation Manager initialized"));

                CollisionProcessor.start();

                me.arrow.neural.NeuralNetManager.initialize();
                log(translate("\u00266" + "➪  Neural Network Manager Initialized"));

                log("");
                log(translate("&6" + "➪  Chunk Cache Preloaded &b" + preloadedChunks + "&6 already-loaded chunks"));

                long endTime = System.currentTimeMillis();
                log("");
                log(translate("&6" + "➪  Plugin loaded in &b" + (endTime - startTime) + "ms"));
                log("");
                log(translate("&6" + "➪  Arrow &ahas been successfully enabled."));
                log(translate("&6" + "=================================================================="));
                log("");
                if (PacketEvents.getAPI().getServerManager().getVersion()
                        .isOlderThanOrEquals(ServerVersion.V_1_14_4)) {
                    log(translate("&e[WARN] This server is running a depricated version, meaning the anticheat will still work, but you will not receive any priority or proper support for updates, if there is an issue, you may still report it but do not expect any fix to be implemented."));
                }
                hasLoaded = true;
                } catch (Throwable failure) {
                    ErrorMonitor.report("Lifecycle", "plugin-enable", failure,
                            "plugin=" + (getHost() == null ? "Arrow" : getHost().getName())
                                    + ", hasLoaded=" + hasLoaded);
                    OtherUtility.log(translate("&c➪  Arrow failed to enable: " + failure));
                }
            });
        }, 10L);
    }

    public void onDisable() {
        long startTime = System.currentTimeMillis();

        // Stop accepting packet callbacks before tearing down state or allowing
        // ArrowLoader to unload this classloader. Keep PacketEvents' other
        // plugins' listeners intact by unregistering only Arrow's handles.
        shuttingDown = true;
        hasLoaded = false;
        try {
            if (PacketEvents.getAPI() != null) {
                if (networkPacketListener != null) {
                    PacketEvents.getAPI().getEventManager().unregisterListener(networkPacketListener);
                    networkPacketListener = null;
                }
                if (chunkCachePacketListener != null) {
                    PacketEvents.getAPI().getEventManager().unregisterListener(chunkCachePacketListener);
                    chunkCachePacketListener = null;
                }
            }
        } catch (Throwable failure) {
            ErrorMonitor.report("Lifecycle", "unregister-packet-listeners", failure,
                    "plugin=" + (getHost() == null ? "Arrow" : getHost().getName()));
        }

        try {
            if (this.logManager != null) {
                this.logManager.shutdown();
            }

            if (this.profileManager != null) {
                this.profileManager.shutdown();
            }

            if (this.alertManager != null) {
                this.alertManager.shutdown();
            }

            if (this.themeManager != null) {
                this.themeManager.shutdown();
            }

            if (this.chunkCache != null) {
                this.chunkCache.shutdown();
            }

            ArrowAPIProvider.clear();

            try {
                if (getHost() != null) {
                    VelocityClientVersionBridge.unregister(getHost());
                    VelocityAlertBridge.unregister(getHost());
                }
            } catch (Throwable ignored) {
            }

            CollisionProcessor.stop();
            ReflectionUtils.clear();
            if (host != null) {
                HandlerList.unregisterAll(host);
            }

            if (!TaskUtils.isFoliaServer() && host != null && PlatformBackend.get().getScheduler() != null) {
                PlatformBackend.get().getScheduler().cancelTasks(host);
            }

            if (this.checks != null) {
                this.checks.shutdown();
            }

            me.arrow.neural.NeuralNetManager.shutdown();

            if (this.configuration != null) {
                this.configuration.shutdown();
            }

            instance = null;
        } catch (Exception exception) {
            ErrorMonitor.report("Lifecycle", "plugin-shutdown", exception,
                    "plugin=" + (getHost() == null ? "Arrow" : getHost().getName()));
            return;
        }

        long endTime = System.currentTimeMillis();

        log("");
        log(translate("&6" + "=================================================================="));
        log(translate("&6" + "➪  Arrow &chas been successfully disabled."));
        log("");
        log(translate("&6" + "➪  Plugin shutdown in &b" + (endTime - startTime) + "ms"));
        log("");
        log(translate("&6" + "➪  Version&7: &b" + getVersion()));
        log(translate("&6" + "=================================================================="));
        log("");
    }

    public CommentedFileConfiguration getConfiguration() {
        return this.configuration.getConfig();
    }

    public CommentedFileConfiguration getChecks() {
        return this.checks.getConfig();
    }

    public PluginDescriptionFile getDescription() {
        return host != null ? host.getDescription() : null;
    }

    @Getter
    long serverTick;

    /** Human readable enforcement state, printed at startup so nobody assumes bans are live. */
    private static String enforcementMode() {
        if (!Config.Setting.PUNISH_ENABLED.getBoolean()) {
            return "DISABLED (alerts only)";
        }
        if (Config.Setting.PUNISH_DRY_RUN.getBoolean()) {
            return "DRY RUN (alerts only, no bans or kicks)";
        }
        return "ENABLED";
    }

    public void logBedrockSupport() {
        boolean enabled = floodgatePresent || geyserPresent;
        log(translate("&6➪  Bedrock support is " + (enabled ? "&aENABLED" : "&cDISABLED")));

        if (PlatformBackend.get().getPluginManager() != null &&
                (PlatformBackend.get().getPluginManager().isPluginEnabled("Geyser-Spigot")
                || PlatformBackend.get().getPluginManager().isPluginEnabled("Geyser-Bukkit")
                || PlatformBackend.get().getPluginManager().isPluginEnabled("Geyser"))) {

            if (getHost() != null) {
                GeyserConfigEnforcer.enforceForwardPlayerPing(getHost(), true);
            }
        }
    }
}
