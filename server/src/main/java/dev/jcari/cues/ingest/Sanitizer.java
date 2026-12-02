package dev.jcari.cues.ingest;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes personal data before anything is stored. The browser script applies the same rules, but
 * the server never relies on that: every value is cleaned again here.
 */
public final class Sanitizer {

    /** Tags, event names and detail keys: lowercase, digits, '.', '_' and '-', up to 64 characters. */
    public static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");

    static final int MAX_PATH = 200;
    static final int MAX_LABEL = 80;
    static final int MAX_VALUE = 200;

    /** The patterns below are slow on very long text, and no more than this can end up stored. */
    private static final int MAX_SCAN = 1000;
    private static final int MIN_DIGITS = 6;
    private static final Pattern CONTROL = Pattern.compile("\\p{Cntrl}");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+");
    private static final Pattern NUMBER_RUN = Pattern.compile("\\d[\\d .-]*\\d");
    private static final Pattern UUID = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);

    private Sanitizer() {
    }

    /**
     * Keeps only the path of a URL and masks segments that look personal:
     * {@code /users/jo@x.com/plan?ref=1} becomes {@code /users/:email/plan}.
     */
    public static String path(String raw) {
        if (raw == null) {
            return "/";
        }
        String path = CONTROL.matcher(raw).replaceAll("");
        int cut = indexOfAny(path, '?', '#');
        if (cut >= 0) {
            path = path.substring(0, cut);
        }
        StringBuilder out = new StringBuilder();
        for (String segment : path.split("/")) {
            if (!segment.isBlank()) {
                out.append('/').append(maskSegment(segment.strip()));
            }
        }
        return out.isEmpty() ? "/" : truncate(out.toString(), MAX_PATH);
    }

    /** Button text, cleaned and shortened. Returns {@code null} if nothing is left. */
    public static String label(String raw) {
        return text(raw, MAX_LABEL);
    }

    /** A server event value, cleaned and shortened. Returns {@code null} if nothing is left. */
    public static String value(String raw) {
        return text(raw, MAX_VALUE);
    }

    public static boolean isName(String value) {
        return value != null && NAME.matcher(value).matches();
    }

    static String text(String raw, int max) {
        if (raw == null) {
            return null;
        }
        String text = CONTROL.matcher(truncate(raw, MAX_SCAN)).replaceAll(" ");
        text = SPACES.matcher(text).replaceAll(" ").strip();
        text = EMAIL.matcher(text).replaceAll("[email]");
        text = NUMBER_RUN.matcher(text).replaceAll(match -> countDigits(match.group()) >= MIN_DIGITS
                ? "[number]"
                : Matcher.quoteReplacement(match.group()));
        text = truncate(text, max);
        return text.isEmpty() ? null : text;
    }

    private static String maskSegment(String segment) {
        String lower = segment.toLowerCase(Locale.ROOT);
        if (lower.contains("@") || lower.contains("%40")) {
            return ":email";
        }
        if (UUID.matcher(segment).find()) {
            return ":id";
        }
        if (countDigits(segment) >= MIN_DIGITS) {
            return ":num";
        }
        return segment;
    }

    private static int countDigits(String value) {
        int digits = 0;
        for (int i = 0; i < value.length(); i++) {
            if (Character.isDigit(value.charAt(i))) {
                digits++;
            }
        }
        return digits;
    }

    private static int indexOfAny(String value, char first, char second) {
        int a = value.indexOf(first);
        int b = value.indexOf(second);
        if (a < 0) {
            return b;
        }
        return b < 0 ? a : Math.min(a, b);
    }

    private static String truncate(String value, int max) {
        if (value.codePointCount(0, value.length()) <= max) {
            return value;
        }
        return value.substring(0, value.offsetByCodePoints(0, max)).strip();
    }
}
