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
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ImageService {

    private final ImageRepository imageRepository;
    private final AccountRepository accountRepository;

    /**
     * An account has one image, so a new upload replaces it. A second row would make the account
     * impossible to load. The account lock keeps parallel uploads from creating two rows.
     */
    public void uploadImage(MultipartFile imageFile, Long accountId) throws IOException {
        byte[] content = UploadedFiles.readImage(imageFile);
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found."));
        Image image = imageRepository.findByAccount_Id(accountId)
                .orElseGet(() -> Image.builder().account(account).build());
        image.setImageByte(content);
        image.setImageName(UploadedFiles.displayName(imageFile));
        imageRepository.save(image);
        log.info("Image upload finished.");
    }

    @Transactional(readOnly = true)
    public byte[] downloadImage(Long imageId) {
        return imageRepository.findById(imageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image was not found."))
                .getImageByte();
    }

    @Transactional(readOnly = true)
    public List<ImageDtoResponse> findAll() {
        return imageRepository.findAll().stream().map(this::mapDto).collect(Collectors.toList());
    }

    private ImageDtoResponse mapDto(Image image) {
        return ImageDtoResponse.builder()
                .id(image.getId())
                .accountId(image.getAccount().getId())
                .imageName(image.getImageName())
                .build();
    }
}
