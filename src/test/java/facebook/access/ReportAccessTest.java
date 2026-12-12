package facebook.access;

import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.excel.ExcelService;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import facebook.transfer.Transfer;
import facebook.transfer.TransferRepository;
import facebook.word.WordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Report services are mocked because the real ones write files to drive D. */
@H2IntegrationTest
class ReportAccessTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private TransferRepository transferRepository;
    @MockBean
    private WordService wordService;
    @MockBean
    private ExcelService excelService;

    private TestUser sender;
    private TestUser receiver;
    private TestUser stranger;
    private TestUser admin;
    private Long transferId;

    @BeforeEach
    void createData() throws Exception {
        sender = users.create(AccountRole.Technican);
        receiver = users.create(AccountRole.HR);
        stranger = users.create(AccountRole.HR);
        admin = users.create(AccountRole.Admin);
        transferId = transferRepository.save(Transfer.builder().title("t").amount(1L).currency("PLN")
                .fromAccount(accountRepository.getById(sender.id))
                .toAccount(accountRepository.getById(receiver.id)).build()).getId();
    }

    @Test
    void strangerGetsNoReports() throws Exception {
        stranger.perform(get("/api/accounts/transfers-history/{id}", transferId)).andExpect(status().isForbidden());
        stranger.perform(get("/api/accounts/accounts-history/{id}", sender.id)).andExpect(status().isForbidden());
        stranger.perform(get("/api/accounts/profile/{id}", sender.id)).andExpect(status().isForbidden());
        stranger.perform(get("/api/accounts/xlsx")).andExpect(status().isForbidden());
        verifyNoInteractions(wordService, excelService);
    }

    @Test
    void ownersAndAdminGetReports() throws Exception {
        for (TestUser allowed : new TestUser[]{sender, receiver, admin}) {
            allowed.perform(get("/api/accounts/transfers-history/{id}", transferId)).andExpect(status().isOk());
        }
        sender.perform(get("/api/accounts/accounts-history/{id}", sender.id)).andExpect(status().isOk());
        sender.perform(get("/api/accounts/profile/{id}", sender.id)).andExpect(status().isOk());
        admin.perform(get("/api/accounts/profile/{id}", sender.id)).andExpect(status().isOk());
        admin.perform(get("/api/accounts/xlsx")).andExpect(status().isOk());
        verify(excelService).downloadAccountsExcel();
    }
}
