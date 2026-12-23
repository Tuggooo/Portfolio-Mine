package name.abuchen.portfolio.snapshot.trades;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

import java.io.IOException;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.junit.Test;

import name.abuchen.portfolio.junit.PortfolioBuilder;
import name.abuchen.portfolio.junit.SecurityBuilder;
import name.abuchen.portfolio.junit.TestCurrencyConverter;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.ClientFactory;
import name.abuchen.portfolio.model.Leverage;
import name.abuchen.portfolio.model.PortfolioTransaction;
import name.abuchen.portfolio.money.CurrencyUnit;
import name.abuchen.portfolio.money.Money;

@SuppressWarnings("nls")
public class TradeLeverageTest
{
    @Test
    public void testTenTimesTradeShowsMarginExposureAndReturnOnMargin() throws TradeCollectorException
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buyPrice(security, "2026-01-10", 10.0, 100.0).sellPrice(security, "2026-03-15", 10.0, 102.0);

        var buy = client.getPortfolios().get(0).getTransactions().stream()
                        .filter(tx -> tx.getType() == PortfolioTransaction.Type.BUY).findFirst().orElseThrow();
        buy.setLeverageHundredths(1_000);
        buy.setMargin(100_00);

        var trade = new TradeCollector(client, new TestCurrencyConverter()).collect(security).get(0);

        assertThat(trade.isLeveraged(), is(true));
        assertThat(trade.getLeverageHundredths(), is(1_000));
        assertThat(trade.getMargin(), is(Money.of(CurrencyUnit.EUR, 100_00)));
        assertThat(trade.getExposure(), is(Money.of(CurrencyUnit.EUR, 1_000_00)));
        assertThat(trade.getProfitLoss(), is(Money.of(CurrencyUnit.EUR, 20_00)));
        assertThat(trade.getReturnOnMargin(), is(0.20));
        assertThat(Leverage.format(trade.getLeverageHundredths()), is("10x"));
    }

    @Test
    public void testPortfolioDefaultLeverageDerivesMarginFromEntryValue() throws TradeCollectorException
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        client.getPortfolios().get(0).setDefaultLeverageHundredths(1_000);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buyPrice(security, "2026-02-02", 5.0, 100.0).sellPrice(security, "2026-04-20", 5.0, 90.0);

        var trade = new TradeCollector(client, new TestCurrencyConverter()).collect(security).get(0);

        assertThat(trade.isLeveraged(), is(true));
        assertThat(trade.getMargin(), is(Money.of(CurrencyUnit.EUR, 50_00)));
        assertThat(trade.getExposure(), is(Money.of(CurrencyUnit.EUR, 500_00)));
        assertThat(trade.getProfitLoss(), is(Money.of(CurrencyUnit.EUR, -50_00)));
        assertThat(trade.getReturnOnMargin(), is(-1.0));
    }

    @Test
    public void testUnleveragedTradeHasNoMarginColumns() throws TradeCollectorException
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buyPrice(security, "2026-01-10", 5.0, 100.0).sellPrice(security, "2026-03-15", 5.0, 180.0);

        var trade = new TradeCollector(client, new TestCurrencyConverter()).collect(security).get(0);

        assertThat(trade.isLeveraged(), is(false));
        assertThat(trade.getMargin(), is((Money) null));
        assertThat(trade.getReturnOnMargin(), is((Double) null));
    }

    @Test
    public void testLeverageSurvivesXmlSaveAndLoad() throws IOException, TradeCollectorException
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        client.getPortfolios().get(0).setName("T212 Leveraged CFD");
        client.getPortfolios().get(0).setDefaultLeverageHundredths(1_000);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buyPrice(security, "2026-01-10", 10.0, 100.0).sellPrice(security, "2026-03-15", 10.0, 102.0);
        var buy = client.getPortfolios().get(0).getTransactions().stream()
                        .filter(tx -> tx.getType() == PortfolioTransaction.Type.BUY)
                        .findFirst().orElseThrow();
        buy.setLeverageHundredths(500);
        buy.setMargin(200_00);

        var file = java.io.File.createTempFile("leverage", ".xml");
        file.deleteOnExit();
        ClientFactory.save(client, file);

        var reloaded = ClientFactory.load(file, null, new NullProgressMonitor());
        var trade = new TradeCollector(reloaded, new TestCurrencyConverter()).collect(reloaded.getSecurities().get(0))
                        .get(0);

        assertThat(reloaded.getPortfolios().get(0).getDefaultLeverageHundredths(), is(1_000));
        assertThat(trade.getLeverageHundredths(), is(500));
        assertThat(trade.getMargin(), is(Money.of(CurrencyUnit.EUR, 200_00)));
        assertThat(trade.getReturnOnMargin(), is(0.10));
    }
}
