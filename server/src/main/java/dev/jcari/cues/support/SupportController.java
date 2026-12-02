package dev.jcari.cues.support;

import dev.jcari.cues.ledger.Opened;
import dev.jcari.cues.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
class SupportController {

    private static final int DEFAULT_DAYS = 30;
    private static final int MAX_DAYS = 366;

    private final TrailService trails;
    private final Alerts alerts;
    private final Clock clock;

    SupportController(TrailService trails, Alerts alerts, Clock clock) {
        this.trails = trails;
        this.alerts = alerts;
        this.clock = clock;
    }

    /** The accounts the signed-in rep opened lately, latest first. */
    @GetMapping("/recent")
    Map<String, List<Opened>> recent(Principal rep) {
        return Map.of("accounts", trails.recent(rep.getName()));
    }

    /** Actions that failed for customers in the last 7 days, across all accounts. */
    @GetMapping("/alerts")
    Map<String, List<Alerts.Alert>> alerts() {
        return Map.of("alerts", alerts.recent());
    }

    /**
     * The trail for one account. Dates are whole days in {@code tz}, both inclusive. Without dates
     * the last 30 days are shown.
     */
    @GetMapping("/accounts/{account}/trail")
    Trail trail(
            @PathVariable String account,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean problems,
            @RequestParam(defaultValue = "UTC") String tz,
            Principal rep) {
        return trails.trail(query(account, from, to, q, problems, tz), rep.getName());
    }

    /** Keeps the trail of an account with an open dispute from being deleted by retention. */
    @PutMapping("/accounts/{account}/hold")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hold(@PathVariable String account, Principal rep) {
        trails.hold(account, true, rep.getName());
    }

    @DeleteMapping("/accounts/{account}/hold")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void release(@PathVariable String account, Principal rep) {
        trails.hold(account, false, rep.getName());
    }

    /**
     * The same trail as a plain-text record for a dispute: every step in the range, failures
     * included, whatever the search or filters on screen.
     */
    @GetMapping("/accounts/{account}/record")
    ResponseEntity<String> record(
            @PathVariable String account,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "UTC") String tz,
            Principal rep) {
        TrailService.TrailQuery query = query(account, from, to, null, false, tz);
        String text = DisputeRecord.text(trails.record(query, rep.getName()), query.zone(), clock.instant(), rep.getName());
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("record-" + account + ".txt").build().toString())
                .body(text);
    }

    private static TrailService.TrailQuery query(String account, LocalDate from, LocalDate to, String q, boolean problems, String tz) {
        ZoneId zone = zone(tz);
        LocalDate last = to != null ? to : LocalDate.now(zone);
        LocalDate first = from != null ? from : last.minusDays(DEFAULT_DAYS - 1L);
        if (first.isAfter(last)) {
            throw ApiException.badRequest("from must be on or before to.");
        }
        if (ChronoUnit.DAYS.between(first, last) >= MAX_DAYS) {
            throw ApiException.badRequest("Pick a range of at most " + MAX_DAYS + " days.");
        }
        return new TrailService.TrailQuery(account,
                first.atStartOfDay(zone).toInstant(), last.plusDays(1).atStartOfDay(zone).toInstant(),
                q, problems, zone);
    }

    private static ZoneId zone(String tz) {
        try {
            return ZoneId.of(tz);
        } catch (DateTimeException e) {
            throw ApiException.badRequest("tz must be a time zone like America/New_York.");
        }
    }
}
