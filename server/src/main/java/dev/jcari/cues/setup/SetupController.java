package dev.jcari.cues.setup;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SetupController {

    private final SetupWatch watch;

    SetupController(SetupWatch watch) {
        this.watch = watch;
    }

    /** Asked every few seconds by the setup page. */
    @GetMapping("/api/support/setup")
    SetupWatch.Signs signs() {
        return watch.signs();
    }
}
