package com.villageseva;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Live signals for changes to a device's requests. Request details remain in the regular API. */
@Service
public class RequestEvents {
    private final ConcurrentHashMap<String, Set<SseEmitter>> subscribers = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String deviceId) {
        SseEmitter emitter = new SseEmitter(0L);
        subscribers.computeIfAbsent(deviceId, key -> ConcurrentHashMap.newKeySet()).add(emitter);
        Runnable cleanup = () -> remove(deviceId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(error -> cleanup.run());
        send(deviceId, emitter, SseEmitter.event().name("connected").data("ready"));
        return emitter;
    }

    public void changed(ServiceRequest request) {
        signal(request.customerDeviceId);
        if (!java.util.Objects.equals(request.customerDeviceId, request.providerDeviceId))
            signal(request.providerDeviceId);
    }

    private void signal(String deviceId) {
        Set<SseEmitter> listeners = subscribers.get(deviceId);
        if (listeners != null)
            listeners.forEach(emitter -> send(deviceId, emitter, SseEmitter.event().name("changed").data("requests")));
    }

    @Scheduled(fixedDelay = 20000)
    public void heartbeat() {
        subscribers.forEach((deviceId, listeners) ->
            listeners.forEach(emitter -> send(deviceId, emitter, SseEmitter.event().comment("keepalive"))));
    }

    private void send(String deviceId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException ex) {
            remove(deviceId, emitter);
        }
    }

    private void remove(String deviceId, SseEmitter emitter) {
        subscribers.computeIfPresent(deviceId, (key, listeners) -> {
            listeners.remove(emitter);
            return listeners.isEmpty() ? null : listeners;
        });
    }
}
