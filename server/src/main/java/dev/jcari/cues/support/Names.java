package dev.jcari.cues.support;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Plain words for pages and server events, read once at startup from the optional JSON file named by
 * {@code CUES_NAMES_FILE}. Demo mode uses a bundled one. A bad file stops the server.
 */
@Component
class Names {

    private final Map<String, String> events;
    private final Map<String, String> pages;

    Names(ObjectMapper json, @Value("${cues.names-file:}") String file, @Value("${cues.demo:false}") boolean demo) {
        NamesFile parsed = new NamesFile(null, null);
        if (!file.isBlank() || demo) {
            try (InputStream in = file.isBlank() ? new ClassPathResource("demo-names.json").getInputStream()
                    : Files.newInputStream(Path.of(file.strip()))) {
                parsed = json.readerFor(NamesFile.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(in);
            } catch (IOException e) {
                throw new IllegalStateException("CUES_NAMES_FILE: cannot read it as JSON with \"pages\" and \"events\". " + e.getMessage());
            }
        }
        this.events = parsed.events() == null ? Map.of() : Map.copyOf(parsed.events());
        this.pages = parsed.pages() == null ? Map.of() : Map.copyOf(parsed.pages());
    }

    /** What a server event means in plain words, or null when the file does not say. */
    String event(String name) {
        return events.get(name);
    }

    /** What a page is called in plain words, or null when the file does not say. */
    String page(String path) {
        return pages.get(path);
    }

    /** {@code cancel-subscription} as a title: "Cancel subscription". */
    static String title(String tag) {
        String words = tag.replaceAll("[-_.]+", " ").strip();
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    private record NamesFile(Map<String, String> events, Map<String, String> pages) {
    }
}
