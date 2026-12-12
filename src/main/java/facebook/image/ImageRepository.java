package facebook.image;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Loading an Image always loads its content, so lists and ids have their own queries. */
@Repository
public interface ImageRepository extends JpaRepository<Image, Long> {

    /** Databases from before images were replaced may have several for one account; the newest counts. */
    Optional<Image> findFirstByAccount_IdOrderByIdDesc(Long accountId);

    boolean existsByIdAndAccount_Id(Long id, Long accountId);

    @Query("SELECT new facebook.image.ImageDtoResponse(i.id, i.account.id, i.imageName) FROM Image i WHERE i.account IS NOT NULL ORDER BY i.id")
    List<ImageDtoResponse> findAllWithoutContent();

    @Query("SELECT MAX(i.id) FROM Image i WHERE i.account.id = :accountId")
    Long findIdByAccount(Long accountId);

    @Modifying
    @Query("DELETE FROM Image i WHERE i.id = :id")
    int deleteImage(Long id);
}
