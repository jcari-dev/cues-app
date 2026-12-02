package dev.jcari.cues.support;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The journeys support sees, read once at startup from the JSON file named by
 * {@code CUES_JOURNEYS_FILE}. Without one the timeline shows plain steps; demo mode uses the
 * bundled cancel journey. The file may also name server events and pages in plain words. A bad file stops
 * the server with a message that says what to fix.
 */
@Component
public class JourneyCatalog {

    private final List<Journey> journeys;
    private final Map<String, String> events;
    private final Map<String, String> pages;

    JourneyCatalog(ObjectMapper json, @Value("${cues.journeys-file:}") String file, @Value("${cues.demo:false}") boolean demo) {
        JourneyFile parsed = !file.isBlank() ? parse(json, () -> Files.newInputStream(Path.of(file.strip())))
                : demo ? parse(json, () -> new ClassPathResource("demo-journeys.json").getInputStream())
                : new JourneyFile(List.of(), Map.of(), Map.of());
        this.journeys = parsed.journeys();
        this.events = parsed.events();
        this.pages = parsed.pages();
    }

    public List<Journey> journeys() {
        return journeys;
    }

    /** What a server event means in plain words, or null when the file does not say. */
    public String eventLabel(String name) {
        return events.get(name);
    }

    /** What a page is called in plain words, or null when the file does not say. */
    public String pageName(String path) {
        return pages.get(path);
    }

    interface Input {
        InputStream open() throws IOException;
    }

    static JourneyFile parse(ObjectMapper json, Input source) {
        JourneyFile file;
        try (InputStream in = source.open()) {
            file = json.readerFor(JourneyFile.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(in);
        } catch (IOException e) {
            throw new IllegalStateException("CUES_JOURNEYS_FILE: cannot read it as journey JSON. " + e.getMessage());
        }
        require(file != null && file.journeys() != null, "the file needs a \"journeys\" list");
        Set<String> ids = new HashSet<>();
        for (Journey journey : file.journeys()) {
            require(journey.id() != null && ids.add(journey.id()), "each journey needs its own \"id\"");
            String where = "journey \"" + journey.id() + "\" ";
            require(journey.name() != null && !journey.name().isBlank(), where + "needs a \"name\"");
            require(journey.steps() != null && journey.steps().size() >= 2, where + "needs at least 2 steps");
            for (Journey.Step step : journey.steps()) {
                require((step.tag() == null) != (step.server() == null) && step.says() != null && !step.says().isBlank(),
                        where + "has a step without exactly one of \"tag\" or \"server\", plus \"says\"");
            }
            require(journey.steps().getFirst().tag() != null, where + "must start with a tag");
        }
        return new JourneyFile(List.copyOf(file.journeys()), file.events() == null ? Map.of() : Map.copyOf(file.events()),
                file.pages() == null ? Map.of() : Map.copyOf(file.pages()));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("CUES_JOURNEYS_FILE: " + message);
        }
    }

    record JourneyFile(List<Journey> journeys, Map<String, String> events, Map<String, String> pages) {
    }
}
