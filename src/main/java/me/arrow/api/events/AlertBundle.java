package me.arrow.api.events;

import lombok.Getter;
import me.arrow.core.check.CheckCategory;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every check that flagged during one packet of one player.
 *
 * <p>A single packet can trip several checks, and each one used to produce its
 * own alert. Alerts are grouped per packet and delivered as one bundle, so staff
 * see "failed 3 checks" instead of three separate messages.</p>
 */
@Getter
public final class AlertBundle {

    private final Player player;
    private final List<Entry> entries;

    public AlertBundle(Player player, List<Entry> entries) {

        this.player = player;
        this.entries = entries == null
                ? Collections.<Entry>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public int size() {
        return this.entries.size();
    }

    /** Highest violation level in the bundle, used for the alert severity. */
    public int highestVl() {

        int highest = 0;

        for (Entry entry : this.entries) {
            highest = Math.max(highest, entry.getVl());
        }

        return highest;
    }

    /** Highest configured max VL in the bundle, used for the alert severity. */
    public int highestMaxVl() {

        int highest = 1;

        for (Entry entry : this.entries) {
            highest = Math.max(highest, entry.getMaxVl());
        }

        return highest;
    }

    /** Comma separated display names, e.g. {@code "ReachA (Look), KillauraA"}. */
    public String describeChecks() {

        StringBuilder builder = new StringBuilder();

        for (Entry entry : this.entries) {
            if (builder.length() > 0) builder.append(", ");

            builder.append(entry.getDisplayName());
        }

        return builder.toString();
    }

    /** One flagged check inside the bundle. */
    @Getter
    public static final class Entry {

        private final String checkName;
        private final String checkType;
        private final String description;
        private final String informationTitle;
        private final String information;
        private final CheckCategory category;
        private final int vl;
        private final int maxVl;
        private final boolean experimental;

        public Entry(String checkName, String checkType, String description, String informationTitle,
                     String information, CheckCategory category, int vl, int maxVl, boolean experimental) {
            this.checkName = checkName == null ? "" : checkName;
            this.checkType = checkType == null ? "" : checkType;
            this.description = description == null ? "" : description;
            this.informationTitle = informationTitle == null ? "" : informationTitle;
            this.information = information == null ? "" : information;
            this.category = category;
            this.vl = vl;
            this.maxVl = maxVl;
            this.experimental = experimental;
        }

        public String getDisplayName() {
            return this.checkType.trim().isEmpty()
                    ? this.checkName
                    : this.checkName + " (" + this.checkType + ")";
        }
    }
}
