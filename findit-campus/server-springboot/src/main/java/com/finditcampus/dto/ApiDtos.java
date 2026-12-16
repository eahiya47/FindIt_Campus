package com.finditcampus.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.finditcampus.entity.*;

import java.time.Instant;
import java.util.List;

public final class ApiDtos {

    private ApiDtos() {}

    public record PublicUserDto(
        Long id,
        String name,
        String collegeId,
        int trustScore,
        @JsonProperty("isAdmin") boolean isAdmin
    ) {}

    public record PublicPostDto(
        Long id,
        String type,
        String category,
        String title,
        String description,
        Instant dateEvent,
        String locationText,
        String status,
        Instant createdAt,
        PublicUserDto owner,
        List<String> images,
        String verificationQuestion
    ) {}

    public record AttemptDto(Long id, String answerText, Instant createdAt) {}

    public record ClaimForClaimantDto(
        Long id,
        String status,
        int attemptsUsed,
        List<AttemptDto> attempts,
        boolean hasConversation,
        Instant createdAt
    ) {}

    public record PersonRefDto(Long id, String name) {}

    public record ClaimForFinderDto(
        Long id,
        String status,
        PersonRefDto claimant,
        List<AttemptDto> attempts,
        boolean hasConversation,
        Instant createdAt
    ) {}

    public record MessageDto(Long id, Long senderId, String text, Instant createdAt) {}

    public record PostSummaryDto(Long id, String title, String type) {}

    public record InboxClaimantItemDto(
        Long id,
        String status,
        PostSummaryDto post,
        boolean hasConversation,
        int unread,
        Instant createdAt
    ) {}

    public record InboxFinderItemDto(
        Long id,
        String status,
        PostSummaryDto post,
        PersonRefDto claimant,
        boolean hasConversation,
        int unread,
        Instant createdAt
    ) {}

    public record InboxSummaryDto(long pendingAsFinder, int unreadTotal) {}

    public record MatchBreakdownDto(int category, int date, int location, int text) {}

    public record MatchDto(PublicPostDto post, int score, MatchBreakdownDto breakdown) {}

    public record ReportTargetPreviewDto(String label, boolean deleted) {}

    public record AdminReportDto(
        Long id,
        String targetType,
        Long targetId,
        ReportTargetPreviewDto target,
        String reason,
        String status,
        PersonRefDto reporter,
        Instant createdAt
    ) {}

    public record ReportDto(
        Long id,
        Long reporterId,
        String targetType,
        Long targetId,
        String reason,
        String status,
        Instant createdAt
    ) {}

    public record AdminStatsDto(
        long totalUsers,
        long totalPosts,
        long openPosts,
        long claimedPosts,
        long resolvedPosts,
        long openReports
    ) {}

    public static PublicUserDto toPublicUser(User user) {
        if (user == null) return null;
        return new PublicUserDto(
            user.getId(),
            user.getName(),
            user.getCollegeId(),
            user.getTrustScore(),
            user.isAdmin()
        );
    }

    public static PublicPostDto toPublicPost(Post post) {
        List<String> imageUrls = post.getImages() == null
            ? List.of()
            : post.getImages().stream().map(PostImage::getUrl).toList();
        String question = post.getChallenge() != null ? post.getChallenge().getQuestionText() : null;
        return new PublicPostDto(
            post.getId(),
            post.getType(),
            post.getCategory(),
            post.getTitle(),
            post.getDescription(),
            post.getDateEvent(),
            post.getLocationText(),
            post.getStatus(),
            post.getCreatedAt(),
            toPublicUser(post.getUser()),
            imageUrls,
            question
        );
    }

    public static AttemptDto toAttemptDto(ClaimAttempt attempt) {
        return new AttemptDto(attempt.getId(), attempt.getAnswerText(), attempt.getCreatedAt());
    }

    public static ClaimForClaimantDto toClaimForClaimant(Claim claim) {
        List<AttemptDto> attempts = claim.getAttempts().stream().map(ApiDtos::toAttemptDto).toList();
        return new ClaimForClaimantDto(
            claim.getId(),
            claim.getStatus(),
            attempts.size(),
            attempts,
            claim.getConversation() != null,
            claim.getCreatedAt()
        );
    }

    public static ClaimForFinderDto toClaimForFinder(Claim claim) {
        List<AttemptDto> attempts = claim.getAttempts().stream().map(ApiDtos::toAttemptDto).toList();
        return new ClaimForFinderDto(
            claim.getId(),
            claim.getStatus(),
            new PersonRefDto(claim.getClaimant().getId(), claim.getClaimant().getName()),
            attempts,
            claim.getConversation() != null,
            claim.getCreatedAt()
        );
    }

    public static MessageDto toMessageDto(Message message) {
        return new MessageDto(message.getId(), message.getSender().getId(), message.getText(), message.getCreatedAt());
    }

    public static ReportDto toReportDto(Report report) {
        return new ReportDto(
            report.getId(),
            report.getReporter().getId(),
            report.getTargetType(),
            report.getTargetId(),
            report.getReason(),
            report.getStatus(),
            report.getCreatedAt()
        );
    }
}
