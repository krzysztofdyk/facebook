package facebook.xml;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Loading an Xml always loads its content, so the list has its own query. */
@Repository
public interface XmlRepository extends JpaRepository<Xml,Long> {

    @Query("SELECT new facebook.xml.XmlDtoResponse(x.id, x.xmlName) FROM Xml x ORDER BY x.id")
    List<XmlDtoResponse> findAllWithoutContent();

    @Modifying
    @Query("DELETE FROM Xml x WHERE x.id = :id")
    int deleteXml(Long id);
}
