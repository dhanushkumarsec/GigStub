package com.gigstub.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gigstub.dto.booking.SeatUpdateEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class SeatEventBroadcaster implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(SeatEventBroadcaster.class);
    private static final String CHANNEL_PREFIX = "gigstub:seat-updates:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> emittersByEvent = new ConcurrentHashMap<>();

    public SeatEventBroadcaster(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public SseEmitter subscribe(UUID eventId) {
        SseEmitter emitter = new SseEmitter(0L);
        CopyOnWriteArrayList<SseEmitter> list = emittersByEvent.computeIfAbsent(
                eventId, id -> new CopyOnWriteArrayList<>());
        list.add(emitter);

        Runnable cleanup = () -> removeEmitter(eventId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("eventId", eventId, "timestamp", Instant.now())));
        } catch (IOException ex) {
            cleanup.run();
        }
        return emitter;
    }

    public void publish(UUID eventId, List<UUID> seatIds, String action) {
        if (seatIds == null || seatIds.isEmpty()) {
            return;
        }
        SeatUpdateEvent payload = new SeatUpdateEvent(eventId, seatIds, action, Instant.now());
        try {
            String json = objectMapper.writeValueAsString(payload);
            redisTemplate.convertAndSend(CHANNEL_PREFIX + eventId, json);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to serialize seat update event for {}", eventId, ex);
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
        if (!channel.startsWith(CHANNEL_PREFIX)) {
            return;
        }
        String eventIdStr = channel.substring(CHANNEL_PREFIX.length());
        UUID eventId;
        try {
            eventId = UUID.fromString(eventIdStr);
        } catch (IllegalArgumentException ex) {
            return;
        }

        CopyOnWriteArrayList<SseEmitter> emitters = emittersByEvent.get(eventId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }

        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("seat-update").data(body));
            } catch (Exception ex) {
                removeEmitter(eventId, emitter);
            }
        }
    }

    private void removeEmitter(UUID eventId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = emittersByEvent.get(eventId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emittersByEvent.remove(eventId, list);
            }
        }
    }
}
