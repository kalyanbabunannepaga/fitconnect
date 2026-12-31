package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.RateLimiter;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.plan.Goal;
import com.fitconnect.plan.PlanService;
import com.fitconnect.plan.TimeOfDay;
import com.fitconnect.plan.Wellness;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/** Suggests a week of classes. */
@RestController
@RequestMapping("/api/plan")
public class PlanController {

    private static final int PLANS_PER_MINUTE = 10;

    /** The plan form. Health details are used for this one answer and are not stored. */
    public record PlanRequest(@NotNull Goal goal, @NotNull TimeOfDay time, @Min(1) @Max(6) int days,
                              @NotNull Wellness.Food food, @NotNull @Min(120) @Max(230) Integer heightCm,
                              @NotNull @Min(30) @Max(250) Integer weightKg,
                              @NotNull Set<Wellness.Condition> conditions) {
    }

    private final PlanService plans;
    private final MembershipService memberships;
    private final RateLimiter limits;

    public PlanController(PlanService plans, MembershipService memberships, RateLimiter limits) {
        this.plans = plans;
        this.memberships = memberships;
        this.limits = limits;
    }

    /** Makes a plan, for members only. */
    @PostMapping
    public PlanService.Plan plan(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PlanRequest request) {
        CurrentUser user = CurrentUser.from(jwt);
        limits.check("plan:" + user.id(), PLANS_PER_MINUTE);
        memberships.requireActive(user.email());
        return plans.suggest(user.email(), request.goal(), request.time(), request.days(), new PlanService.Health(
                request.food(), request.heightCm(), request.weightKg(), request.conditions()));
    }
}
