package name.abuchen.portfolio.model;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

import java.time.LocalDate;

import org.junit.Test;

import name.abuchen.portfolio.datatransfer.QuoteSetup;
import name.abuchen.portfolio.junit.PortfolioBuilder;
import name.abuchen.portfolio.junit.SecurityBuilder;
import name.abuchen.portfolio.junit.TestCurrencyConverter;
import name.abuchen.portfolio.money.CurrencyUnit;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.online.impl.YahooFinanceQuoteFeed;
import name.abuchen.portfolio.snapshot.ClientSnapshot;
import name.abuchen.portfolio.snapshot.FundingReport;
import name.abuchen.portfolio.snapshot.NetWorthCollector;
import name.abuchen.portfolio.snapshot.PerformanceOverviewCollector;
import name.abuchen.portfolio.snapshot.ReconciliationReport;

@SuppressWarnings("nls")
public class TrackerFeaturesTest
{
    @Test
    public void testClosePositionClearsShares()
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buy(security, "2026-01-10", 2_00000000L, 100_00);

        ClosePosition.close(client, client.getPortfolios().get(0), security, LocalDate.parse("2026-02-01"));

        assertThat(ClosePosition.sharesHeld(client.getPortfolios().get(0), security), is(0L));
    }

    @Test
    public void testBudgetAndRecurringDeposit()
    {
        var client = new Client();
        var account = new Account("Cash");
        account.setCurrencyCode("EUR");
        client.addAccount(account);

        MonthlyBudget.set(client, CashflowCategory.GROCERIES, 200_00);
        assertThat(MonthlyBudget.get(client, CashflowCategory.GROCERIES), is(200_00L));

        RecurringCash.add(client, RecurringCash.Kind.DEPOSIT, account, 50_00, 1, LocalDate.parse("2026-01-01"),
                        "Salary top-up");
        var booked = RecurringCash.bookDue(client, LocalDate.parse("2026-03-15"));
        assertThat(booked, is(3));
        assertThat(RecurringCash.bookDue(client, LocalDate.parse("2026-03-15")), is(0));
    }

    @Test
    public void testQuoteSetupNetWorthFundingAndReconciliation()
    {
        var client = new Client();
        client.setBaseCurrency("EUR");
        var account = new Account("Cash");
        account.setCurrencyCode("EUR");
        client.addAccount(account);

        var deposit = new AccountTransaction();
        deposit.setType(AccountTransaction.Type.DEPOSIT);
        deposit.setDateTime(LocalDate.parse("2026-01-02").atStartOfDay());
        deposit.setCurrencyCode("EUR");
        deposit.setAmount(1_000_00);
        account.addTransaction(deposit);

        var interest = new AccountTransaction();
        interest.setType(AccountTransaction.Type.INTEREST);
        interest.setDateTime(LocalDate.parse("2026-01-03").atStartOfDay());
        interest.setCurrencyCode("EUR");
        interest.setAmount(5_00);
        account.addTransaction(interest);

        var security = new Security("Sample", "EUR");
        security.setTickerSymbol("SMPL");
        client.addSecurity(security);
        QuoteSetup.assign(security);
        assertThat(security.getFeed(), is(YahooFinanceQuoteFeed.ID));

        var converter = new TestCurrencyConverter();
        var worth = NetWorthCollector.collect(client, converter, LocalDate.parse("2026-01-31"));
        assertThat(worth.cash(), is(Money.of(CurrencyUnit.EUR, 1_005_00)));

        var funding = FundingReport.collect(client, converter);
        assertThat(funding.received(), is(Money.of(CurrencyUnit.EUR, 5_00)));

        var issues = ReconciliationReport.collect(client, converter, LocalDate.parse("2026-01-31"));
        assertThat(issues.stream().noneMatch(issue -> issue.kind() == ReconciliationReport.Kind.NEGATIVE_CASH), is(true));
        assertThat(issues.stream().noneMatch(issue -> issue.kind() == ReconciliationReport.Kind.MISSING_QUOTE), is(true));
    }

    @Test
    public void testPerformanceOverviewCollectsCashAndHoldings()
    {
        var client = new Client();
        client.setBaseCurrency("EUR");
        var account = new Account("Everyday Cash");
        account.setCurrencyCode("EUR");
        client.addAccount(account);

        var deposit = new AccountTransaction();
        deposit.setType(AccountTransaction.Type.DEPOSIT);
        deposit.setDateTime(LocalDate.parse("2026-01-02").atStartOfDay());
        deposit.setCurrencyCode("EUR");
        deposit.setAmount(1_000_00);
        account.addTransaction(deposit);

        var overview = PerformanceOverviewCollector.collect(client, new TestCurrencyConverter(),
                        LocalDate.parse("2026-01-31"));
        assertThat(overview.total(), is(Money.of(CurrencyUnit.EUR, 1_000_00)));
        assertThat(overview.cashLabel(), is("Everyday Cash"));
        assertThat(overview.holdings().size(), is(1));
        assertThat(overview.holdings().get(0).share(), is(1d));
        assertThat(overview.chart().isEmpty(), is(false));
        assertThat(overview.chart().get(overview.chart().size() - 1).date(), is(LocalDate.parse("2026-01-31")));
        assertThat(overview.chart().get(overview.chart().size() - 1).value(), is(Money.of(CurrencyUnit.EUR, 1_000_00)));
    }

    @Test
    public void testPerformanceOverviewChartMatchesSnapshots()
    {
        var client = new Client();
        client.setBaseCurrency("EUR");
        var account = new Account("Cash");
        account.setCurrencyCode("EUR");
        client.addAccount(account);

        var deposit = new AccountTransaction();
        deposit.setType(AccountTransaction.Type.DEPOSIT);
        deposit.setDateTime(LocalDate.parse("2025-11-15").atStartOfDay());
        deposit.setCurrencyCode("EUR");
        deposit.setAmount(1_000_00);
        account.addTransaction(deposit);

        var later = new AccountTransaction();
        later.setType(AccountTransaction.Type.DEPOSIT);
        later.setDateTime(LocalDate.parse("2026-01-10").atStartOfDay());
        later.setCurrencyCode("EUR");
        later.setAmount(250_00);
        account.addTransaction(later);

        var converter = new TestCurrencyConverter();
        var date = LocalDate.parse("2026-01-20");
        var overview = PerformanceOverviewCollector.collect(client, converter, date);

        assertThat(overview.total(), is(ClientSnapshot.create(client, converter, date).getMonetaryAssets()));
        assertThat(overview.monthChange(), is((1_250_00d - 1_000_00d) / 1_000_00d));

        for (var point : overview.chart())
        {
            assertThat(point.value(), is(ClientSnapshot.create(client, converter, point.date()).getMonetaryAssets()));
        }
    }
}
