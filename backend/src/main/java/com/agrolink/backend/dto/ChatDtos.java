package com.agrolink.backend.dto;

import java.util.List;

public class ChatDtos {

    public record ChatRequest(String message) {}

    /**
     * actionType: null | "LISTING_CREATED" | "ORDER_PLACED"
     * actionData: the ProductResponse or OrderResponse object (serialised as Object for flexibility)
     */
    public record ChatResponse(
            String reply,
            String actionType,
            Object actionData
    ) {}

    public record ChatHistoryEntry(String role, String content) {}

    public record HistoryResponse(List<ChatHistoryEntry> history) {}
}
