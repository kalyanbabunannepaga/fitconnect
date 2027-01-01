package com.fitconnect.web;

import com.fitconnect.insights.InsightService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Class demand for the admin. Everything under /api/admin needs the ADMIN role (see SecurityConfig). */
@RestController
public class AdminInsightController {

    private final InsightService insights;

    public AdminInsightController(InsightService insights) {
        this.insights = insights;
    }

    /** How full each kind of class is. */
    @GetMapping("/api/admin/insights")
    public List<InsightService.ClassDemand> demand() {
        return insights.demand();
    }
}
