package com.villageseva;

import com.villageseva.ServiceRequest.Status;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/requests")
public class RequestController {
    private final RequestRepo requests;
    private final PostRepo posts;
    private final RequestEvents events;
    private final DeviceRepo devices;

    public RequestController(RequestRepo requests, PostRepo posts, RequestEvents events, DeviceRepo devices) {
        this.requests = requests;
        this.posts = posts;
        this.events = events;
        this.devices = devices;
    }

    public record RequestInput(
            @NotBlank String postId,
            @NotBlank @Size(max = 40) String customerName,
            @NotNull @Pattern(regexp = "[6-9]\\d{9}", message = "Enter a 10-digit mobile number") String customerPhone,
            @Size(max = 100) String pickup,
            @Size(max = 100) String dropPlace,
            @Size(max = 60) String whenNeeded,
            @Size(max = 300) String details) {}

    public record RequestView(String id, String serviceTitle, String providerName, String providerPhone,
                              String customerName, String customerPhone, String pickup, String dropPlace,
                              String whenNeeded, String details, Status status, Instant createdAt) {
        static RequestView of(ServiceRequest r) {
            return new RequestView(r.id, r.serviceTitle, r.providerName, r.providerPhone, r.customerName,
                    r.customerPhone, r.pickup, r.dropPlace, r.whenNeeded, r.details, r.status, r.createdAt);
        }
    }

    public record StatusInput(@NotNull Status status) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RequestView create(@AuthenticationPrincipal String deviceId, @Valid @RequestBody RequestInput in) {
        VerifiedDevice.require(devices, deviceId);
        if (requests.countByCustomerDeviceIdAndStatus(deviceId, Status.PENDING) >= 20)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Too many pending requests");
        ServicePost p = posts.findById(in.postId()).filter(x -> x.available && !x.hidden)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Service not available"));
        ServiceRequest r = new ServiceRequest();
        r.postId = p.id;
        r.serviceTitle = p.title;
        r.providerName = p.providerName;
        r.providerPhone = p.phone;
        r.providerDeviceId = p.deviceId;
        r.customerDeviceId = deviceId;
        r.customerName = in.customerName().trim();
        r.customerPhone = in.customerPhone();
        r.pickup = in.pickup();
        r.dropPlace = in.dropPlace();
        r.whenNeeded = in.whenNeeded();
        r.details = in.details();
        ServiceRequest saved = requests.save(r);
        events.changed(saved);
        return RequestView.of(saved);
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter events(@AuthenticationPrincipal String deviceId) {
        return events.subscribe(deviceId);
    }

    @GetMapping("/sent")
    List<RequestView> sent(@AuthenticationPrincipal String deviceId) {
        VerifiedDevice.require(devices, deviceId);
        return requests.findTop100ByCustomerDeviceIdOrderByCreatedAtDesc(deviceId).stream().map(RequestView::of).toList();
    }

    @GetMapping("/incoming")
    List<RequestView> incoming(@AuthenticationPrincipal String deviceId) {
        VerifiedDevice.require(devices, deviceId);
        return requests.findTop100ByProviderDeviceIdOrderByCreatedAtDesc(deviceId).stream().map(RequestView::of).toList();
    }

    /** Provider: accept or decline. Customer: cancel. */
    @PatchMapping("/{id}")
    RequestView status(@AuthenticationPrincipal String deviceId, @PathVariable String id,
                       @Valid @RequestBody StatusInput in) {
        VerifiedDevice.require(devices, deviceId);
        ServiceRequest r = requests.findById(id)
                .filter(x -> deviceId.equals(x.providerDeviceId) || deviceId.equals(x.customerDeviceId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean provider = deviceId.equals(r.providerDeviceId)
                && r.status == Status.PENDING && (in.status() == Status.ACCEPTED || in.status() == Status.DECLINED);
        boolean customer = deviceId.equals(r.customerDeviceId) && in.status() == Status.CANCELLED
                && (r.status == Status.PENDING || r.status == Status.ACCEPTED);
        if (!provider && !customer)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That change is not allowed");
        r.status = in.status();
        ServiceRequest saved = requests.save(r);
        events.changed(saved);
        return RequestView.of(saved);
    }
}
