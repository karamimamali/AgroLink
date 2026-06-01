package com.agrolink.backend.controller;

import com.agrolink.backend.dto.ChatDtos;
import com.agrolink.backend.service.ChatbotService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chatbot")
@RequiredArgsConstructor
public class ChatbotController {

    private final ChatbotService chatbotService;

    @PostMapping("/message")
    public ChatDtos.ChatResponse sendMessage(
            @RequestHeader("X-Auth-Token") String token,
            @RequestBody ChatDtos.ChatRequest request
    ) {
        return chatbotService.chat(token, request.message());
    }

    @GetMapping("/history")
    public ChatDtos.HistoryResponse getHistory(
            @RequestHeader("X-Auth-Token") String token
    ) {
        List<ChatDtos.ChatHistoryEntry> history = chatbotService.getHistory(token);
        return new ChatDtos.HistoryResponse(history);
    }
}
