package dev.jcari.cues.support;

import java.util.List;

/**
 * A task a customer does in steps, such as cancelling a subscription. Each step is a tagged click
 * or a server event, with the plain words support reads for it.
 */
public record Journey(String id, String name, List<Step> steps) {

    /**
     * One step of a journey. Exactly one of {@code tag} and {@code server} is set.
     *
     * @param tag the {@code data-cues} tag of a click
     * @param server the name of an event the app backend records
     * @param says what the step means, in plain words
     */
    public record Step(String tag, String server, String says) {

        boolean matches(Trail.Entry entry) {
            if (!"step".equals(entry.type())) {
                return false;
            }
            return tag != null
                    ? ("click".equals(entry.kind()) || "change".equals(entry.kind())) && "browser".equals(entry.source()) && tag.equals(entry.name())
                    : "event".equals(entry.kind()) && "server".equals(entry.source()) && server.equals(entry.name());
        }
    }

    boolean hasTag(String name) {
        return steps.stream().anyMatch(step -> step.tag() != null && step.tag().equals(name));
    }
}
