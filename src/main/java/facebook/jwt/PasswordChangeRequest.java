package facebook.jwt;

import lombok.Data;
import lombok.ToString;

@Data
public class PasswordChangeRequest {

    @ToString.Exclude
    private String currentPassword;
    @ToString.Exclude
    private String newPassword;
}
