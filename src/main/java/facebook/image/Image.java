package facebook.image;

import com.fasterxml.jackson.annotation.JsonIgnore;
import facebook.account.Account;
import facebook.files.UploadedFiles;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import javax.persistence.*;

@Builder
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Image {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @JsonIgnore
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    /**
     * Type bytea in PostgreSQL. Null only for images from the old column image_byte that were not
     * moved yet by db/manual/05_migrate_files.sql.
     */
    @Column(name = "image_data", length = UploadedFiles.MAX_SIZE)
    @JsonIgnore
    @ToString.Exclude
    private byte[] imageByte;

    private String imageName;
}
