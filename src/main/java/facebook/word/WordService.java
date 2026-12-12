package facebook.word;

import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.balance.Money;
import facebook.files.FileKind;
import facebook.files.FileStorage;
import facebook.files.GeneratedFile;
import facebook.files.ImageType;
import facebook.image.Image;
import facebook.image.ImageRepository;
import facebook.transfer.Transfer;
import facebook.transfer.TransferRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.*;
import org.apache.xmlbeans.XmlException;
import org.apache.xmlbeans.XmlObject;
import org.apache.xmlbeans.XmlOptions;
import org.openxmlformats.schemas.drawingml.x2006.main.CTGraphicalObjectData;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.xml.namespace.QName;
import java.io.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

@AllArgsConstructor
@Service
@Slf4j
@Transactional
public class WordService {

    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;
    private final ImageRepository imageRepository;
    private final FileStorage fileStorage;

    public GeneratedFile createTransferConfirmationReport(Long transferId) {
        Transfer transfer = transferRepository.findById(transferId).orElseThrow(() -> notFound("Transfer"));
        Account fromAccount = transfer.getFromAccount();
        Account toAccount = transfer.getToAccount();
        XWPFDocument document = new XWPFDocument();
        makeHeader(document, "Transfer confirmation for transfer ID: " + transfer.getId());
        makeText(document, "");
        makeText(document, "Sender: " + fromAccount.getFirstName() + " " + fromAccount.getLastName());
        makeText(document, "Receiver: " + toAccount.getFirstName() + " " + toAccount.getLastName());
        makeText(document, "Amount: " + Money.toMajor(transfer.getAmount(), transfer.getCurrency()) + " " + transfer.getCurrency());
        dateStamp(document, transfer);
        timeStamp(document, transfer);
        return save(FileKind.TRANSFER_CONFIRMATION, document);
    }

    public GeneratedFile createAllTransfersReport(Long accountId) {
        Account account = accountRepository.findById(accountId).orElseThrow(() -> notFound("Account"));
        XWPFDocument document = new XWPFDocument();
        makeHeader(document, "History of all transfers of user: " + account.getFirstName() + " " + account.getLastName());
        for (Transfer transfer : account.getTransferList()) {
            createOneTransferBody(document, transfer);
        }
        return save(FileKind.TRANSFER_HISTORY, document);
    }

    private void createOneTransferBody(XWPFDocument document,Transfer transfer){
            String transferId =  "Transfer ID: " + transfer.getId();
            String amountCurrency = "Amount: " + Money.toMajor(transfer.getAmount(), transfer.getCurrency()) + " " + transfer.getCurrency();
            makeText(document, transferId);
            makeText(document, amountCurrency);
            timeStamp(document,transfer);
            dateStamp(document,transfer);
            XWPFParagraph paragraph = document.createParagraph();
            paragraph.setBorderBottom(Borders.SINGLE);
    }

    private void makeHeader(XWPFDocument document, String header){
        XWPFParagraph paragraphTitle = document.createParagraph();
        paragraphTitle.setAlignment(ParagraphAlignment.LEFT);
        paragraphTitle.setBorderBottom(Borders.CELTIC_KNOTWORK);
        XWPFRun paragraphTitleRun = paragraphTitle.createRun();
        paragraphTitleRun.setText(header);
        paragraphTitleRun.setBold(true);
        paragraphTitleRun.setFontFamily("Arial");
        paragraphTitleRun.setFontSize(16);
    }

    private void makeText(XWPFDocument document, String text) {
        XWPFParagraph paragraphText = document.createParagraph();
        paragraphText.setAlignment(ParagraphAlignment.LEFT);
        XWPFRun paragraphTextRun = paragraphText.createRun();
        paragraphTextRun.setText(text+ "\r\n"+System.lineSeparator()+"\r\n");
    }

    private void dateStamp(XWPFDocument document , Transfer transfer){
        XWPFParagraph paragraphText = document.createParagraph();
        paragraphText.setAlignment(ParagraphAlignment.LEFT);
        XWPFRun paragraphTextRun = paragraphText.createRun();
        LocalDate localDate = transfer.getLocalDate();
        DateTimeFormatter formatterDate = DateTimeFormatter.ofPattern("dd MMMM yyyy");
        String stringDate =localDate.format(formatterDate);
        paragraphTextRun.setText("Date: "+ stringDate);
    }

    private void timeStamp(XWPFDocument document, Transfer transfer){
        XWPFParagraph paragraphText = document.createParagraph();
        paragraphText.setAlignment(ParagraphAlignment.LEFT);
        XWPFRun paragraphTextRun = paragraphText.createRun();
        LocalTime localTime = transfer.getLocalTime();
        DateTimeFormatter formatterLocalTime = DateTimeFormatter.ofPattern("HH-mm-ss");
        String stringTime = localTime.format(formatterLocalTime);
        paragraphTextRun.setText("Time: "+ stringTime);
    }

    public GeneratedFile createProfileByAccountId(Long accountId) {
        Account account = accountRepository.findById(accountId).orElseThrow(() -> notFound("Account"));
        XWPFDocument document = new XWPFDocument();
        makeHeader(document, "Profile of: " + account.getFirstName() + " " + account.getLastName());
        makeText(document, "");
        makeText(document, "Email: " + account.getEmail());
        attachPhoto(document, account);
        return save(FileKind.PROFILE, document);
    }

    /** The profile is still created when the stored photo cannot be used. */
    private void attachPhoto(XWPFDocument document, Account account) {
        byte[] content = imageRepository.findFirstByAccount_IdOrderByIdDesc(account.getId())
                .map(Image::getImageByte).orElse(null);
        ImageType type = ImageType.detect(content);
        if (type == null) {
            return;
        }
        try {
            XWPFRun run = document.createParagraph().createRun();
            XWPFPicture picture = run.addPicture(new ByteArrayInputStream(content),
                    type.getWordPictureType(), "photo", Units.toEMU(450), Units.toEMU(400));
            fillPictureElement(run, picture);
        } catch (InvalidFormatException | IOException | XmlException e) {
            log.warn("Photo of account {} was not added to the profile.", account.getId(), e);
        }
    }

    /** POI 3.9 fills in only a copy of the picture element and writes an empty one, so Word shows no photo. */
    private static void fillPictureElement(XWPFRun run, XWPFPicture picture) throws XmlException {
        CTGraphicalObjectData data = run.getCTR().getDrawingArray(0).getInlineArray(0).getGraphic().getGraphicData();
        String uri = data.getUri();
        XmlOptions options = new XmlOptions().setSaveSyntheticDocumentElement(new QName(uri, "pic"));
        data.set(XmlObject.Factory.parse(picture.getCTPicture().xmlText(options)));
        data.setUri(uri);
    }

    private GeneratedFile save(FileKind kind, XWPFDocument document) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            document.write(output);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        log.info("Word report {} was created.", kind);
        return fileStorage.save(kind, output.toByteArray());
    }

    private static ResponseStatusException notFound(String what) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, what + " was not found.");
    }
}
