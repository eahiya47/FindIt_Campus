package com.finditcampus.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "verification_challenges")
public class VerificationChallenge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "found_post_id", nullable = false, unique = true)
    private Post foundPost;

    @Column(nullable = false)
    private String questionText;

    @Column(nullable = false)
    private String secretAnswer;

    @Column(nullable = false)
    private int maxAttempts = 3;

    public Long getId() { return id; }
    public Post getFoundPost() { return foundPost; }
    public void setFoundPost(Post foundPost) { this.foundPost = foundPost; }
    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }
    public String getSecretAnswer() { return secretAnswer; }
    public void setSecretAnswer(String secretAnswer) { this.secretAnswer = secretAnswer; }
    public int getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }
}
