package com.villageseva;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/services")
public class ServiceController {
    private final PostRepo posts;
    private final ReportRepo reports;

    public ServiceController(PostRepo posts, ReportRepo reports) {
        this.posts = posts;
        this.reports = reports;
    }

    public record PostInput(
            @NotBlank @Size(max = 40) String category,
            @NotBlank @Size(max = 60) String title,
            @NotBlank @Size(max = 40) String providerName,
            @NotNull @Pattern(regexp = "[6-9]\\d{9}", message = "Enter a 10-digit mobile number") String phone,
            @NotBlank @Size(max = 60) String village,
            @DecimalMin("-90") @DecimalMax("90") Double lat,
            @DecimalMin("-180") @DecimalMax("180") Double lng,
            @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal price,
            @NotBlank @Size(max = 10) String unit,
            @Size(max = 200) String about,
            Boolean available) {}

    /** What others see. The owner's device id is never sent. */
    public record PostView(String id, String category, String title, String providerName, String phone,
                           String village, Double lat, Double lng, BigDecimal price, String unit, String about,
                           boolean available, Double distanceKm) {
        static PostView of(ServicePost p, Double km) {
            return new PostView(p.id, p.category, p.title, p.providerName, p.phone, p.village, p.lat, p.lng,
                    p.price, p.unit, p.about, p.available, km);
        }
    }

    @GetMapping
    List<PostView> search(@RequestParam(required = false) String category,
                          @RequestParam(required = false) String q,
                          @RequestParam(required = false) Double lat,
                          @RequestParam(required = false) Double lng,
                          @RequestParam(defaultValue = "10") double radiusKm) {
        boolean gps = lat != null && lng != null;
        double radius = Math.clamp(radiusKm, 1.0, 100.0);
        double dLat = gps ? radius / 111.0 : 180;
        double dLng = gps ? radius / (111.0 * Math.max(0.1, Math.cos(Math.toRadians(lat)))) : 360;
        double cLat = gps ? lat : 0, cLng = gps ? lng : 0;
        String like = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%";
        String cat = category == null || category.isBlank() ? null : category;

        return posts.search(cat, like, cLat - dLat, cLat + dLat, cLng - dLng, cLng + dLng, PageRequest.of(0, 200))
                .stream()
                .map(p -> PostView.of(p, gps && p.lat != null && p.lng != null ? km(lat, lng, p.lat, p.lng) : null))
                .filter(v -> v.distanceKm() == null || v.distanceKm() <= radius)
                .sorted(Comparator.comparing(PostView::distanceKm, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @GetMapping("/mine")
    List<PostView> mine(@AuthenticationPrincipal String deviceId) {
        return posts.findByDeviceIdOrderByCreatedAtDesc(deviceId).stream().map(p -> PostView.of(p, null)).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PostView create(@AuthenticationPrincipal String deviceId, @Valid @RequestBody PostInput in) {
        if (posts.countByDeviceId(deviceId) >= 10)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You can have up to 10 posts");
        ServicePost p = new ServicePost();
        p.deviceId = deviceId;
        return save(p, in);
    }

    @PutMapping("/{id}")
    PostView update(@AuthenticationPrincipal String deviceId, @PathVariable String id, @Valid @RequestBody PostInput in) {
        return save(own(id, deviceId), in);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal String deviceId, @PathVariable String id) {
        posts.delete(own(id, deviceId));
    }

    /** Three different devices reporting a post hides it. */
    @PostMapping("/{id}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(@AuthenticationPrincipal String deviceId, @PathVariable String id) {
        ServicePost p = posts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (reports.existsByPostIdAndDeviceId(id, deviceId)) return;
        Report r = new Report();
        r.postId = id;
        r.deviceId = deviceId;
        reports.save(r);
        if (reports.countByPostId(id) >= 3) {
            p.hidden = true;
            posts.save(p);
        }
    }

    private ServicePost own(String id, String deviceId) {
        return posts.findByIdAndDeviceId(id, deviceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found"));
    }

    private PostView save(ServicePost p, PostInput in) {
        p.category = in.category();
        p.title = in.title().trim();
        p.providerName = in.providerName().trim();
        p.phone = in.phone();
        p.village = in.village().trim();
        p.lat = in.lat();
        p.lng = in.lng();
        p.price = in.price();
        p.unit = in.unit();
        p.about = in.about();
        p.available = in.available() == null || in.available();
        return PostView.of(posts.save(p), null);
    }

    private static double km(double lat1, double lng1, double lat2, double lng2) {
        double a = Math.pow(Math.sin(Math.toRadians(lat2 - lat1) / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(Math.toRadians(lng2 - lng1) / 2), 2);
        return Math.round(12742 * Math.asin(Math.sqrt(a)) * 10) / 10.0;
    }
}
