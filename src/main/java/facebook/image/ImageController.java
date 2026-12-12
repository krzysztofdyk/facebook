package facebook.image;

import facebook.files.ImageType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/images")
public class ImageController {

    private final ImageService imageService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<ImageDtoResponse> getAllImages() {
        return imageService.findAll();
    }

    @PostMapping("/upload/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public ImageDtoResponse uploadFile(@RequestParam("image") MultipartFile image, @PathVariable Long accountId) throws IOException {
        log.info("Image upload started.");
        return imageService.uploadImage(image, accountId);
    }

    /** Files stored before uploads were checked may be anything, so those are only offered for download. */
    @GetMapping("/download/{imageId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnImage(#imageId)")
    public ResponseEntity<byte[]> download(@PathVariable Long imageId) {
        byte[] content = imageService.downloadImage(imageId);
        ImageType type = ImageType.detect(content);
        if (type == null) {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("image").build().toString())
                    .body(content);
        }
        return ResponseEntity.ok().contentType(type.getMediaType()).body(content);
    }

    @DeleteMapping("/{imageId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnImage(#imageId)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteImage(@PathVariable Long imageId) {
        imageService.deleteImage(imageId);
    }
}
