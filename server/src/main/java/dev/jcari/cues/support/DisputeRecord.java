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
 * verdict, the seal check and every step in the period except support views and downloads. It states facts and their limits
 * and takes no side.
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
        lines.add("");
        lines.add("SEAL");
        lines.add(trail.chain().intact()
                ? "Intact. " + trail.chain().checked() + " stored steps checked when this record was exported; each matches its hash chain."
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
        lines.add("Browser steps are reported by the customer's browser and cover the pages opened and the parts of the site the company tagged. "
                + "Server steps are reported by the company's server. Nothing the customer typed is recorded; the text of buttons and the names of fields are. "
                + "Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps when a later step of the same visit arrived. "
                + "Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. "
                + "Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.");
        return String.join("\n", lines) + "\n";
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
            case "view" -> "Opened " + entry.name();
            case "click" -> "Clicked " + (entry.label() != null ? "\"" + entry.label() + "\"" : "a button") + " (" + entry.name() + ")";
            case "change" -> "Changed " + (entry.label() != null ? "the field \"" + entry.label() + "\"" : "a field") + " (" + entry.name() + "), value not recorded";
            case "response" -> answer(entry.status()) + " to " + (entry.label() != null ? "\"" + entry.label() + "\"" : "a button") + " (" + entry.name() + ")" + request;
            case "event" -> "Recorded " + entry.name() + details(entry) + request;
            case "access" -> entry.name() + ": " + entry.label();
            case "gap" -> entry.missing() + (entry.missing() == 1 ? " step" : " steps") + " missing";
            default -> entry.name();
        };
    }

    private static String answer(int status) {
        if (status == 0) {
            return "No answer reached the browser";
        }
        return status >= 500 ? "Server failed with error " + status
                : status >= 400 ? "Server refused it with " + status
                : "Server accepted it with " + status;
    }

    private static String details(Trail.Entry entry) {
        if (entry.detail().isEmpty()) {
            return "";
        }
        return ", " + entry.detail().entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining(", "));
    }
}
