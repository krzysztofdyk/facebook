package facebook.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.mail.*;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.util.Properties;

@Slf4j // Logs
@Service
public class EmailService {

    private final String sender;
    private final String senderPassword;

    public EmailService(@Value("${spring.mail.username}") String sender,
                        @Value("${spring.mail.password}") String senderPassword) {
        this.sender = sender;
        this.senderPassword = senderPassword;
    }

    public void sendEmail(String receiver, String title, String body) throws Exception {
        log.info("EMAIL SENDING: start.");
        Properties properties = new Properties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.starttls.enable", "true");
        properties.put("mail.smtp.host", "smtp.gmail.com");
        properties.put("mail.smtp.port", "587");
        properties.put("mail.smtp.ssl.trust", "*");
        properties.setProperty("mail.smtp.ssl.protocols", "TLSv1.2");

        Authenticator authenticator = new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(sender, senderPassword);
            }};

        Session session = Session.getInstance(properties,authenticator);

        EmailBody emailBody = new EmailBody();
        emailBody.setSession(session);
        emailBody.setSender(sender);
        emailBody.setReceiver(receiver);
        emailBody.setTitle(title);
        emailBody.setBody(body);

        Message message = prepareMessage(emailBody);
        log.info("EMAIL SENDING: processing.");
        if (message!=null) {
            Transport.send(message);
            log.info("EMAIL SENDING: done.");
        } else{
            log.info("EMAIL SENDING: error while transporting email. ");
        }
    }

    private Message prepareMessage(EmailBody emailBody) {
        try {
            Message message = new MimeMessage(emailBody.getSession());
            message.setFrom(new InternetAddress(emailBody.getSender()));
            message.addRecipient(Message.RecipientType.TO, new InternetAddress(emailBody.getReceiver()));
            message.setSubject(emailBody.getTitle());
            message.setText(emailBody.getBody());
            return message;
        } catch (Exception ex) {
            log.info("EMAIL SENDING: error while 'prepareMessage'. ");
        }
        return null;
    }
}






