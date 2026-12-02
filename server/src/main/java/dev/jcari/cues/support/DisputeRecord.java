package dev.jcari.cues.support;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * A plain-text record of one account's trail that either side of a dispute can read: the
 * verdict, what it means for each side, the seal check and every step, failures included. It
 * states facts and their limits and takes no side.
 */
final class DisputeRecord {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm:ss a", Locale.US);

    private DisputeRecord() {
    }

    static String text(Trail trail, ZoneId zone, Instant exportedAt, String rep) {
        List<String> lines = new ArrayList<>();
        lines.add("ACTIVITY RECORD");
        lines.add("Account: " + trail.account());
        lines.add("Period: " + DAY.withZone(zone).format(trail.from()) + " to "
                + DAY.withZone(zone).format(trail.to().minusSeconds(1)) + " (" + zone.getId() + ")");
        lines.add("Exported: " + TIME.withZone(zone).format(exportedAt) + " by " + rep);
        lines.add("");
        lines.add("SUMMARY");
        lines.add(trail.summary().title());
        lines.add(trail.summary().detail());
        String meaning = meaning(trail);
        if (meaning != null) {
            lines.add("");
            lines.add("WHAT THIS SHOWS");
            lines.add(meaning);
        }
        lines.add("");
        lines.add("SEAL");
        lines.add(trail.chain().intact()
                ? "Intact. " + trail.chain().checked() + " steps checked when this record was exported; none was changed, removed or reordered."
                : "Broken. " + trail.chain().problem());
        lines.add("");
        lines.add("TIMELINE (" + zone.getId() + ")");
        for (Trail.Entry entry : trail.entries()) {
            boolean look = "access".equals(entry.kind())
                    && (TrailService.VIEWED.equals(entry.label()) || TrailService.DOWNLOADED.equals(entry.label()));
            if (!look) {
                lines.add(TIME.withZone(zone).format(entry.at()) + " | " + who(entry) + " | " + what(entry));
            }
        }
        lines.add("");
        lines.add("ABOUT THIS RECORD");
        lines.add("Browser steps are reported by the customer's browser and cover only buttons the company tagged. "
                + "Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. "
                + "Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. "
                + "Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. "
                + "Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.");
        return String.join("\n", lines) + "\n";
    }

    /** What the latest journey means, worded the same way whichever side it favors. */
    private static String meaning(Trail trail) {
        if (!trail.chain().intact()) {
            return "The seal is broken, so this record should not be relied on as it stands.";
        }
        if (trail.journeys().isEmpty()) {
            return null;
        }
        JourneyAttempt latest = trail.journeys().getLast();
        return switch (latest.outcome()) {
            case "completed" -> "Every step of \"" + latest.name() + "\" completed, and the company's server recorded the result."
                    + (latest.failure() != null ? latest.failure().alsoReported() : "");
            case "not-saved" -> "The server accepted \"" + latest.beats().get(latest.reached() - 1).says() + "\", but \""
                    + latest.beats().get(latest.reached()).says() + "\" was never recorded by the company's server.";
            case "failed" -> "The customer's browser reported a failure: " + latest.failure().reason()
                    + ". The customer's attempt at \"" + latest.name() + "\" did not go through because of it.";
            case "in-progress" -> "\"" + latest.name() + "\" was still in progress when this record was exported. Nothing had failed.";
            default -> "No failure was recorded. Nothing came after \"" + latest.beats().get(latest.reached() - 1).says()
                    + "\", so \"" + latest.beats().get(latest.reached()).says() + "\" was never recorded. "
                    + "Browser steps lost to an ad blocker, a dropped connection or a closed tab would look the same.";
        };
    }

    private static String who(Trail.Entry entry) {
        return switch (entry.source()) {
            case "browser" -> "Customer's browser";
            case "server" -> "Company server";
            default -> "Cues";
        };
    }

    private static String what(Trail.Entry entry) {
        String request = entry.requestId() != null ? ", request " + entry.requestId() : "";
        return switch (entry.kind()) {
            case "view" -> "Opened " + (entry.label() != null ? entry.label() + " (" + entry.name() + ")" : entry.name());
            case "click" -> "Clicked \"" + (entry.label() != null ? entry.label() : entry.name()) + "\" (" + entry.name() + ")";
            case "change" -> "Changed the field \"" + (entry.label() != null ? entry.label() : entry.name()) + "\" (" + entry.name() + "), value not recorded";
            case "response" -> answer(entry.status()) + " to " + entry.name() + request;
            case "event" -> (entry.label() != null ? entry.label() + " (" + entry.name() + ")" : "Recorded " + entry.name())
                    + details(entry) + request;
            case "access" -> entry.name() + ": " + entry.label();
            case "gap" -> entry.missing() + (entry.missing() == 1 ? " step" : " steps") + " missing";
            default -> entry.name();
        };
    }

    private static String answer(Integer status) {
        if (status == null || status == 0) {
            return "No answer reached the browser";
        }
        return status >= 500 ? "Server failed with error " + status
                : status >= 400 ? "Server refused it with " + status
                : "Server accepted it with " + status;
    }

    private static String details(Trail.Entry entry) {
        if (entry.detail() == null || entry.detail().isEmpty()) {
            return "";
        }
        return ", " + entry.detail().entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining(", "));
    }
}
