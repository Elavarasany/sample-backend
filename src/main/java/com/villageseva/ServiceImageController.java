package com.villageseva;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/services")
public class ServiceImageController {
    private final String privateKey;
    private final ObjectMapper json;

    public ServiceImageController(@Value("${app.imagekit.private-key:}") String privateKey, ObjectMapper json) {
        this.privateKey = privateKey;
        this.json = json;
    }

    public record ImageResult(String url) {}

    @PostMapping(value = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImageResult upload(@RequestParam("file") MultipartFile file) {
        if (privateKey.isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image uploads are not configured");
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an image up to 5 MB");
        try {
            byte[] bytes = file.getBytes();
            String type = imageType(bytes);
            if (type == null)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a JPEG, PNG or WebP image");
            String boundary = "VillageSeva" + UUID.randomUUID();
            String name = UUID.randomUUID() + "." + type;
            String mime = type.equals("jpg") ? "image/jpeg" : "image/" + type;
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"fileName\"\r\n\r\n" + name + "\r\n");
            write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name
                    + "\"\r\nContent-Type: " + mime + "\r\n\r\n");
            body.write(bytes);
            write(body, "\r\n--" + boundary + "--\r\n");
            String basic = Base64.getEncoder().encodeToString((privateKey + ":").getBytes(StandardCharsets.UTF_8));
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://upload.imagekit.io/api/v1/files/upload"))
                    .timeout(Duration.ofSeconds(40)).header("Authorization", "Basic " + basic)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
            HttpResponse<String> response;
            try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
                response = client.send(request, HttpResponse.BodyHandlers.ofString());
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) throw uploadFailed();
            Map<?, ?> result = json.readValue(response.body(), Map.class);
            if (!(result.get("url") instanceof String url) || !url.startsWith("https://")) throw uploadFailed();
            return new ImageResult(url);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw uploadFailed();
        } catch (IOException | tools.jackson.core.JacksonException ex) {
            throw uploadFailed();
        }
    }

    private static void write(ByteArrayOutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.UTF_8));
    }

    static String imageType(byte[] b) {
        if (b.length >= 3 && (b[0] & 255) == 0xff && (b[1] & 255) == 0xd8 && (b[2] & 255) == 0xff) return "jpg";
        if (b.length >= 8 && (b[0] & 255) == 0x89 && b[1] == 0x50 && b[2] == 0x4e && b[3] == 0x47
                && b[4] == 0x0d && b[5] == 0x0a && b[6] == 0x1a && b[7] == 0x0a) return "png";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "webp";
        return null;
    }

    private static ResponseStatusException uploadFailed() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Image upload failed. Please try again");
    }
}
