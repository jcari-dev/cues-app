package dev.jcari.cues.ingest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jcari.cues.web.ApiException;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/v1")
class IngestController {

    private static final int MAX_BODY_CHARS = 64 * 1024;

    private final IngestService ingest;
    private final ObjectMapper json;

    IngestController(IngestService ingest, ObjectMapper json) {
        this.ingest = ingest;
        this.json = json;
    }

    /**
     * Browsers send batches as {@code text/plain} so that {@code sendBeacon} works and no CORS
     * preflight is needed. The body is still JSON.
     */
    @PostMapping(path = "/steps", consumes = {MediaType.TEXT_PLAIN_VALUE, MediaType.APPLICATION_JSON_VALUE})
    Map<String, Integer> steps(@RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
            @RequestBody String body) {
        if (body.length() > MAX_BODY_CHARS) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "A batch can be at most 64 KB.");
        }
        BrowserBatch batch;
        try {
            batch = json.readValue(body, BrowserBatch.class);
        } catch (JsonProcessingException e) {
            throw ApiException.badRequest("The batch is not valid JSON in the expected shape.");
        }
        String ownOrigin = ServletUriComponentsBuilder.fromCurrentContextPath().replacePath(null).build().toUriString();
        return Map.of("accepted", ingest.acceptBrowserBatch(origin, ownOrigin, batch));
    }

    @PostMapping(path = "/server-events", consumes = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Integer> serverEvent(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody ServerEvent event) {
        return Map.of("accepted", ingest.acceptServerEvent(authorization, event));
    }
}
