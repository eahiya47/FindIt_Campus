package com.finditcampus.controller;

import com.finditcampus.dto.ApiDtos;
import com.finditcampus.dto.ApiDtos.*;
import com.finditcampus.entity.Post;
import com.finditcampus.entity.PostImage;
import com.finditcampus.entity.Report;
import com.finditcampus.entity.User;
import com.finditcampus.exception.ApiException;
import com.finditcampus.repository.PostRepository;
import com.finditcampus.repository.ReportRepository;
import com.finditcampus.repository.UserRepository;
import com.finditcampus.security.AuthUser;
import com.finditcampus.service.FileStorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final Set<String> VALID_DECISIONS = Set.of("RESOLVED", "DISMISSED");
    private static final int POST_PENALTY = 3;
    private static final int USER_PENALTY = 5;

    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final ReportRepository reportRepository;
    private final FileStorageService fileStorageService;

    public AdminController(
        UserRepository userRepository,
        PostRepository postRepository,
        ReportRepository reportRepository,
        FileStorageService fileStorageService
    ) {
        this.userRepository = userRepository;
        this.postRepository = postRepository;
        this.reportRepository = reportRepository;
        this.fileStorageService = fileStorageService;
    }

    public record UpdateReportStatusRequest(String status) {}

    private void requireAdmin(AuthUser authUser) {
        User user = userRepository.findById(authUser.id()).orElse(null);
        if (user == null || !user.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Admin access required");
        }
    }

    @GetMapping("/stats")
    public AdminStatsDto getStats(@AuthenticationPrincipal AuthUser authUser) {
        requireAdmin(authUser);
        return new AdminStatsDto(
            userRepository.count(),
            postRepository.count(),
            postRepository.countByStatus("OPEN"),
            postRepository.countByStatus("CLAIMED"),
            postRepository.countByStatus("RESOLVED"),
            reportRepository.countByStatus("OPEN")
        );
    }

    @GetMapping("/reports")
    @Transactional(readOnly = true)
    public Map<String, Object> listReports(@AuthenticationPrincipal AuthUser authUser) {
        requireAdmin(authUser);
        List<AdminReportDto> reports = reportRepository.findAllByOrderByCreatedAtDesc()
            .stream()
            .map(r -> new AdminReportDto(
                r.getId(),
                r.getTargetType(),
                r.getTargetId(),
                resolveTargetPreview(r),
                r.getReason(),
                r.getStatus(),
                new PersonRefDto(r.getReporter().getId(), r.getReporter().getName()),
                r.getCreatedAt()
            ))
            .toList();
        return Map.of("reports", reports);
    }

    @PatchMapping("/reports/{id}")
    @Transactional
    public Map<String, Object> updateReportStatus(
        @PathVariable Long id,
        @AuthenticationPrincipal AuthUser authUser,
        @RequestBody UpdateReportStatusRequest req
    ) {
        requireAdmin(authUser);
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid report id");
        }
        String normalized = req.status() == null ? "" : req.status().toUpperCase();
        if (!VALID_DECISIONS.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status must be RESOLVED or DISMISSED");
        }

        Report report = reportRepository.findById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Report not found"));

        int transitioned = reportRepository.transitionFromOpen(id, normalized);
        if (transitioned == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This report has already been reviewed");
        }

        if ("RESOLVED".equals(normalized)) {
            int penalty = "USER".equals(report.getTargetType()) ? USER_PENALTY : POST_PENALTY;
            Long targetUserId = "USER".equals(report.getTargetType())
                ? report.getTargetId()
                : postRepository.findById(report.getTargetId()).map(p -> p.getUser().getId()).orElse(null);

            if (targetUserId != null) {
                userRepository.adjustTrustScore(targetUserId, -penalty);
                userRepository.clampTrustScoreToZero(targetUserId);
            }
        }

        Report updated = reportRepository.findById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Report not found"));
        return Map.of("report", ApiDtos.toReportDto(updated));
    }

    @DeleteMapping("/posts/{id}")
    @Transactional
    public ResponseEntity<Void> adminDeletePost(
        @PathVariable Long id,
        @AuthenticationPrincipal AuthUser authUser
    ) {
        requireAdmin(authUser);
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        Post post = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));

        for (PostImage img : post.getImages()) {
            fileStorageService.deleteImageByUrl(img.getUrl());
        }
        postRepository.delete(post);
        return ResponseEntity.noContent().build();
    }

    private ReportTargetPreviewDto resolveTargetPreview(Report report) {
        if ("POST".equals(report.getTargetType())) {
            return postRepository.findById(report.getTargetId())
                .map(p -> new ReportTargetPreviewDto(p.getTitle(), false))
                .orElse(new ReportTargetPreviewDto("(post deleted)", true));
        }
        return userRepository.findById(report.getTargetId())
            .map(u -> new ReportTargetPreviewDto(u.getName(), false))
            .orElse(new ReportTargetPreviewDto("(user deleted)", true));
    }
}
