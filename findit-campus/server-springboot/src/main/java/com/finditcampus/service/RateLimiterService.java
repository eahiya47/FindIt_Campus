package com.finditcampus.service;

import com.finditcampus.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimiterService {

    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public void checkLimit(String bucketName, String clientIp, long windowMs, int maxRequests, String message) {
        String key = bucketName + ":" + (clientIp == null ? "unknown" : clientIp);
        long now = System.currentTimeMillis();
        long cutoff = now - windowMs;

        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, message);
            }
            timestamps.addLast(now);
        }
    }
}
