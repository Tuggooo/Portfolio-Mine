package name.abuchen.portfolio.snapshot.filter;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.collection.IsEmptyCollection.empty;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.Before;
import org.junit.Test;

import name.abuchen.portfolio.junit.AccountBuilder;
import name.abuchen.portfolio.junit.PortfolioBuilder;
import name.abuchen.portfolio.junit.SecurityBuilder;
import name.abuchen.portfolio.junit.TestCurrencyConverter;
import name.abuchen.portfolio.model.Account;
import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.Security;
import name.abuchen.portfolio.money.CurrencyUnit;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.PerformanceIndex;
import name.abuchen.portfolio.util.Interval;

@SuppressWarnings("nls")
public class ClientSecurityFilterTest
{
    private Client client;
    private Security securityUSD;
    private Security securityEUR;
    private Account accountEUR;
    private Account accountUSD;

    @Before
    public void setupClient()
    {
        client = new Client();

        securityUSD = new SecurityBuilder() //
                        .addPrice("2016-06-01", Values.Quote.factorize(100)) //
                        .addTo(client);
        securityEUR = new SecurityBuilder(CurrencyUnit.USD) //
                        .addPrice("2016-06-01", Values.Quote.factorize(100)) //
                        .addTo(client);

        accountEUR = new AccountBuilder(CurrencyUnit.EUR) //
                        .dividend("2017-01-01", Values.Amount.factorize(20), securityEUR) //
                        .addTo(client);

        accountUSD = new AccountBuilder(CurrencyUnit.USD) //
                        .dividend("2017-01-01", Values.Amount.factorize(20), securityUSD) //
                        .addTo(client);

        new PortfolioBuilder(accountEUR) //
                        .inbound_delivery(securityEUR, "2016-06-01", Values.Share.factorize(20),
                                        Values.Amount.factorize(2000)) //
                        .inbound_delivery(securityUSD, "2016-06-01", Values.Share.factorize(20),
                                        Values.Amount.factorize(2000)) //
                        .addTo(client);
    }

    @Test
    public void testThatForexTransactionsAreAddedToTheCorrectAccount()
    {
        Client filtered = new ClientSecurityFilter(securityUSD).filter(client);

        assertThat(filtered.getAccounts(), hasSize(2));
        assertThat(filtered.getPortfolios(), hasSize(1));

        // no transactions in EUR account (but exists b/c it is reference
        // account for the portfolio)
        assertThat(filtered.getAccounts().stream() //
                        .filter(a -> accountEUR.getName().equals(a.getName())).findAny()
                        .orElseThrow(IllegalArgumentException::new).getTransactions(), empty());

        // only one transaction on portfolio
        assertThat(filtered.getPortfolios().get(0).getTransactions(), hasSize(1));

    }

    @Test
    public void testThatDividendsAreOnlyAddedToTheReferenceAccount()
    {
        Client filtered = new ClientSecurityFilter(securityEUR).filter(client);

        assertThat(filtered.getAccounts(), hasSize(1));
        assertThat(filtered.getPortfolios(), hasSize(1));

        // check that USD account is not included
        assertThat(filtered.getAccounts().stream().filter(a -> accountUSD.getName().equals(a.getName()))
                        .collect(Collectors.toList()), empty());
    }

    @Test
    public void testThatAllSecuritiesHaveIdendicalPerformanceToClient()
    {
        Client filtered = new ClientSecurityFilter(securityEUR, securityUSD).filter(client);

        assertThat(filtered.getAccounts(), hasSize(2));
        assertThat(filtered.getPortfolios(), hasSize(1));

        List<Exception> warnings = new ArrayList<>();
        TestCurrencyConverter converter = new TestCurrencyConverter();
        Interval interval = Interval.of(LocalDate.parse("2015-12-31"), LocalDate.parse("2017-01-31"));

        PerformanceIndex all = PerformanceIndex.forClient(client, converter, interval, warnings);
        assertThat(warnings, empty());

        PerformanceIndex filteredAll = PerformanceIndex.forClient(filtered, converter, interval, warnings);
        assertThat(warnings, empty());

        assertThat(all.getFinalAccumulatedPercentage(), is(filteredAll.getFinalAccumulatedPercentage()));
        assertThat(all.getDeltaPercentage(), is(filteredAll.getDeltaPercentage()));
    }

    @Test
    public void testInterestLinkedToSecurityIsKeptForPerformance()
    {
        var interest = new AccountTransaction();
        interest.setType(AccountTransaction.Type.INTEREST);
        interest.setDateTime(LocalDate.parse("2017-01-15").atStartOfDay());
        interest.setCurrencyCode(CurrencyUnit.EUR);
        interest.setSecurity(securityEUR);
        interest.setMonetaryAmount(Money.of(CurrencyUnit.EUR, Values.Amount.factorize(5)));
        accountEUR.addTransaction(interest);

        Client filtered = new ClientSecurityFilter(securityEUR).filter(client);

        var types = filtered.getAccounts().get(0).getTransactions().stream().map(AccountTransaction::getType).toList();
        assertThat(types.contains(AccountTransaction.Type.INTEREST), is(true));

        List<Exception> warnings = new ArrayList<>();
        TestCurrencyConverter converter = new TestCurrencyConverter();
        Interval interval = Interval.of(LocalDate.parse("2015-12-31"), LocalDate.parse("2017-01-31"));

        PerformanceIndex.forInvestment(client, converter, securityEUR, interval, warnings);
        assertThat(warnings, empty());
    }

    @Test
    public void testInterestChargeLinkedToSecurityIsKeptForPerformance()
    {
        var charge = new AccountTransaction();
        charge.setType(AccountTransaction.Type.INTEREST_CHARGE);
        charge.setDateTime(LocalDate.parse("2017-01-16").atStartOfDay());
        charge.setCurrencyCode(CurrencyUnit.EUR);
        charge.setSecurity(securityEUR);
        charge.setMonetaryAmount(Money.of(CurrencyUnit.EUR, Values.Amount.factorize(2)));
        accountEUR.addTransaction(charge);

        Client filtered = new ClientSecurityFilter(securityEUR).filter(client);

        var types = filtered.getAccounts().get(0).getTransactions().stream().map(AccountTransaction::getType).toList();
        assertThat(types.contains(AccountTransaction.Type.INTEREST_CHARGE), is(true));

        List<Exception> warnings = new ArrayList<>();
        TestCurrencyConverter converter = new TestCurrencyConverter();
        Interval interval = Interval.of(LocalDate.parse("2015-12-31"), LocalDate.parse("2017-01-31"));

        PerformanceIndex.forInvestment(client, converter, securityEUR, interval, warnings);
        assertThat(warnings, empty());
    }
}
