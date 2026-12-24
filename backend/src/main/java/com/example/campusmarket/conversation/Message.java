package com.example.campusmarket.conversation;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "messages")
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID conversationId;
    private UUID senderId;
    private String body;
    private Instant createdAt;

    protected Message() {}

    Message(UUID conversationId, UUID senderId, String body, Instant now) {
        this.conversationId = conversationId;
        this.senderId = senderId;
        this.body = body;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public UUID getSenderId() {
        return senderId;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
