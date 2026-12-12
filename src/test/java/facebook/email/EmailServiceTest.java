package facebook.email;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import javax.mail.Message;
import javax.mail.PasswordAuthentication;
import javax.mail.Transport;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Transport is mocked, so nothing is sent. */
class EmailServiceTest {

    @Test
    void sendsThroughGmailWithConfiguredCredentials() throws Exception {
        EmailService service = new EmailService("sender@example.com", "app-password");
        AtomicReference<Message> sent = new AtomicReference<>();

        try (MockedStatic<Transport> transport = Mockito.mockStatic(Transport.class)) {
            transport.when(() -> Transport.send(Mockito.any(Message.class)))
                    .thenAnswer(call -> {
                        sent.set(call.getArgument(0));
                        return null;
                    });
            service.sendEmail("receiver@example.com", "Title", "Body");
        }

        Message message = sent.get();
        assertEquals("sender@example.com", message.getFrom()[0].toString());
        assertEquals("receiver@example.com", message.getAllRecipients()[0].toString());
        assertEquals("Title", message.getSubject());
        assertEquals("Body", message.getContent());
        assertEquals("smtp.gmail.com", message.getSession().getProperty("mail.smtp.host"));
        assertEquals("587", message.getSession().getProperty("mail.smtp.port"));
        assertEquals("true", message.getSession().getProperty("mail.smtp.starttls.enable"));

        PasswordAuthentication credentials = message.getSession()
                .requestPasswordAuthentication((InetAddress) null, 587, "smtp", null, null);
        assertEquals("sender@example.com", credentials.getUserName());
        assertEquals("app-password", credentials.getPassword());
    }
}
