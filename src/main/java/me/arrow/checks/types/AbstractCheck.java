package me.arrow.checks.types;

import lombok.Getter;
import lombok.Setter;
import me.arrow.Arrow;
import me.arrow.api.events.AlertBundle;
import me.arrow.api.events.AnticheatViolationEvent;
import me.arrow.api.events.VerboseEvent;
import me.arrow.checks.impl.suspicion.Suspicion;
import me.arrow.core.check.annotation.Development;
import me.arrow.core.check.annotation.Experimental;
import me.arrow.core.check.CheckCategory;
import me.arrow.core.check.CheckMode;
import me.arrow.core.check.BedrockTolerance;
import me.arrow.core.check.CheckType;
import me.arrow.checks.impl.misc.timer.*;
import me.arrow.checks.impl.movement.ground.GroundC;
import me.arrow.checks.impl.simulation.*;
import me.arrow.files.Config;
import me.arrow.files.commentedfiles.CommentedFileConfiguration;
import me.arrow.managers.profile.Profile;
import me.arrow.backend.bukkit.PlatformBackend;
import me.arrow.utils.MiscUtils;
import me.arrow.utils.TaskUtils;
import me.arrow.utils.customutils.OtherUtility;
import me.arrow.utils.customutils.animationSystem.Animation;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

// this is the main check interface, where you can get the check info from, bypass permissions do not exist as i don't support servers that give bypass  to Youtubers

public abstract class AbstractCheck {

    protected final Profile profile;

    @Getter
    private boolean enabled, canPunish;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setCanPunish(boolean canPunish) {
        this.canPunish = canPunish;
    }

    @Getter
    @Setter
    private String checkName, checkType, fullCheckName, description, checkMode, punishMode;
    private final boolean experimental;
    private final CheckCategory checkCategory;

    private final boolean development;
    /** Bedrock tolerance multiplier, read once per check instead of per flag. */
    private final double bedrockMultiplier;
    @Setter
    @Getter
    private int vl = 1;
    @Getter
    private int maxVl;
    @Setter
    double buffer;
    @Getter
    private String verboseTitle, verboseInfo; //TODO: USE STRINGBUILDER

    public AbstractCheck(Profile profile, CheckType check, String type, String description) {

        this.profile = profile;
        this.checkName = check.getCheckName();
        this.checkType = type;
        this.description = description;
        this.bedrockMultiplier = BedrockTolerance.multiplier(
                Config.Setting.BEDROCK_TOLERANCE.getDouble(),
                ((Number) Config.Setting.BEDROCK_TOLERANCE.getDefaultValue()).doubleValue());

        final CommentedFileConfiguration config = Arrow.getInstance().getChecks();
        final String checkName = this.checkName;

        boolean hasType = type != null && !type.trim().isEmpty();

        this.enabled = !hasType
                ? config.getBoolean(checkName + (type == null ? "" : checkType) + ".enabled")
                : config.getBoolean(checkName + checkType + ".enabled", config.getBoolean(checkName + checkType));

        this.maxVl = config.getInt(checkName + (type == null ? "" : checkType) + ".punish.vl");
        this.checkMode = config.getString(checkName + (type == null ? "" : checkType) + ".mode");
        this.canPunish = config.getBoolean(checkName + (type == null ? "" : checkType) + ".punish.enabled");
        this.punishMode = config.getString(checkName + (type == null ? "" : checkType) + ".punish.mode");

        if (checkMode == null) this.checkMode = CheckMode.FLAG.getCheckMode();
        if (punishMode == null) this.punishMode = "KICK";

        Class<? extends AbstractCheck> clazz = this.getClass();

        this.experimental = clazz.isAnnotationPresent(Experimental.class);

        this.development = clazz.isAnnotationPresent(Development.class);

        this.checkCategory = check.getCheckCategory();

        this.fullCheckName = this.checkName + (!hasType ? "" : (" (" + type + ")"));
    }

    public void debug(Object info) {
        OtherUtility.log(info.toString());
    }

    public void fail(String verboseTitle, String verboseInfo) {
        if (!enabled) return;
        if (this.development) return;

        if (Config.Setting.SIMULATION_MODE.getBoolean() && !(this instanceof Movement
                || this instanceof Combat
                || this instanceof World
                || this instanceof GroundC
                || this instanceof TimerA
                || this instanceof TimerB
                || this instanceof TimerC
                || this instanceof Suspicion)) {

            switch (getCategory()) {
                case MOVEMENT:
                    profile.getCheckHolder().getMovementCheck().fail(this.checkName, verboseTitle, verboseInfo);
                    return;
                case COMBAT:
                    profile.getCheckHolder().getCombatCheck().fail(this.checkName, verboseTitle, verboseInfo);
                    return;
                case CONNECTION:
                    profile.getCheckHolder().getNetworkCheck().fail(this.checkName, verboseTitle, verboseInfo);
                    return;
                case WORLD:
                    profile.getCheckHolder().getWorldCheck().fail(this.checkName, verboseTitle, verboseInfo);
                    return;
            }
        }

        this.verboseTitle = verboseTitle;
        this.verboseInfo = verboseInfo;

        fail();
    }

    public void fail(String subCheckName, String verboseTitle, String verboseInfo) {
        this.checkType = subCheckName;
        this.verboseTitle = verboseTitle;
        this.verboseInfo = verboseInfo;

        fail();
    }

    public void fail() {
        if (profile.isBanned()) return;
        //if (profile.isBypassing()) return;
        if (profile.isBedrockPlayer() && Config.Setting.IGNORE_BEDROCK.getBoolean()) return;

        profile.setFlaggedThisPacket(true);

      //  if (profile.getPlayer().hasPermission(Permissions.BYPASS.getPermission())) return;


        if (checkMode != null) {
            if (checkMode.equals(CheckMode.MITIGATE.getCheckMode())) {
                profile.getMovementData().getSetbackProcessor().causeSetBack(getFullCheckName());
                return;
            }
            else if (checkMode.equals(CheckMode.BOTH.getCheckMode())) {
                profile.getMovementData().getSetbackProcessor().causeSetBack(getFullCheckName());
            }
        }

        //Just to make sure
        if (this.vl < 0) this.vl = 1;

        final Player p = profile.getPlayer();

        if (p == null) return;

        final int effectiveMaxVl = effectiveMaxVl();
        final int flagVl = this.vl++;

        /*
         * Cancelling this event still vetoes the flag, exactly as before: the
         * violation level is rolled back and the punishment below is skipped. The
         * flag is only added to the packet's alert bundle when it survives, so
         * staff still get one alert per packet instead of one per check.
         */
        final AnticheatViolationEvent violationEvent = new AnticheatViolationEvent(
                p,
                this.checkName,
                this.description,
                getCategory(),
                this.checkType,
                verboseTitle,
                verboseInfo,
                flagVl,
                effectiveMaxVl,
                this.experimental);

        if (!PlatformBackend.get().isFabric()) {
            Bukkit.getPluginManager().callEvent(violationEvent);

            if (violationEvent.isCancelled()) {

                this.vl--;

                return;
            }
        }

        profile.recordAlert(new AlertBundle.Entry(
                this.checkName,
                this.checkType,
                this.description,
                verboseTitle,
                verboseInfo,
                getCategory(),
                flagVl,
                effectiveMaxVl,
                this.experimental));

        if (Config.Setting.TEST_SERVER_MODE_ENABLED.getBoolean()) {
            this.maxVl = 1000;

            if (this.vl > this.maxVl) {
                profile.kick("Detected L");
                TaskUtils.task(() -> profile.getPlayer().getWorld().strikeLightningEffect(profile.getPlayer().getLocation()));
                PlatformBackend.get().getServer().broadcastMessage(OtherUtility.getPunishMessage(p));
                if (Config.Setting.WEBHOOK_ENABLED.getBoolean()) sendPunishWebhook(profile.getPlayer().getName(), "KICK");

                this.vl = 1;
                this.buffer = 0;

                return;
            }
            return;
        }



        if (this.vl > effectiveMaxVl
                && Config.Setting.PUNISH_ENABLED.getBoolean()
                && !Config.Setting.PUNISH_DRY_RUN.getBoolean()
                && isCanPunish()
                && getPunishMode().equals("BAN")
                && !profile.isBanned()
        ) {

            final String playerName = p.getName();

            String animationName = Config.Setting.BAN_ANIMATION_CURRENT.getString();

            Animation.Type animationType;

            try {
                animationType = Animation.Type.valueOf(animationName.toUpperCase());
            } catch (Exception ignored) {
                animationType = Animation.Type.DESTROYED;
            }

            profile.setBanned(true);
            boolean started = Arrow.getInstance().getAnimationManager().play(animationType, p, () -> {

                OtherUtility.antiCheatban(p);

                TaskUtils.task(() -> MiscUtils.consoleCommand(
                        Config.Setting.PUNISH_COMMAND.getString().replace("%player%", playerName)
                ));

                PlatformBackend.get().getServer().broadcastMessage(OtherUtility.getPunishMessage(p));

                if (Config.Setting.WEBHOOK_ENABLED.getBoolean()) {
                    sendPunishWebhook(playerName, "BAN");
                }

                this.vl = 1;
                this.buffer = 0;
            });

            if (!started) {
                if (Config.Setting.DEBUG.getBoolean()) OtherUtility.log("Ban Animation finished");
            }
        }
        else if (this.vl > effectiveMaxVl
                && Config.Setting.PUNISH_ENABLED.getBoolean()
                && !Config.Setting.PUNISH_DRY_RUN.getBoolean()
                && isCanPunish()
                && getPunishMode().equals("KICK")
                && !profile.isBanned()
        ) {
            profile.setBanned(true);
            profile.kick("Timed Out (A. K.)");
            //Bukkit.broadcastMessage(OtherUtility.getPunishMessage(p));
            if (Config.Setting.WEBHOOK_ENABLED.getBoolean()) sendPunishWebhook(profile.getPlayer().getName(), "KICK");

            this.vl = 1;
            this.buffer = 0;
        }
    }

    /**
     * Violation level limit for this player. Bedrock and Geyser clients report
     * movement with coarse input ticks, so they are allowed more flags before a
     * punishment; the multiplier is {@code bedrock_tolerance}.
     */
    protected int effectiveMaxVl() {

        if (!profile.isBedrockPlayer()) return this.maxVl;

        return BedrockTolerance.maxVl(this.maxVl, this.bedrockMultiplier);
    }

    public void verbose(String verbosingClass, double bufferCurrent, double maxBuffer, String data) {
        final Player p = profile.getPlayer();

        if (p == null) return;

        if (profile.getVerbosingClass().equals(verbosingClass) || profile.getVerbosingClass().equalsIgnoreCase("All")) {
            if (profile.isVerbose()) {

                VerboseEvent violationEvent = new VerboseEvent(
                        p,
                        this.checkName,
                        this.checkType,
                        data,
                        bufferCurrent,
                        maxBuffer);

                if (!PlatformBackend.get().isFabric() && !TaskUtils.isFoliaServer()) {
                    Bukkit.getPluginManager().callEvent(violationEvent);
                } else if (Arrow.getInstance().getViolationListener() != null) {
                    Arrow.getInstance().getViolationListener().onVerbose(violationEvent);
                }
            }
        }
    }

    public CheckCategory getCategory() {
        return checkCategory;
    }

    public void resetVl() {
        this.vl = 1;
    }

    protected double increaseBuffer() {
        return this.buffer++;
    }

    protected double increaseBufferBy(double amount) {
        return this.buffer += amount;
    }

    protected void decreaseBuffer() {
        if (this.buffer != 0) {
            this.buffer = Math.max(0, this.buffer - 1);
        }
    }

    protected void decreaseBufferBy(double amount) {
        if (this.buffer != 0) {
            this.buffer = (float) Math.max(0, this.buffer - amount);
        }
    }

    public void resetBuffer() {
        this.buffer = 0;
    }

    private int failureCount;

    /**
     * Records that {@code handle()} threw for this check. {@code CheckHolder}
     * disables a check once repeated failures make it unreliable, so a broken
     * check is visible instead of silently skipping every packet.
     */
    public void noteFailure() {
        this.failureCount++;
    }

    public int getFailureCount() {
        return this.failureCount;
    }

    protected double getBuffer() {
        return this.buffer;
    }


    private void sendPunishWebhook(String player, String reason) {
        String title = "";
        String description = "";

        if (reason.equalsIgnoreCase("BAN")) {
            title = "Player punished | " + player;
            description = "**" + player + "** has been punished for cheating";
        } else if (reason.equalsIgnoreCase("KICK")) {
            title = "Player kicked | " + player;
            description = "**" + player + "** has been kicked/timed out.";
        }

        String json = "{"
                + "\"embeds\": [{"
                + "\"title\": \"" + title + "\","
                + "\"description\": \"" + description + "\","
                + "\"color\": 16711680"
                + "}]"
                + "}";

        Arrow.getInstance().getAlertManager().queueWebhook(
                Config.Setting.WEBHOOK_LINK.getString(),
                json,
                "Invalid webhook URL, failed to send punishment message. please check your configuration"
        );
    }

}
