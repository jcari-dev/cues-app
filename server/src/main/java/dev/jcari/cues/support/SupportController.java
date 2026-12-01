package dev.jcari.cues.support;

import dev.jcari.cues.web.ApiException;
import java.security.Principal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
class SupportController {

    private static final int DEFAULT_DAYS = 30;
    private static final int MAX_DAYS = 366;

    private final TrailService trails;

    SupportController(TrailService trails) {
        this.trails = trails;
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
        ZoneId zone = zone(tz);
        LocalDate last = to != null ? to : LocalDate.now(zone);
        LocalDate first = from != null ? from : last.minusDays(DEFAULT_DAYS - 1L);
        if (first.isAfter(last)) {
            throw ApiException.badRequest("from must be on or before to.");
        }
        if (ChronoUnit.DAYS.between(first, last) >= MAX_DAYS) {
            throw ApiException.badRequest("Pick a range of at most " + MAX_DAYS + " days.");
        }
        TrailService.TrailQuery query = new TrailService.TrailQuery(account,
                first.atStartOfDay(zone).toInstant(), last.plusDays(1).atStartOfDay(zone).toInstant(),
                q, problems, zone);
        return trails.trail(query, rep.getName());
    }

    private static ZoneId zone(String tz) {
        try {
            return ZoneId.of(tz);
        } catch (DateTimeException e) {
            throw ApiException.badRequest("tz must be a time zone like America/New_York.");
        }
    }
}
