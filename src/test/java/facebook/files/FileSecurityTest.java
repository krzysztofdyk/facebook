package facebook.files;

import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.image.Image;
import facebook.image.ImageRepository;
import facebook.support.H2IntegrationTest;
import facebook.support.TestFiles;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import facebook.xml.Xml;
import facebook.xml.XmlRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class FileSecurityTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private ImageRepository imageRepository;
    @Autowired
    private XmlRepository xmlRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private TransactionTemplate transaction;
    @Value("${files.dir}")
    private String directory;

    private TestUser user;
    private TestUser admin;

    @BeforeEach
    void createUsers() throws Exception {
        user = users.create(AccountRole.Technican);
        admin = users.create(AccountRole.Admin);
    }

    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png", "gif"})
    void imageComesBackUnchangedWithItsRealType(String format) throws Exception {
        byte[] content = TestFiles.image(format, 3, 3);
        uploadImage("photo.txt", content).andExpect(status().isOk());

        user.perform(get("/api/images/download/{id}", onlyImage().getId())).andExpect(status().isOk())
                .andExpect(content().contentType("image/" + format)).andExpect(content().bytes(content));
    }

    @Test
    void pathInFileNameIsNeverUsed() throws Exception {
        uploadImage("../../evil<1>.png", TestFiles.png(2, 2)).andExpect(status().isOk());
        assertEquals("evil1.png", onlyImage().getImageName());

        uploadXml("..\\..\\evil.xml", "<a><b>1</b></a>").andExpect(status().isOk());
        Xml xml = lastXml();
        assertEquals("evil.xml", xml.getXmlName());

        MockHttpServletResponse response = admin.perform(get("/api/xml/download/{id}", xml.getId()))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertFalse(savedName(response).contains("evil"));
        assertArrayEquals("<a><b>1</b></a>".getBytes(), response.getContentAsByteArray());
        assertArrayEquals(response.getContentAsByteArray(), Files.readAllBytes(Paths.get(directory, savedName(response))));
    }

    @Test
    void newImageReplacesOldOneAndAccountStaysUsable() throws Exception {
        uploadImage("a.png", TestFiles.png(2, 2)).andExpect(status().isOk());
        uploadImage("b.png", TestFiles.png(3, 3)).andExpect(status().isOk());

        assertEquals("b.png", onlyImage().getImageName());
        user.perform(get("/api/accounts/me")).andExpect(status().isOk());
    }

    @Test
    void filesOfWrongTypeAreRejected() throws Exception {
        uploadImage("a.png", "<html>".getBytes()).andExpect(status().isUnsupportedMediaType());
        byte[] onlySignature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2};
        uploadImage("a.png", onlySignature).andExpect(status().isUnsupportedMediaType());
        uploadImage("a.png", new byte[0]).andExpect(status().isBadRequest());
        uploadImage("a.png", hugeDimensions()).andExpect(status().isUnsupportedMediaType());
        assertTrue(imageRepository.findFirstByAccount_IdOrderByIdDesc(user.id).isEmpty());

        uploadXml("a.xml", "not xml").andExpect(status().isUnsupportedMediaType());
        uploadXml("a.xml", "<a>").andExpect(status().isUnsupportedMediaType());
        uploadXml("a.xml", "<a>".repeat(101) + "</a>".repeat(101)).andExpect(status().isUnsupportedMediaType());
        uploadXml("a.xml", "<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///c:/windows/win.ini\">]><a>&x;</a>")
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void tooLargeFilesAreRejected() throws Exception {
        byte[] tooLarge = new byte[5 * 1024 * 1024 + 1];

        uploadImage("a.png", tooLarge).andExpect(status().isPayloadTooLarge());
        admin.perform(multipart("/api/xml/upload").file(new MockMultipartFile("xml", "a.xml", "text/xml", tooLarge)))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void entitiesInXmlStoredEarlierAreNotResolved() throws Exception {
        Path secret = Files.createTempFile("secret", ".txt");
        Files.writeString(secret, "TOP-SECRET");
        Xml old = xmlRepository.save(Xml.builder().xmlName("old.xml").xmlByte(("<!DOCTYPE a [<!ENTITY x SYSTEM \""
                + secret.toUri() + "\">]><a><b>&x;</b></a>").getBytes(StandardCharsets.UTF_8)).build());
        try {
            String json = "";
            try {
                json = admin.perform(get("/api/xml/json/{id}", old.getId())).andReturn().getResponse().getContentAsString();
            } catch (Exception refused) {
                // Refusing to parse it is fine too.
            }
            assertFalse(json.contains("TOP-SECRET"));
        } finally {
            Files.delete(secret);
        }
    }

    @Test
    void unknownOldFileIsOnlyOfferedForDownload() throws Exception {
        Image old = imageRepository.save(Image.builder().imageName("x.html").imageByte("<script>".getBytes())
                .account(accountRepository.getById(user.id)).build());

        user.perform(get("/api/images/download/{id}", old.getId())).andExpect(status().isOk())
                .andExpect(content().contentType("application/octet-stream"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", not(containsString("html"))));
    }

    @Test
    void reportsAreReturnedAndSavedUnderSafeNames() throws Exception {
        Account account = users.reload(user);
        user.perform(put("/api/accounts/{id}", user.id), Map.of("firstName", "Eve", "lastName", "../../x",
                "email", account.getEmail(), "city", "K")).andExpect(status().isOk());
        uploadImage("a.png", TestFiles.png(2, 2)).andExpect(status().isOk());
        long transferId = createTransfer(users.create(AccountRole.HR));

        for (String url : List.of("/api/accounts/profile/" + user.id, "/api/accounts/accounts-history/" + user.id,
                "/api/accounts/transfers-history/" + transferId)) {
            MockHttpServletResponse response = user.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse();
            XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(response.getContentAsByteArray()));
            assertFalse(document.getParagraphs().isEmpty());
            assertEquals(url.contains("/profile/") ? 1 : 0, document.getAllPictures().size());
            assertSafelySaved(response, "docx");
        }

        MockHttpServletResponse excel = admin.perform(get("/api/accounts/xlsx")).andExpect(status().isOk())
                .andReturn().getResponse();
        XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(excel.getContentAsByteArray()));
        assertEquals("FIRST NAME", workbook.getSheet("Accounts").getRow(1).getCell(2).getStringCellValue());
        assertSafelySaved(excel, "xlsx");
    }

    @Test
    void missingFilesGiveNotFound() throws Exception {
        for (String url : List.of("/api/images/download/999999", "/api/xml/download/999999", "/api/xml/json/999999",
                "/api/accounts/profile/999999", "/api/accounts/accounts-history/999999", "/api/accounts/transfers-history/999999")) {
            admin.perform(get(url)).andExpect(status().isNotFound());
        }
    }

    private long createTransfer(TestUser receiver) throws Exception {
        String body = user.perform(TestUsers.transferFrom(user),
                        Map.of("title", "T", "amount", 1, "currency", "PLN", "toAccountId", receiver.id))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new ObjectMapper().readTree(body).get("id").asLong();
    }

    private void assertSafelySaved(MockHttpServletResponse response, String extension) throws Exception {
        String name = savedName(response);
        assertTrue(name.matches("[a-z-]+_[0-9_-]+_[0-9a-f-]{36}\\." + extension), name);
        assertArrayEquals(response.getContentAsByteArray(), Files.readAllBytes(Paths.get(directory, name)));
    }

    private static String savedName(MockHttpServletResponse response) {
        return response.getHeader("Content-Disposition").replaceAll(".*filename=\"([^\"]+)\".*", "$1");
    }

    /** A valid small PNG whose header claims 50000 x 50000 pixels. */
    private static byte[] hugeDimensions() {
        byte[] png = TestFiles.png(1, 1);
        for (int offset : new int[]{16, 20}) {
            png[offset + 2] = (byte) 0xC3;
            png[offset + 3] = 0x50;
        }
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(png, 12, 17);
        for (int i = 0; i < 4; i++) {
            png[29 + i] = (byte) (crc.getValue() >> (24 - 8 * i));
        }
        return png;
    }

    private Image onlyImage() {
        // PostgreSQL reads large objects only inside a transaction.
        return transaction.execute(status -> imageRepository.findFirstByAccount_IdOrderByIdDesc(user.id).orElseThrow());
    }

    private Xml lastXml() {
        List<Xml> all = xmlRepository.findAll();
        return all.get(all.size() - 1);
    }

    private ResultActions uploadImage(String name, byte[] content) throws Exception {
        return user.perform(multipart("/api/images/upload/{id}", user.id)
                .file(new MockMultipartFile("image", name, "image/png", content)));
    }

    private ResultActions uploadXml(String name, String content) throws Exception {
        return admin.perform(multipart("/api/xml/upload")
                .file(new MockMultipartFile("xml", name, "text/xml", content.getBytes(StandardCharsets.UTF_8))));
    }
}
