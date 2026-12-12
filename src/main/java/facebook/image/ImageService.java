package facebook.image;

import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.files.UploadedFiles;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ImageService {

    private final ImageRepository imageRepository;
    private final AccountRepository accountRepository;

    /**
     * An account has one image, so a new upload replaces it. The account lock keeps parallel
     * uploads from creating two rows.
     */
    public ImageDtoResponse uploadImage(MultipartFile imageFile, Long accountId) throws IOException {
        byte[] content = UploadedFiles.readImage(imageFile);
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found."));
        Image image = imageRepository.findFirstByAccount_IdOrderByIdDesc(accountId)
                .orElseGet(() -> Image.builder().account(account).build());
        image.setImageByte(content);
        image.setImageName(UploadedFiles.displayName(imageFile));
        Image saved = imageRepository.save(image);
        log.info("Image upload finished.");
        return new ImageDtoResponse(saved.getId(), accountId, saved.getImageName());
    }

    @Transactional(readOnly = true)
    public byte[] downloadImage(Long imageId) {
        byte[] content = imageRepository.findById(imageId).orElseThrow(ImageService::notFound).getImageByte();
        if (content == null) {
            log.warn("Image {} has no content. Was db/manual/05_migrate_files.sql run?", imageId);
            throw notFound();
        }
        return content;
    }

    public void deleteImage(Long imageId) {
        if (imageRepository.deleteImage(imageId) == 0) {
            throw notFound();
        }
        log.info("Image {} was deleted.", imageId);
    }

    @Transactional(readOnly = true)
    public List<ImageDtoResponse> findAll() {
        return imageRepository.findAllWithoutContent();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Image was not found.");
    }
}
