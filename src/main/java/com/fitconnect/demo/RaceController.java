package com.fitconnect.demo;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.RateLimiter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.ExecutionException;

/** The "Under the hood" page's demo. */
@RestController
public class RaceController {

    /** Each run writes hundreds of rows, so one person may not keep the database busy. */
    static final int RUNS_PER_MINUTE = 20;

    private final RaceService demo;
    private final RateLimiter limits;

    public RaceController(RaceService demo, RateLimiter limits) {
        this.demo = demo;
        this.limits = limits;
    }

    /** Runs one race and reports the outcome. */
    @PostMapping("/api/demo/race")
    public RaceService.Result race(@AuthenticationPrincipal Jwt jwt) throws InterruptedException, ExecutionException {
        limits.check("race:" + CurrentUser.from(jwt).id(), RUNS_PER_MINUTE);
        return demo.race();
    }
}
