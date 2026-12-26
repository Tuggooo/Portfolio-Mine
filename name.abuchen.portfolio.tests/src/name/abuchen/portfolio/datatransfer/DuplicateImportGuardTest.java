package name.abuchen.portfolio.datatransfer;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.Test;

import name.abuchen.portfolio.model.Account;
import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.Client;

@SuppressWarnings("nls")
public class DuplicateImportGuardTest
{
    @Test
    public void testAlreadyImportedNoteIsMarked()
    {
        var client = new Client();
        var account = new Account("Cash");
        account.setCurrencyCode("EUR");
        client.addAccount(account);

        var existing = new AccountTransaction();
        existing.setType(AccountTransaction.Type.DEPOSIT);
        existing.setDateTime(LocalDateTime.parse("2026-01-10T09:00:00"));
        existing.setCurrencyCode("EUR");
        existing.setAmount(100_00);
        existing.setNote("card-tx-1 | Sample Station | Sample Station");
        account.addTransaction(existing);

        var incoming = new AccountTransaction();
        incoming.setType(AccountTransaction.Type.DEPOSIT);
        incoming.setDateTime(LocalDateTime.parse("2026-01-10T09:00:00"));
        incoming.setCurrencyCode("EUR");
        incoming.setAmount(100_00);
        incoming.setNote("card-tx-1");

        var item = new Extractor.TransactionItem(incoming);
        DuplicateImportGuard.markAlreadyImported(client, List.of(item));

        assertThat(item.isFailure(), is(true));
    }
}
