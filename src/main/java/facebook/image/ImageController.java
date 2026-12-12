package facebook.image;

import facebook.files.ImageType;
import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Images")
public class ImageController {

    private final ImageService imageService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List images", description = "Without their content.")
    public List<ImageDtoResponse> getAllImages() {
        return imageService.findAll();
    }

    @PostMapping("/upload/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @Operation(summary = "Upload a profile photo", description = "JPEG, PNG or GIF, up to 5 MB. Replaces the previous photo of the account.")
    @ErrorResponse(code = 400, message = "The file has to be sent as multipart/form-data.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 413, message = "The file is too large.")
    @ErrorResponse(code = 415, message = "Only JPEG, PNG and GIF images are accepted.")
    public ImageDtoResponse uploadFile(@RequestParam("image") MultipartFile image, @PathVariable Long accountId) throws IOException {
        log.info("Image upload started.");
        return imageService.uploadImage(image, accountId);
    }

    /** Files stored before uploads were checked may be anything, so those are only offered for download. */
    @GetMapping("/download/{imageId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnImage(#imageId)")
    @Operation(summary = "Download an image", description = "Needs the token, so `<img src>` is not enough: fetch it as a blob.",
            responses = @ApiResponse(responseCode = "200", description = "OK", content = {
                    @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
                    @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
                    @Content(mediaType = "image/gif", schema = @Schema(type = "string", format = "binary"))}))
    @ErrorResponse(code = 404, message = "Image was not found.")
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
    @Operation(summary = "Delete an image")
    @ErrorResponse(code = 404, message = "Image was not found.")
    public void deleteImage(@PathVariable Long imageId) {
        imageService.deleteImage(imageId);
    }
}
