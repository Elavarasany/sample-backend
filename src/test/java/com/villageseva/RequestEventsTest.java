package com.villageseva;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

class RequestEventsTest {
    @RestController
    static class StreamController {
        private final RequestEvents events;
        StreamController(RequestEvents events) { this.events = events; }
        @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter stream() { return events.subscribe("provider"); }
    }

    @Test
    void sendsChangesToTheConnectedParticipant() throws Exception {
        RequestEvents events = new RequestEvents();
        var mvc = MockMvcBuilders.standaloneSetup(new StreamController(events)).build();
        var stream = mvc.perform(get("/events")).andExpect(request().asyncStarted()).andReturn();
        ServiceRequest request = new ServiceRequest();
        request.customerDeviceId = "customer";
        request.providerDeviceId = "provider";
        events.changed(request);
        String body = stream.getResponse().getContentAsString();
        assertThat(body).contains("event:connected", "event:changed");
    }
}
