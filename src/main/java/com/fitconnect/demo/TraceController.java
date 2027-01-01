package com.fitconnect.demo;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.RateLimiter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The "Under the hood" page's trace of one booking. */
@RestController
public class TraceController {

    static final int RUNS_PER_MINUTE = 10;

    private final TraceService demo;
    private final RateLimiter limits;

    public TraceController(TraceService demo, RateLimiter limits) {
        this.demo = demo;
        this.limits = limits;
    }

    /** Runs one trace and reports its stops. */
    @PostMapping("/api/demo/trace")
    public List<TraceService.Step> trace(@AuthenticationPrincipal Jwt jwt) throws InterruptedException {
        limits.check("trace:" + CurrentUser.from(jwt).id(), RUNS_PER_MINUTE);
        return demo.trace();
    }
}
