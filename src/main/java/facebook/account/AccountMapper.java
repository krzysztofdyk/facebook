package facebook.account;

import facebook.balance.Money;
import facebook.image.ImageDtoResponse;
import facebook.image.ImageRepository;
import facebook.transfer.Transfer;
import lombok.Data;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Data
@Component
public class AccountMapper {

    private final ImageRepository imageRepository;

    public List<AccountDto> mapToAccountDtoList(List<Account> accounts){
        return accounts.stream().map(this::mapToAccountDto).collect(Collectors.toList());
    }

    public AccountDto mapToAccountDto(Account account){
        return AccountDto.builder()
                .firstName(account.getFirstName())
                .lastName(account.getLastName())
                .email(account.getEmail())
                .city(account.getCity())
                .build();
    }

    public List<AccountDtoResponse> mapToAccountDtoResponseList(List<Account> accounts){
        Map<Long, Long> imageIds = imageRepository.findAllWithoutContent().stream()
                .collect(Collectors.toMap(ImageDtoResponse::getAccountId, ImageDtoResponse::getId, Math::max));
        return accounts.stream()
                .map(account -> mapToAccountDtoResponse(account, imageIds.get(account.getId())))
                .collect(Collectors.toList());
    }

    public AccountDtoResponse mapToAccountDtoResponse(Account account){
        return mapToAccountDtoResponse(account, imageRepository.findIdByAccount(account.getId()));
    }

    private AccountDtoResponse mapToAccountDtoResponse(Account account, Long imageId) {
        // Null for an account that was just created.
        List<Transfer> transferList = account.getTransferList() == null ? List.of() : account.getTransferList();
        List<Long> idList = transferList.stream().map(Transfer::getId).collect(Collectors.toList());
        return AccountDtoResponse.builder()
                .id(account.getId())
                .login(account.getLogin())
                .imageId(imageId)
                .keyStatus(account.getKeyStatus())
                .firstName(account.getFirstName())
                .lastName(account.getLastName())
                .email(account.getEmail())
                .city(account.getCity())
                .accountStatus(account.getAccountStatus())
                .accountRole(account.getAccountRole())
                .available(account.getAvailable())
                .balance(Money.toMajor(account.getBalance(), account.getCurrency()))
                .currency(account.getCurrency())
                .transferIdList(idList)
                .build();
    }

}
