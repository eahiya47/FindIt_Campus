package com.finditcampus.controller;

import com.finditcampus.dto.ApiDtos;
import com.finditcampus.dto.ApiDtos.*;
import com.finditcampus.entity.*;
import com.finditcampus.exception.ApiException;
import com.finditcampus.repository.*;
import com.finditcampus.security.AuthUser;
import com.finditcampus.util.ProfanityFilter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class ClaimController {

    private static final int FINDER_TRUST_BONUS = 2;
    private static final int CLAIMANT_TRUST_BONUS = 1;

    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final ClaimRepository claimRepository;
    private final ClaimAttemptRepository claimAttemptRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    public ClaimController(
        PostRepository postRepository,
        UserRepository userRepository,
        ClaimRepository claimRepository,
        ClaimAttemptRepository claimAttemptRepository,
        ConversationRepository conversationRepository,
        MessageRepository messageRepository
    ) {
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.claimRepository = claimRepository;
        this.claimAttemptRepository = claimAttemptRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
    }

    public record CreateClaimRequest(String answerText) {}
    public record SendMessageRequest(String text) {}

    @PostMapping("/posts/{id}/claims")
    @Transactional
    public ResponseEntity<Map<String, Object>> createClaim(
        @PathVariable Long id,
        @AuthenticationPrincipal AuthUser authUser,
        @RequestBody CreateClaimRequest req
    ) {
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        if (req.answerText() == null || req.answerText().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "answerText is required");
        }

        Post post = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));

        if (!"FOUND".equals(post.getType()) || post.getChallenge() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only found-item posts with a verification question can be claimed");
        }
        if (post.getUser().getId().equals(authUser.id())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot claim your own post");
        }
        if (!"OPEN".equals(post.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This item is no longer open for claims");
        }

        int maxAttempts = post.getChallenge().getMaxAttempts();
        Claim claim = claimRepository.findWithDetailsByPostIdAndClaimantId(id, authUser.id()).orElse(null);

        if (claim != null && "CONFIRMED".equals(claim.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This claim has already been confirmed");
        }
        if (claim != null && claim.getAttempts().size() >= maxAttempts) {
            throw new ApiException(
                HttpStatus.TOO_MANY_REQUESTS,
                "You've used all " + maxAttempts + " attempts for this item. If you're sure it's yours, message campus lost-and-found staff directly."
            );
        }

        if (claim == null) {
            User claimant = userRepository.findById(authUser.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
            claim = new Claim();
            claim.setPost(post);
            claim.setClaimant(claimant);
            claim.setStatus("PENDING");
            claim = claimRepository.save(claim);
        } else if ("REJECTED".equals(claim.getStatus())) {
            claim.setStatus("PENDING");
            claim = claimRepository.save(claim);
        }

        ClaimAttempt attempt = new ClaimAttempt();
        attempt.setClaim(claim);
        attempt.setAnswerText(req.answerText().trim());
        claim.getAttempts().add(attempt);
        claimAttemptRepository.saveAndFlush(attempt);

        int remaining = maxAttempts - claim.getAttempts().size();

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
            "claim", ApiDtos.toClaimForClaimant(claim),
            "attemptsRemaining", remaining
        ));
    }

    @GetMapping("/posts/{id}/claims/mine")
    public Map<String, Object> getMyClaimForPost(
        @PathVariable Long id,
        @AuthenticationPrincipal AuthUser authUser
    ) {
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        Post post = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));

        Claim claim = claimRepository.findWithDetailsByPostIdAndClaimantId(id, authUser.id()).orElse(null);
        Integer maxAttempts = post.getChallenge() != null ? post.getChallenge().getMaxAttempts() : null;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("claim", claim != null ? ApiDtos.toClaimForClaimant(claim) : null);
        body.put("maxAttempts", maxAttempts);
        return body;
    }

    @GetMapping("/posts/{id}/claims")
    public Map<String, Object> listClaimsForPost(
        @PathVariable Long id,
        @AuthenticationPrincipal AuthUser authUser
    ) {
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        Post post = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));

        if (!post.getUser().getId().equals(authUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only review claims on your own posts");
        }

        List<ClaimForFinderDto> claims = claimRepository.findWithDetailsByPostIdOrderByCreatedAtAsc(id)
            .stream()
            .map(ApiDtos::toClaimForFinder)
            .toList();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("question", post.getChallenge() != null ? post.getChallenge().getQuestionText() : null);
        body.put("secretAnswer", post.getChallenge() != null ? post.getChallenge().getSecretAnswer() : null);
        body.put("claims", claims);
        return body;
    }

    @PostMapping("/claims/{claimId}/confirm")
    @Transactional
    public Map<String, Object> confirmClaim(
        @PathVariable Long claimId,
        @AuthenticationPrincipal AuthUser authUser
    ) {
        if (claimId == null || claimId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid claim id");
        }
        Claim claim = claimRepository.findWithDetailsById(claimId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));

        if (!claim.getPost().getUser().getId().equals(authUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the post owner can confirm a claim");
        }
        if ("CONFIRMED".equals(claim.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This claim is already confirmed");
        }

        Long postId = claim.getPost().getId();
        Long finderId = claim.getPost().getUser().getId();
        Long claimantId = claim.getClaimant().getId();

        int updatedRows = claimRepository.confirmIfNotConfirmed(claimId);
        if (updatedRows > 0) {
            Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));
            post.setStatus("CLAIMED");
            postRepository.save(post);

            claimRepository.rejectOtherPendingClaims(postId, claimId);
            userRepository.adjustTrustScore(finderId, FINDER_TRUST_BONUS);
            userRepository.adjustTrustScore(claimantId, CLAIMANT_TRUST_BONUS);
        }

        if (conversationRepository.findByClaimId(claimId).isEmpty()) {
            try {
                Claim managedClaim = claimRepository.getReferenceById(claimId);
                Conversation conv = new Conversation();
                conv.setClaim(managedClaim);
                conversationRepository.saveAndFlush(conv);
            } catch (DataIntegrityViolationException ignored) {
                // Concurrent confirm already created the conversation.
            }
        }

        Claim updated = claimRepository.findWithDetailsById(claimId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));
        return Map.of("claim", ApiDtos.toClaimForFinder(updated));
    }

    @PostMapping("/claims/{claimId}/reject")
    @Transactional
    public Map<String, Object> rejectClaim(
        @PathVariable Long claimId,
        @AuthenticationPrincipal AuthUser authUser
    ) {
        if (claimId == null || claimId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid claim id");
        }
        Claim claim = claimRepository.findWithDetailsById(claimId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));

        if (!claim.getPost().getUser().getId().equals(authUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the post owner can reject a claim");
        }
        if ("CONFIRMED".equals(claim.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This claim is already confirmed and cannot be rejected");
        }

        claim.setStatus("REJECTED");
        claimRepository.save(claim);
        Claim updated = claimRepository.findWithDetailsById(claimId).orElse(claim);
        return Map.of("claim", ApiDtos.toClaimForFinder(updated));
    }

    private record ConversationContext(Claim claim, boolean isClaimant, boolean isFinder) {}

    private ConversationContext requireConversationContext(Long claimId, Long userId) {
        Claim claim = claimRepository.findWithDetailsById(claimId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));

        boolean isClaimant = claim.getClaimant().getId().equals(userId);
        boolean isFinder = claim.getPost().getUser().getId().equals(userId);
        if (!isClaimant && !isFinder) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not part of this conversation");
        }
        if (claim.getConversation() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chat opens once the finder confirms this claim");
        }
        return new ConversationContext(claim, isClaimant, isFinder);
    }

    @GetMapping("/claims/{claimId}/messages")
    @Transactional
    public Map<String, Object> listMessages(
        @PathVariable Long claimId,
        @AuthenticationPrincipal AuthUser authUser
    ) {
        if (claimId == null || claimId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid claim id");
        }
        ConversationContext ctx = requireConversationContext(claimId, authUser.id());

        List<MessageDto> messages = messageRepository
            .findByConversationIdOrderByCreatedAtAsc(ctx.claim().getConversation().getId())
            .stream()
            .map(ApiDtos::toMessageDto)
            .toList();

        if (ctx.isClaimant()) {
            ctx.claim().setClaimantLastReadAt(Instant.now());
        } else {
            ctx.claim().setFinderLastReadAt(Instant.now());
        }
        claimRepository.save(ctx.claim());

        return Map.of("messages", messages);
    }

    @PostMapping("/claims/{claimId}/messages")
    @Transactional
    public ResponseEntity<Map<String, Object>> sendMessage(
        @PathVariable Long claimId,
        @AuthenticationPrincipal AuthUser authUser,
        @RequestBody SendMessageRequest req
    ) {
        if (claimId == null || claimId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid claim id");
        }
        if (req.text() == null || req.text().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "text is required");
        }
        if (ProfanityFilter.containsProfanity(req.text())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please keep the conversation respectful — message not sent");
        }

        ConversationContext ctx = requireConversationContext(claimId, authUser.id());
        User sender = userRepository.findById(authUser.id())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        Message message = new Message();
        message.setConversation(ctx.claim().getConversation());
        message.setSender(sender);
        message.setText(req.text().trim());
        message = messageRepository.save(message);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", ApiDtos.toMessageDto(message)));
    }

    @GetMapping("/claims/mine")
    @Transactional(readOnly = true)
    public Map<String, Object> listMyClaims(@AuthenticationPrincipal AuthUser authUser) {
        Long userId = authUser.id();
        List<Claim> asClaimantRaw = claimRepository.findByClaimantIdOrderByCreatedAtDesc(userId);
        List<Claim> asFinderRaw = claimRepository.findByPostUserIdOrderByCreatedAtDesc(userId);

        Set<Long> convIds = new HashSet<>();
        asClaimantRaw.stream().map(Claim::getConversation).filter(Objects::nonNull).map(Conversation::getId).forEach(convIds::add);
        asFinderRaw.stream().map(Claim::getConversation).filter(Objects::nonNull).map(Conversation::getId).forEach(convIds::add);

        Map<Long, List<Message>> messagesByConv = convIds.isEmpty()
            ? Map.of()
            : messageRepository.findByConversationIdIn(convIds).stream()
                .collect(Collectors.groupingBy(m -> m.getConversation().getId()));

        List<InboxClaimantItemDto> asClaimant = asClaimantRaw.stream()
            .map(c -> new InboxClaimantItemDto(
                c.getId(),
                c.getStatus(),
                new PostSummaryDto(c.getPost().getId(), c.getPost().getTitle(), c.getPost().getType()),
                c.getConversation() != null,
                countUnread(c, c.getClaimantLastReadAt(), userId, messagesByConv),
                c.getCreatedAt()
            ))
            .toList();

        List<InboxFinderItemDto> asFinder = asFinderRaw.stream()
            .map(c -> new InboxFinderItemDto(
                c.getId(),
                c.getStatus(),
                new PostSummaryDto(c.getPost().getId(), c.getPost().getTitle(), c.getPost().getType()),
                new PersonRefDto(c.getClaimant().getId(), c.getClaimant().getName()),
                c.getConversation() != null,
                countUnread(c, c.getFinderLastReadAt(), userId, messagesByConv),
                c.getCreatedAt()
            ))
            .toList();

        long pendingAsFinder = asFinder.stream().filter(c -> "PENDING".equals(c.status())).count();
        int unreadTotal = asClaimant.stream().mapToInt(InboxClaimantItemDto::unread).sum()
            + asFinder.stream().mapToInt(InboxFinderItemDto::unread).sum();

        return Map.of(
            "asClaimant", asClaimant,
            "asFinder", asFinder,
            "summary", new InboxSummaryDto(pendingAsFinder, unreadTotal)
        );
    }

    private int countUnread(Claim c, Instant lastReadAt, Long userId, Map<Long, List<Message>> messagesByConv) {
        if (c.getConversation() == null) return 0;
        List<Message> msgs = messagesByConv.getOrDefault(c.getConversation().getId(), List.of());
        return (int) msgs.stream()
            .filter(m -> !m.getSender().getId().equals(userId))
            .filter(m -> lastReadAt == null || m.getCreatedAt().isAfter(lastReadAt))
            .count();
    }
}
