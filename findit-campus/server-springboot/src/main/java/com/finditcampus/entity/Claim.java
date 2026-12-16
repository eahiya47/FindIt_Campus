package com.finditcampus.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
    name = "claims",
    uniqueConstraints = @UniqueConstraint(name = "uk_claim_post_claimant", columnNames = {"post_id", "claimant_id"})
)
public class Claim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false)
    private Post post;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claimant_id", nullable = false)
    private User claimant;

    @Column(nullable = false)
    private String status = "PENDING"; // PENDING | CONFIRMED | REJECTED

    private Instant claimantLastReadAt;
    private Instant finderLastReadAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "claim", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<ClaimAttempt> attempts = new ArrayList<>();

    @OneToOne(mappedBy = "claim", cascade = CascadeType.ALL, orphanRemoval = true)
    private Conversation conversation;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Post getPost() { return post; }
    public void setPost(Post post) { this.post = post; }
    public User getClaimant() { return claimant; }
    public void setClaimant(User claimant) { this.claimant = claimant; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getClaimantLastReadAt() { return claimantLastReadAt; }
    public void setClaimantLastReadAt(Instant claimantLastReadAt) { this.claimantLastReadAt = claimantLastReadAt; }
    public Instant getFinderLastReadAt() { return finderLastReadAt; }
    public void setFinderLastReadAt(Instant finderLastReadAt) { this.finderLastReadAt = finderLastReadAt; }
    public Instant getCreatedAt() { return createdAt; }
    public List<ClaimAttempt> getAttempts() { return attempts; }
    public Conversation getConversation() { return conversation; }
    public void setConversation(Conversation conversation) { this.conversation = conversation; }
}
