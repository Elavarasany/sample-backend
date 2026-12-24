package com.villageseva;

import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:search;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.jwt.secret=local-test-placeholder-12345678901234567890123456789012"
})
class ServiceSearchTest {
    @Autowired PostRepo posts;
    @Autowired ServiceController controller;

    @BeforeEach
    void clear() { posts.deleteAll(); }

    private void add(String title, Double lat, Double lng) {
        ServicePost post = new ServicePost();
        post.deviceId = "test";
        post.category = "JCB";
        post.title = title;
        post.providerName = "Provider";
        post.phone = "9876543210";
        post.village = "Village";
        post.price = BigDecimal.TEN;
        post.unit = "hr";
        post.lat = lat;
        post.lng = lng;
        posts.save(post);
    }

    @Test
    void findsNearbyPostsAcrossDateLineAndIncludesUnlocatedPosts() {
        add("Nearby", 0.0, -179.99);
        add("Far away", 0.0, 170.0);
        add("Unlocated", null, null);
        var results = controller.search("JCB", null, 0.0, 179.99, 10, null, null, null, true, "recommended");
        assertEquals(2, results.size());
        assertEquals("Nearby", results.get(0).title());
        assertEquals(2.22, results.get(0).distanceKm(), 0.01);
        assertEquals("Unlocated", results.get(1).title());
        assertNull(results.get(1).distanceKm());
    }

    @Test
    void searchesWithoutLocationAndRejectsIncompleteCoordinates() {
        add("Tractor", 11.0, 78.0);
        assertEquals(1, controller.search(null, "tractor", null, null, 15, null, null, null, true, "recommended").size());
        assertThrows(ResponseStatusException.class, () -> controller.search(null, null, 11.0, null, 15, null, null, null, true, "recommended"));
        assertThrows(ResponseStatusException.class, () -> controller.search(null, null, 91.0, 78.0, 15, null, null, null, true, "recommended"));
    }

    @Test
    void filtersAvailabilityAndPriceAndSortsResults() {
        add("Expensive", null, null);
        add("Cheap", null, null);
        var cheap = posts.findAll().stream().filter(p -> p.title.equals("Cheap")).findFirst().orElseThrow();
        cheap.price = BigDecimal.ONE;
        cheap.available = false;
        posts.save(cheap);
        assertEquals(1, controller.search(null, null, null, null, 10, "Village", null, null, true, "priceLow").size());
        var all = controller.search(null, null, null, null, 10, "Village", BigDecimal.ONE, BigDecimal.TEN, false, "priceLow");
        assertEquals(2, all.size());
        assertEquals("Cheap", all.get(0).title());
        assertFalse(all.get(0).available());
        assertThrows(ResponseStatusException.class, () -> controller.search(null, null, null, null, 10,
                null, BigDecimal.TEN, BigDecimal.ONE, true, "newest"));
    }
}
