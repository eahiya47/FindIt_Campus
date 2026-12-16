package com.finditcampus.controller;

import com.finditcampus.dto.ApiDtos;
import com.finditcampus.entity.Post;
import com.finditcampus.entity.Report;
import com.finditcampus.entity.User;
import com.finditcampus.exception.ApiException;
import com.finditcampus.repository.PostRepository;
import com.finditcampus.repository.ReportRepository;
import com.finditcampus.repository.UserRepository;
import com.finditcampus.security.AuthUser;
import com.finditcampus.service.RateLimiterService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private static final long REPORT_WINDOW_MS = 60L * 60 * 1000;
    private static final int REPORT_MAX_ATTEMPTS = 10;
    private static final Set<String> VALID_TARGET_TYPES = Set.of("POST", "USER");

    private final ReportRepository reportRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final RateLimiterService rateLimiter;

    public ReportController(
        ReportRepository reportRepository,
        PostRepository postRepository,
        UserRepository userRepository,
        RateLimiterService rateLimiter
    ) {
        this.reportRepository = reportRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.rateLimiter = rateLimiter;
    }

    public record CreateReportRequest(String targetType, Long targetId, String reason) {}

    @PostMapping
    @Transactional
    public ResponseEntity<Map<String, Object>> createReport(
        @AuthenticationPrincipal AuthUser authUser,
        @RequestBody CreateReportRequest req,
        HttpServletRequest httpReq
    ) {
        rateLimiter.checkLimit(
            "reports:create",
            httpReq.getRemoteAddr(),
            REPORT_WINDOW_MS,
            REPORT_MAX_ATTEMPTS,
            "Too many reports submitted. Please try again later."
        );

        String normalizedType = req.targetType() == null ? "" : req.targetType().toUpperCase();
        if (!VALID_TARGET_TYPES.contains(normalizedType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "targetType must be POST or USER");
        }
        if (req.targetId() == null || req.targetId() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "targetId must be a positive number");
        }
        if (req.reason() == null || req.reason().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "reason is required");
        }

        if ("POST".equals(normalizedType)) {
            Post post = postRepository.findById(req.targetId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));
            if (post.getUser().getId().equals(authUser.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot report your own post");
            }
        } else {
            User target = userRepository.findById(req.targetId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
            if (target.getId().equals(authUser.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot report yourself");
            }
        }

        if (reportRepository.existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
            authUser.id(), normalizedType, req.targetId(), "OPEN"
        )) {
            throw new ApiException(HttpStatus.CONFLICT, "You've already reported this — it's still pending review.");
        }

        User reporter = userRepository.findById(authUser.id())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        Report report = new Report();
        report.setReporter(reporter);
        report.setTargetType(normalizedType);
        report.setTargetId(req.targetId());
        report.setReason(req.reason().trim());
        report.setStatus("OPEN");
        report = reportRepository.save(report);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("report", ApiDtos.toReportDto(report)));
    }
}
