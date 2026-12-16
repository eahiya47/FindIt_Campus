package com.finditcampus.service;

import com.finditcampus.dto.ApiDtos.MatchBreakdownDto;
import com.finditcampus.entity.Post;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class MatchingService {

    private static final Set<String> STOPWORDS = Set.of(
        "the", "and", "with", "this", "that", "from", "near", "has", "have",
        "was", "were", "for", "are", "its", "it", "a", "an", "in", "on", "at"
    );

    private static final double W_CATEGORY = 0.35;
    private static final double W_DATE = 0.20;
    private static final double W_LOCATION = 0.20;
    private static final double W_TEXT = 0.25;

    public record MatchScore(double total, MatchBreakdownDto breakdown) {}

    public MatchScore scorePair(Post a, Post b) {
        double category = categoryScore(a.getCategory(), b.getCategory());
        double date = dateScore(a.getDateEvent(), b.getDateEvent(), 30.0);
        double location = locationScore(a.getLocationText(), b.getLocationText());
        double text = textScore(a, b);

        double total = category * W_CATEGORY + date * W_DATE + location * W_LOCATION + text * W_TEXT;
        MatchBreakdownDto breakdown = new MatchBreakdownDto(
            (int) Math.round(category * 100),
            (int) Math.round(date * 100),
            (int) Math.round(location * 100),
            (int) Math.round(text * 100)
        );
        return new MatchScore(total, breakdown);
    }

    private Set<String> tokenize(String text) {
        if (text == null || text.isBlank()) return Set.of();
        String cleaned = text.toLowerCase().replaceAll("[^a-z0-9\\s]", " ");
        return Arrays.stream(cleaned.trim().split("\\s+"))
            .filter(w -> w.length() >= 3 && !STOPWORDS.contains(w))
            .collect(Collectors.toSet());
    }

    private double jaccard(Set<String> setA, Set<String> setB) {
        if (setA.isEmpty() || setB.isEmpty()) return 0;
        long intersection = setA.stream().filter(setB::contains).count();
        Set<String> union = new HashSet<>(setA);
        union.addAll(setB);
        return union.isEmpty() ? 0 : (double) intersection / union.size();
    }

    private double categoryScore(String catA, String catB) {
        String a = catA == null ? "" : catA.trim().toLowerCase();
        String b = catB == null ? "" : catB.trim().toLowerCase();
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        if ("other".equals(a) || "other".equals(b)) return 0.3;
        return 0;
    }

    private double dateScore(Instant dateA, Instant dateB, double windowDays) {
        double diffDays = Math.abs(dateA.toEpochMilli() - dateB.toEpochMilli()) / 86_400_000.0;
        return Math.max(0.0, 1.0 - diffDays / windowDays);
    }

    private double locationScore(String locA, String locB) {
        String a = locA == null ? "" : locA.trim().toLowerCase();
        String b = locB == null ? "" : locB.trim().toLowerCase();
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        if (a.contains(b) || b.contains(a)) return 0.6;
        return 0;
    }

    private double textScore(Post a, Post b) {
        Set<String> setA = tokenize(a.getTitle() + " " + a.getDescription());
        Set<String> setB = tokenize(b.getTitle() + " " + b.getDescription());
        return jaccard(setA, setB);
    }
}
