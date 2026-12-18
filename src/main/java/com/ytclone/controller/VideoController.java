package com.ytclone.controller;

import com.ytclone.dto.ApiDtos.*;
import com.ytclone.entity.UserAccount;
import com.ytclone.entity.Video;
import com.ytclone.service.FileStorageService;
import com.ytclone.service.VideoService;
import jakarta.validation.Valid;
import org.springframework.core.io.UrlResource;
import org.springframework.core.io.support.ResourceRegion;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api")
public class VideoController {

    private static final long CHUNK_SIZE = 1024L * 1024L; // 1MB chunks for smooth seeking

    private final VideoService videoService;
    private final FileStorageService fileStorageService;

    public VideoController(VideoService videoService, FileStorageService fileStorageService) {
        this.videoService = videoService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping("/videos")
    public List<VideoSummaryDto> listVideos(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false, defaultValue = "latest") String sort
    ) {
        return videoService.listVideos(q, category, sort);
    }

    @GetMapping("/videos/resolve-url")
    public java.util.Map<String, Object> resolveUrl(@RequestParam String url) {
        return videoService.resolveUrlMetadata(url);
    }

    @GetMapping("/videos/{id}")
    public VideoDetailDto getVideo(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean recordView,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return videoService.getVideoDetail(id, currentUser, recordView);
    }

    @GetMapping("/videos/{id}/lob-info")
    public ExternalLobInfoDto getExternalLobInfo(@PathVariable Long id) {
        return videoService.getExternalLobInfo(id);
    }

    @PostMapping(value = "/videos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VideoSummaryDto uploadVideo(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false, defaultValue = "General") String category,
            @RequestParam(required = false, defaultValue = "0") Integer durationSeconds,
            @RequestParam(required = false) MultipartFile videoFile,
            @RequestParam(required = false) MultipartFile thumbnailFile,
            @RequestParam(required = false) String externalVideoUrl
    ) {
        return videoService.uploadVideo(
                currentUser, title, description, category, durationSeconds, videoFile, thumbnailFile, externalVideoUrl
        );
    }

    @PutMapping("/videos/{id}")
    public VideoSummaryDto updateVideo(
            @PathVariable Long id,
            @Valid @RequestBody UpdateVideoRequest request,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return videoService.updateVideo(id, currentUser, request);
    }

    @DeleteMapping("/videos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVideo(@PathVariable Long id, @AuthenticationPrincipal UserAccount currentUser) {
        videoService.deleteVideo(id, currentUser);
    }

    @GetMapping("/videos/{id}/stream")
    public ResponseEntity<ResourceRegion> streamVideo(
            @PathVariable Long id,
            @RequestHeader HttpHeaders headers
    ) throws IOException {
        Video video = videoService.findEntity(id);
        if (!video.isLocalFile()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Video is hosted externally");
        }
        Path filePath = fileStorageService.resolveVideo(video.getVideoSource());
        if (!Files.exists(filePath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Video file missing on disk");
        }

        UrlResource resource = new UrlResource(filePath.toUri());
        long contentLength = resource.contentLength();
        List<HttpRange> ranges = headers.getRange();

        ResourceRegion region;
        if (!ranges.isEmpty()) {
            HttpRange range = ranges.get(0);
            long start = range.getRangeStart(contentLength);
            long end = range.getRangeEnd(contentLength);
            long rangeLength = Math.min(CHUNK_SIZE, end - start + 1);
            region = new ResourceRegion(resource, start, rangeLength);
        } else {
            long rangeLength = Math.min(CHUNK_SIZE, contentLength);
            region = new ResourceRegion(resource, 0, rangeLength);
        }

        MediaType mediaType = MediaTypeFactory.getMediaType(resource)
                .orElse(MediaType.APPLICATION_OCTET_STREAM);

        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(mediaType)
                .body(region);
    }

    @GetMapping("/videos/{id}/thumbnail")
    public ResponseEntity<byte[]> getThumbnail(@PathVariable Long id) throws IOException {
        Video video = videoService.findEntity(id);
        if (video.getThumbnailSource() != null && video.getThumbnailSource().startsWith("local:")) {
            Path thumbPath = fileStorageService.resolveThumbnail(video.getThumbnailSource().substring(6));
            if (Files.exists(thumbPath)) {
                String contentType = Files.probeContentType(thumbPath);
                return ResponseEntity.ok()
                        .contentType(contentType != null ? MediaType.parseMediaType(contentType) : MediaType.IMAGE_JPEG)
                        .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)))
                        .body(Files.readAllBytes(thumbPath));
            }
        }
        String svg = generatePlaceholderSvg(video.getTitle(), video.getCategory(), video.getId());
        return ResponseEntity.ok()
                .contentType(MediaType.valueOf("image/svg+xml"))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)))
                .body(svg.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/videos/{id}/react")
    public ReactionResponse react(
            @PathVariable Long id,
            @Valid @RequestBody ReactionRequest request,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return videoService.toggleReaction(id, currentUser, request.type());
    }

    @GetMapping("/videos/{id}/comments")
    public List<CommentDto> getComments(
            @PathVariable Long id,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return videoService.getComments(id, currentUser);
    }

    @PostMapping("/videos/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentDto addComment(
            @PathVariable Long id,
            @Valid @RequestBody CommentRequest request,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return videoService.addComment(id, currentUser, request.content());
    }

    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(
            @PathVariable Long commentId,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        videoService.deleteComment(commentId, currentUser);
    }

    private String generatePlaceholderSvg(String title, String category, Long id) {
        String[][] palettes = {
                {"#1e1b4b", "#7c3aed"},
                {"#0f172a", "#0284c7"},
                {"#14532d", "#16a34a"},
                {"#450a0a", "#dc2626"},
                {"#431407", "#ea580c"},
                {"#1e293b", "#db2777"}
        };
        int idx = (int) (Math.abs(id != null ? id : 0) % palettes.length);
        String c1 = palettes[idx][0];
        String c2 = palettes[idx][1];
        String safeTitle = escapeXml(title != null && title.length() > 38 ? title.substring(0, 38) + "..." : (title != null ? title : "Video"));
        String safeCat = escapeXml(category != null ? category.toUpperCase() : "VIDEO");

        return """
                <svg xmlns="http://www.w3.org/2000/svg" width="640" height="360" viewBox="0 0 640 360">
                  <defs>
                    <linearGradient id="g" x1="0%%" y1="0%%" x2="100%%" y2="100%%">
                      <stop offset="0%%" stop-color="%s"/>
                      <stop offset="100%%" stop-color="%s"/>
                    </linearGradient>
                  </defs>
                  <rect width="640" height="360" fill="url(#g)"/>
                  <circle cx="540" cy="70" r="110" fill="white" fill-opacity="0.06"/>
                  <circle cx="90" cy="310" r="130" fill="white" fill-opacity="0.05"/>
                  <rect x="36" y="34" width="130" height="30" rx="15" fill="black" fill-opacity="0.35"/>
                  <text x="101" y="54" text-anchor="middle" fill="#f8fafc" font-family="Segoe UI, Arial, sans-serif" font-size="13" font-weight="700">%s</text>
                  <circle cx="320" cy="165" r="36" fill="black" fill-opacity="0.45"/>
                  <polygon points="310,148 310,182 340,165" fill="white"/>
                  <text x="36" y="315" fill="white" font-family="Segoe UI, Arial, sans-serif" font-size="24" font-weight="700">%s</text>
                </svg>
                """.formatted(c1, c2, safeCat, safeTitle);
    }

    private String escapeXml(String input) {
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
