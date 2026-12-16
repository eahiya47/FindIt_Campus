package com.finditcampus.controller;

import com.finditcampus.dto.ApiDtos;
import com.finditcampus.dto.ApiDtos.MatchDto;
import com.finditcampus.dto.ApiDtos.PublicPostDto;
import com.finditcampus.entity.Post;
import com.finditcampus.entity.PostImage;
import com.finditcampus.entity.User;
import com.finditcampus.entity.VerificationChallenge;
import com.finditcampus.exception.ApiException;
import com.finditcampus.repository.PostRepository;
import com.finditcampus.repository.UserRepository;
import com.finditcampus.security.AuthUser;
import com.finditcampus.service.FileStorageService;
import com.finditcampus.service.MatchingService;
import com.finditcampus.service.MatchingService.MatchScore;
import com.finditcampus.util.DateParser;
import com.finditcampus.util.ProfanityFilter;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/posts")
public class PostController {

    private static final Set<String> VALID_TYPES = Set.of("LOST", "FOUND");
    private static final double MIN_MATCH_SCORE = 0.2;
    private static final int MAX_MATCHES = 5;

    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final MatchingService matchingService;

    public PostController(
        PostRepository postRepository,
        UserRepository userRepository,
        FileStorageService fileStorageService,
        MatchingService matchingService
    ) {
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.fileStorageService = fileStorageService;
        this.matchingService = matchingService;
    }

    @GetMapping
    public Map<String, Object> list(
        @RequestParam(required = false) String type,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String location,
        @RequestParam(required = false) String from,
        @RequestParam(required = false) String to,
        @RequestParam(required = false) String sort
    ) {
        Specification<Post> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), "OPEN"));

            if (type != null && VALID_TYPES.contains(type.toUpperCase())) {
                predicates.add(cb.equal(root.get("type"), type.toUpperCase()));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (location != null && !location.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("locationText")), "%" + location.toLowerCase() + "%"));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.toLowerCase() + "%";
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(root.get("description")), pattern)
                ));
            }
            Instant fromDate = DateParser.parseFlexibleOrNull(from);
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dateEvent"), fromDate));
            }
            Instant toDate = DateParser.parseFlexibleOrNull(to);
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dateEvent"), toDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Sort.Direction dir = "oldest".equalsIgnoreCase(sort) ? Sort.Direction.ASC : Sort.Direction.DESC;
        List<PublicPostDto> posts = postRepository.findAll(spec, Sort.by(dir, "createdAt"))
            .stream()
            .map(ApiDtos::toPublicPost)
            .toList();
        return Map.of("posts", posts);
    }

    @GetMapping("/mine")
    public Map<String, Object> mine(@AuthenticationPrincipal AuthUser authUser) {
        List<PublicPostDto> posts = postRepository.findByUserIdOrderByCreatedAtDesc(authUser.id())
            .stream()
            .map(ApiDtos::toPublicPost)
            .toList();
        return Map.of("posts", posts);
    }

    @GetMapping("/{id}")
    public Map<String, Object> getOne(@PathVariable Long id) {
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        Post post = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));
        return Map.of("post", ApiDtos.toPublicPost(post));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<Map<String, Object>> create(
        @AuthenticationPrincipal AuthUser authUser,
        @RequestParam(required = false) String type,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String title,
        @RequestParam(required = false) String description,
        @RequestParam(required = false) String dateEvent,
        @RequestParam(required = false) String locationText,
        @RequestParam(required = false) String questionText,
        @RequestParam(required = false) String secretAnswer,
        @RequestParam(value = "images", required = false) List<MultipartFile> images
    ) {
        String normalizedType = type == null ? "" : type.toUpperCase();
        if (!VALID_TYPES.contains(normalizedType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "type must be LOST or FOUND");
        }
        if (isBlank(category) || isBlank(title) || isBlank(description) || isBlank(dateEvent) || isBlank(locationText)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "category, title, description, dateEvent and locationText are required");
        }
        if ("FOUND".equals(normalizedType) && (isBlank(questionText) || isBlank(secretAnswer))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "Found posts require questionText and secretAnswer so the real owner can prove it is theirs"
            );
        }
        if (ProfanityFilter.containsProfanity(title) || ProfanityFilter.containsProfanity(description)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please remove inappropriate language from the title or description");
        }
        Instant parsedDate = DateParser.parseFlexibleOrNull(dateEvent);
        if (parsedDate == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "dateEvent must be a valid date");
        }

        User user = userRepository.findById(authUser.id())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        List<String> storedUrls = fileStorageService.storeImages(images);

        Post post = new Post();
        post.setUser(user);
        post.setType(normalizedType);
        post.setCategory(category);
        post.setTitle(title);
        post.setDescription(description);
        post.setDateEvent(parsedDate);
        post.setLocationText(locationText);
        post.setStatus("OPEN");

        for (String url : storedUrls) {
            PostImage img = new PostImage();
            img.setPost(post);
            img.setUrl(url);
            post.getImages().add(img);
        }

        if ("FOUND".equals(normalizedType)) {
            VerificationChallenge challenge = new VerificationChallenge();
            challenge.setFoundPost(post);
            challenge.setQuestionText(questionText);
            challenge.setSecretAnswer(secretAnswer);
            post.setChallenge(challenge);
        }

        post = postRepository.save(post);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("post", ApiDtos.toPublicPost(post)));
    }

    public record JsonUpdatePostRequest(
        String category,
        String title,
        String description,
        String dateEvent,
        String locationText,
        String status,
        String questionText,
        String secretAnswer
    ) {}

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    public Map<String, Object> updateJson(
        @PathVariable Long id,
        @AuthenticationPrincipal AuthUser authUser,
        @RequestBody JsonUpdatePostRequest req
    ) {
        return applyUpdate(
            id,
            authUser,
            req.category(),
            req.title(),
            req.description(),
            req.dateEvent(),
            req.locationText(),
            req.status(),
            req.questionText(),
            req.secretAnswer(),
            null
        );
    }

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public Map<String, Object> updateMultipart(
        @PathVariable Long id,
        @AuthenticationPrincipal AuthUser authUser,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String title,
        @RequestParam(required = false) String description,
        @RequestParam(required = false) String dateEvent,
        @RequestParam(required = false) String locationText,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String questionText,
        @RequestParam(required = false) String secretAnswer,
        @RequestParam(value = "images", required = false) List<MultipartFile> images
    ) {
        return applyUpdate(
            id, authUser, category, title, description, dateEvent, locationText, status, questionText, secretAnswer, images
        );
    }

    private Map<String, Object> applyUpdate(
        Long id,
        AuthUser authUser,
        String category,
        String title,
        String description,
        String dateEvent,
        String locationText,
        String status,
        String questionText,
        String secretAnswer,
        List<MultipartFile> images
    ) {
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        Post existing = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));

        if (!existing.getUser().getId().equals(authUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only edit your own posts");
        }
        if (ProfanityFilter.containsProfanity(title) || ProfanityFilter.containsProfanity(description)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please remove inappropriate language from the title or description");
        }

        if (!isBlank(category)) existing.setCategory(category);
        if (!isBlank(title)) existing.setTitle(title);
        if (!isBlank(description)) existing.setDescription(description);
        if (!isBlank(locationText)) existing.setLocationText(locationText);
        if (!isBlank(dateEvent)) {
            Instant parsedDate = DateParser.parseFlexibleOrNull(dateEvent);
            if (parsedDate == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "dateEvent must be a valid date");
            }
            existing.setDateEvent(parsedDate);
        }

        if (status != null && "RESOLVED".equalsIgnoreCase(status)) {
            existing.setStatus("RESOLVED");
        }

        List<String> newUrls = fileStorageService.storeImages(images);
        for (String url : newUrls) {
            PostImage img = new PostImage();
            img.setPost(existing);
            img.setUrl(url);
            existing.getImages().add(img);
        }

        if ("FOUND".equals(existing.getType()) && (!isBlank(questionText) || !isBlank(secretAnswer))) {
            VerificationChallenge challenge = existing.getChallenge();
            if (challenge == null) {
                challenge = new VerificationChallenge();
                challenge.setFoundPost(existing);
                challenge.setQuestionText(!isBlank(questionText) ? questionText : "What identifying detail does this item have?");
                challenge.setSecretAnswer(!isBlank(secretAnswer) ? secretAnswer : "");
                existing.setChallenge(challenge);
            } else {
                if (!isBlank(questionText)) challenge.setQuestionText(questionText);
                if (!isBlank(secretAnswer)) challenge.setSecretAnswer(secretAnswer);
            }
        }

        Post updated = postRepository.save(existing);
        return Map.of("post", ApiDtos.toPublicPost(updated));
    }

    @GetMapping("/{id}/matches")
    public Map<String, Object> matches(@PathVariable Long id, @AuthenticationPrincipal AuthUser authUser) {
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        Post post = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));
        if (!post.getUser().getId().equals(authUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only view match suggestions for your own posts");
        }

        String oppositeType = "LOST".equals(post.getType()) ? "FOUND" : "LOST";
        List<Post> candidates = postRepository.findByTypeAndStatus(oppositeType, "OPEN");

        record Scored(Post candidate, MatchScore score) {}

        List<MatchDto> matches = candidates.stream()
            .map(c -> new Scored(c, matchingService.scorePair(post, c)))
            .filter(s -> s.score().total() >= MIN_MATCH_SCORE)
            .sorted(Comparator.comparingDouble((Scored s) -> s.score().total()).reversed())
            .limit(MAX_MATCHES)
            .map(s -> new MatchDto(
                ApiDtos.toPublicPost(s.candidate()),
                (int) Math.round(s.score().total() * 100),
                s.score().breakdown()
            ))
            .toList();

        return Map.of("matches", matches);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> remove(@PathVariable Long id, @AuthenticationPrincipal AuthUser authUser) {
        if (id == null || id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid post id");
        }
        Post existing = postRepository.findWithDetailsById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Post not found"));

        if (!existing.getUser().getId().equals(authUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only delete your own posts");
        }
        if ("CLAIMED".equals(existing.getStatus())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "This item has a confirmed claim in progress — mark it resolved instead of deleting it, so the other person does not lose their chat."
            );
        }

        for (PostImage img : existing.getImages()) {
            fileStorageService.deleteImageByUrl(img.getUrl());
        }
        postRepository.delete(existing);
        return ResponseEntity.noContent().build();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
