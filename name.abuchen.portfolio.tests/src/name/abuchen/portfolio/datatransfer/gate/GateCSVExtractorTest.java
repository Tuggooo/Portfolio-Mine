package name.abuchen.portfolio.datatransfer.gate;

import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.deposit;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasAmount;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasFees;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.hasNote;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.interestCharge;
import static name.abuchen.portfolio.datatransfer.ExtractorMatchers.purchase;
import static name.abuchen.portfolio.datatransfer.ExtractorTestUtilities.countBuySell;
import static org.hamcrest.CoreMatchers.hasItem;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.collection.IsEmptyCollection.empty;

import java.io.IOException;
import java.util.ArrayList;

import org.junit.Test;

import name.abuchen.portfolio.datatransfer.TestExtractorHelper;
import name.abuchen.portfolio.model.Client;

@SuppressWarnings("nls")
public class GateCSVExtractorTest
{
    @Test
    public void testFuturesTrade() throws IOException
    {
        var client = new Client();
        var extractor = new GateCSVExtractor(client);
        var errors = new ArrayList<Exception>();

        var results = TestExtractorHelper.runExtractor(extractor, client, getClass(), "GateFuturesSample.csv", errors);

        assertThat(errors, empty());
        assertThat(countBuySell(results), is(1L));
        assertThat(results, hasItem(purchase(hasNote("gate-trade-1"), hasAmount("USD", 36.10), hasFees("USD", 0.10))));
    }

    @Test
    public void testCashSample() throws IOException
    {
        var client = new Client();
        var extractor = new GateCSVExtractor(client);
        var errors = new ArrayList<Exception>();

        var results = TestExtractorHelper.runExtractor(extractor, client, getClass(), "GateCashSample.csv", errors);

        assertThat(errors, empty());
        assertThat(results, hasItem(deposit(hasAmount("USD", 50.00))));
        assertThat(results, hasItem(interestCharge(hasAmount("USD", 1.25))));
    }
}
