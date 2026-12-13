package dev.jcari.cues.setup;

import dev.jcari.cues.config.CuesProperties;
import dev.jcari.cues.ledger.NewStep;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Remembers the last sign of life from each part of a connected site, so the setup page can say
 * what works and what is wrong. Kept in memory only and never part of a trail.
 */
@Component
public class SetupWatch {

    private static final Duration FRESH = Duration.ofHours(1);
    private static final Pattern ORIGIN = Pattern.compile("(https?://[A-Za-z0-9.:\\[\\]-]{1,200})(/.*)?");

    private final CuesProperties properties;
    private final Clock clock;

    private volatile Script script;
    private volatile Refusal refusal;
    private volatile Page page;
    private volatile Click click;
    private volatile Answer answer;
    private volatile Save save;

    SetupWatch(CuesProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** A page asked for cues.js. {@code page} is its Referer or Origin header. */
    void scriptLoaded(String page) {
        String origin = origin(page);
        if (origin != null) {
            script = new Script(origin, properties.allowsOrigin(origin), clock.instant());
        }
    }

    public void refused(String reason) {
        refusal = new Refusal(reason, clock.instant());
    }

    public void stepsAccepted(String account, List<NewStep> steps) {
        Instant now = clock.instant();
        page = new Page(account, now);
        for (NewStep step : steps) {
            switch (step.kind()) {
                case CLICK -> click = new Click(step.name(), step.label(), now);
                case RESPONSE -> answer = new Answer(step.name(), step.status(), step.requestId(), now);
                default -> { }
            }
        }
    }

    public void saved(String name, String requestId) {
        save = new Save(name, requestId, clock.instant());
    }

    /** What arrived in the last hour. A part that did not is null. */
    Signs signs() {
        return new Signs(properties.allowedOrigins(), fresh(script, Script::at), fresh(refusal, Refusal::at),
                fresh(page, Page::at), fresh(click, Click::at), fresh(answer, Answer::at), fresh(save, Save::at));
    }

    private <T> T fresh(T sign, Function<T, Instant> at) {
        return sign != null && at.apply(sign).isAfter(clock.instant().minus(FRESH)) ? sign : null;
    }

    private static String origin(String page) {
        Matcher matcher = ORIGIN.matcher(page == null ? "" : page);
        return matcher.matches() ? matcher.group(1) : null;
    }

    record Signs(List<String> allowedOrigins, Script script, Refusal refusal, Page page, Click click, Answer answer, Save save) { }

    record Script(String origin, boolean allowed, Instant at) { }

    record Refusal(String reason, Instant at) { }

    record Page(String account, Instant at) { }

    record Click(String name, String label, Instant at) { }

    record Answer(String name, int status, String requestId, Instant at) { }

    record Save(String name, String requestId, Instant at) { }
}
