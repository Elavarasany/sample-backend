package com.villageseva;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/services")
public class ServiceController {
    private final PostRepo posts;
    private final ReportRepo reports;
    private final DeviceRepo devices;

    public ServiceController(PostRepo posts, ReportRepo reports, DeviceRepo devices) {
        this.posts = posts;
        this.reports = reports;
        this.devices = devices;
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
            Boolean available,
            @Size(max = 2048) @Pattern(regexp = "https://.+") String imageUrl) {}

    /** What others see. The owner's device id is never sent. */
    public record PostView(String id, String category, String title, String providerName, String phone,
                           String village, Double lat, Double lng, BigDecimal price, String unit, String about,
                           boolean available, Double distanceKm, String imageUrl) {
        static PostView of(ServicePost p, Double km) {
            return new PostView(p.id, p.category, p.title, p.providerName, p.phone, p.village,
                    approximate(p.lat), approximate(p.lng), p.price, p.unit, p.about, p.available, km, p.imageUrl);
        }
        static PostView owner(ServicePost p) {
            return new PostView(p.id, p.category, p.title, p.providerName, p.phone, p.village, p.lat, p.lng,
                    p.price, p.unit, p.about, p.available, null, p.imageUrl);
        }
        private static Double approximate(Double coordinate) {
            return coordinate == null ? null : Math.round(coordinate * 1000.0) / 1000.0;
        }
    }

    @GetMapping
    List<PostView> search(@RequestParam(required = false) String category,
                          @RequestParam(required = false) String q,
                          @RequestParam(required = false) Double lat,
                          @RequestParam(required = false) Double lng,
                          @RequestParam(defaultValue = "10") double radiusKm,
                          @RequestParam(required = false) String village,
                          @RequestParam(required = false) BigDecimal minPrice,
                          @RequestParam(required = false) BigDecimal maxPrice,
                          @RequestParam(defaultValue = "true") boolean availableOnly,
                          @RequestParam(defaultValue = "recommended") String sort) {
        validatePosition(lat, lng);
        if ((minPrice != null && minPrice.signum() < 0) || (maxPrice != null && maxPrice.signum() < 0)
                || (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid price range");
        Sort order = switch (sort) {
            case "recommended", "newest" -> Sort.by(Sort.Direction.DESC, "createdAt");
            case "priceLow" -> Sort.by(Sort.Direction.ASC, "price").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            case "priceHigh" -> Sort.by(Sort.Direction.DESC, "price").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            case "name" -> Sort.by(Sort.Direction.ASC, "title");
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown sort option");
        };
        if (!Double.isFinite(radiusKm))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid radius");
        boolean gps = lat != null;
        double radius = Math.clamp(radiusKm, 1.0, 100.0);
        double angular = radius / 6371.0;
        double dLat = Math.toDegrees(angular);
        double minLat = gps ? Math.max(-90, lat - dLat) : -90;
        double maxLat = gps ? Math.min(90, lat + dLat) : 90;
        double minLng = -180, maxLng = 180;
        boolean wrapLng = false;
        if (gps && minLat > -90 && maxLat < 90) {
            double dLng = Math.toDegrees(Math.asin(Math.min(1, Math.sin(angular) / Math.cos(Math.toRadians(lat)))));
            minLng = normalizeLongitude(lng - dLng);
            maxLng = normalizeLongitude(lng + dLng);
            wrapLng = minLng > maxLng;
        }
        String like = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%";
        String cat = category == null || category.isBlank() ? null : category;

        String villageLike = village == null || village.isBlank() ? null : "%" + village.trim().toLowerCase(java.util.Locale.ROOT) + "%";
        var results = posts.search(cat, like, villageLike, minPrice, maxPrice, availableOnly,
                        minLat, maxLat, minLng, maxLng, wrapLng, PageRequest.of(0, 200, order))
                .stream()
                .filter(p -> !gps || p.lat == null || p.lng == null || km(lat, lng, p.lat, p.lng) <= radius)
                .map(p -> PostView.of(p, gps && p.lat != null && p.lng != null ? km(lat, lng, p.lat, p.lng) : null))
                .toList();
        if (sort.equals("recommended") && gps)
            return results.stream().sorted(Comparator.comparing(PostView::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        return results;
    }

    @GetMapping("/mine")
    List<PostView> mine(@AuthenticationPrincipal String deviceId) {
        VerifiedDevice.require(devices, deviceId);
        return posts.findByDeviceIdOrderByCreatedAtDesc(deviceId).stream().map(PostView::owner).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PostView create(@AuthenticationPrincipal String deviceId, @Valid @RequestBody PostInput in) {
        VerifiedDevice.require(devices, deviceId);
        if (posts.countByDeviceId(deviceId) >= 10)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You can have up to 10 posts");
        ServicePost p = new ServicePost();
        p.deviceId = deviceId;
        return save(p, in);
    }

    @PutMapping("/{id}")
    PostView update(@AuthenticationPrincipal String deviceId, @PathVariable String id, @Valid @RequestBody PostInput in) {
        VerifiedDevice.require(devices, deviceId);
        return save(own(id, deviceId), in);
    }

    public record AvailabilityInput(@NotNull Boolean available) {}

    @PatchMapping("/{id}/availability")
    PostView availability(@AuthenticationPrincipal String deviceId, @PathVariable String id,
                          @Valid @RequestBody AvailabilityInput in) {
        VerifiedDevice.require(devices, deviceId);
        ServicePost post = own(id, deviceId);
        post.available = in.available();
        return PostView.owner(posts.save(post));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal String deviceId, @PathVariable String id) {
        VerifiedDevice.require(devices, deviceId);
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
        validatePosition(in.lat(), in.lng());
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
        p.imageUrl = in.imageUrl();
        p.available = in.available() == null || in.available();
        return PostView.owner(posts.save(p));
    }

    private static void validatePosition(Double lat, Double lng) {
        if ((lat == null) != (lng == null) || (lat != null &&
                (!Double.isFinite(lat) || !Double.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a valid latitude and longitude together");
    }

    private static double normalizeLongitude(double lng) {
        return ((lng + 180) % 360 + 360) % 360 - 180;
    }

    private static double km(double lat1, double lng1, double lat2, double lng2) {
        double a = Math.pow(Math.sin(Math.toRadians(lat2 - lat1) / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(Math.toRadians(lng2 - lng1) / 2), 2);
        return 12742 * Math.asin(Math.sqrt(Math.clamp(a, 0, 1)));
    }
}
