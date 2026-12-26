package name.abuchen.portfolio.datatransfer.cryptocom;

import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.deposit;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasAmount;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasFees;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasNote;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.interestCharge;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.purchase;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.sale;
import static name.abuchen.portfolio.datatransfer.ExtractorTestUtilities.countBuySell;
import static org.hamcrest.CoreMatchers.hasItem;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.collection.IsEmptyCollection.empty;

import java.io.IOException;
import java.util.ArrayList;

import org.junit.Test;

import name.abuchen.portfolio.datatransfer.Extractor;
import name.abuchen.portfolio.datatransfer.TestExtractorHelper;
import name.abuchen.portfolio.model.Client;

@SuppressWarnings("nls")
public class CryptoComCSVExtractorTest
{
    @Test
    public void testTradeSample() throws IOException
    {
        var client = new Client();
        var extractor = new CryptoComCSVExtractor(client);
        var errors = new ArrayList<Exception>();

        var results = TestExtractorHelper.runExtractor(extractor, client, getClass(), "CryptoComTradeSample.csv", errors);

        assertThat(errors, empty());
        assertThat(countBuySell(results), is(2L));
        assertThat(results, hasItem(purchase(hasNote("trade-btc-1"), hasAmount("USD", 20010.00), hasFees("USD", 10.00))));
        assertThat(results, hasItem(sale(hasNote("trade-eth-perp-1"), hasAmount("USD", 3999.00), hasFees("USD", 1.00))));
    }

    @Test
    public void testJournalSample() throws IOException
    {
        var client = new Client();
        var extractor = new CryptoComCSVExtractor(client);
        var errors = new ArrayList<Exception>();

        var results = TestExtractorHelper.runExtractor(extractor, client, getClass(), "CryptoComJournalSample.csv",
                        errors);

        assertThat(errors, empty());
        assertThat(results, hasItem(deposit(hasNote("journal-deposit-1"), hasAmount("USD", 1000.00))));
        assertThat(results, hasItem(interestCharge(hasNote("journal-funding-1"), hasAmount("USD", 2.50))));
        assertThat(results.stream().filter(Extractor.Item::isFailure).count(), is(1L));
    }
}
