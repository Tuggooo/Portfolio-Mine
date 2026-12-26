package name.abuchen.portfolio.datatransfer.card;

import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.deposit;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasAmount;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasNote;
import static org.hamcrest.CoreMatchers.hasItem;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.collection.IsEmptyCollection.empty;

import java.io.IOException;
import java.util.ArrayList;

import org.junit.Test;

import name.abuchen.portfolio.datatransfer.Extractor;
import name.abuchen.portfolio.datatransfer.TestExtractorHelper;
import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.CashflowCategory;
import name.abuchen.portfolio.model.Client;

@SuppressWarnings("nls")
public class CardCSVExtractorTest
{
    @Test
    public void testCardSampleBooksSpendAndTopUp() throws IOException
    {
        var client = new Client();
        var extractor = new CardCSVExtractor(client);
        var errors = new ArrayList<Exception>();

        var results = TestExtractorHelper.runExtractor(extractor, client, getClass(), "CardSample.csv", errors);

        assertThat(errors, empty());
        assertThat(results, hasItem(deposit(hasAmount("EUR", 100.00))));

        var expense = results.stream()
                        .filter(item -> item.getSubject() instanceof AccountTransaction transaction
                                        && transaction.getType() == AccountTransaction.Type.EXPENSE)
                        .findFirst().orElseThrow();
        var transaction = (AccountTransaction) expense.getSubject();
        assertThat(transaction.getCashflowCategory(), is(CashflowCategory.FUEL));
        assertThat(transaction.getAmount(), is(15_00L));
        assertThat(transaction.getNote(), is("card-tx-1 | Sample Station | Sample Station"));
    }

    @Test
    public void testFuelMerchantCategory()
    {
        assertThat(CardCSVExtractor.categoryOf("5541 - Service Stations"), is(CashflowCategory.FUEL));
        assertThat(CardCSVExtractor.categoryOf("5411 - Grocery Stores"), is(CashflowCategory.GROCERIES));
    }
}
