package facebook.access;

import facebook.image.ImageRepository;
import facebook.reservation.ReservationRepository;
import facebook.transfer.TransferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Ownership rules used in @PreAuthorize as {@code @access}. Identity always comes from the JWT;
 * ids sent by the client are only compared with it.
 */
@Service("access")
@RequiredArgsConstructor
public class AccessService {

    private final TransferRepository transferRepository;
    private final ReservationRepository reservationRepository;
    private final ImageRepository imageRepository;

    public boolean isOwnAccount(Long accountId) {
        return currentAccount().getAccountId().equals(accountId);
    }

    public boolean isOwnLogin(String login) {
        return currentAccount().getUsername().equals(login);
    }

    public boolean isTransferParty(Long transferId) {
        return transferRepository.existsByIdAndParty(transferId, currentAccount().getAccountId());
    }

    public boolean isTransferSender(Long transferId) {
        return transferRepository.existsByIdAndFromAccount_Id(transferId, currentAccount().getAccountId());
    }

    public boolean isOwnReservation(Long reservationId) {
        return reservationRepository.existsByIdAndAccount_Id(reservationId, currentAccount().getAccountId());
    }

    public boolean isOwnImage(Long imageId) {
        return imageRepository.existsByIdAndAccount_Id(imageId, currentAccount().getAccountId());
    }

    public boolean isAdmin() {
        return currentAccount().getAuthorities().stream()
                .anyMatch(authority -> AccountPrincipal.ROLE_ADMIN.equals(authority.getAuthority()));
    }

    public AccountPrincipal currentAccount() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return (AccountPrincipal) authentication.getPrincipal();
    }
}
