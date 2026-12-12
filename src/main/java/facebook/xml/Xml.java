package facebook.xml;

import com.fasterxml.jackson.annotation.JsonIgnore;
import facebook.files.UploadedFiles;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import javax.persistence.*;

@Builder
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Xml {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    /**
     * Type bytea in PostgreSQL. Null only for files from the old column xml_byte that were not
     * moved yet by db/manual/05_migrate_files.sql.
     */
    @Column(name = "xml_data", length = UploadedFiles.MAX_SIZE)
    @JsonIgnore
    @ToString.Exclude
    private byte[] xmlByte;

    private String xmlName;
}
