package name.abuchen.portfolio.snapshot;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.Month;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.junit.Test;

import name.abuchen.portfolio.junit.PortfolioBuilder;
import name.abuchen.portfolio.junit.SecurityBuilder;
import name.abuchen.portfolio.junit.TestCurrencyConverter;
import name.abuchen.portfolio.model.Account;
import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.CashflowCategory;
import name.abuchen.portfolio.model.CashflowRole;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.ClientFactory;
import name.abuchen.portfolio.money.CurrencyUnit;
import name.abuchen.portfolio.money.Money;

@SuppressWarnings("nls")
public class CashflowCollectorTest
{
    @Test
    public void testCategoryTotalsIncludeExpensesIncomeAndRent()
    {
        var client = sampleClient();
        var snapshot = CashflowCollector.collect(client, new TestCurrencyConverter());

        assertThat(snapshot.totalExpenses(), is(Money.of(CurrencyUnit.EUR, 230_00)));
        assertThat(snapshot.totalIncome(), is(Money.of(CurrencyUnit.EUR, 2_690_00)));
        assertThat(snapshot.net(), is(Money.of(CurrencyUnit.EUR, 2_460_00)));

        assertThat(totalFor(snapshot.expenses(), CashflowCategory.GROCERIES), is(Money.of(CurrencyUnit.EUR, 130_00)));
        assertThat(totalFor(snapshot.expenses(), CashflowCategory.FUEL), is(Money.of(CurrencyUnit.EUR, 60_00)));
        assertThat(totalFor(snapshot.expenses(), CashflowCategory.GYM), is(Money.of(CurrencyUnit.EUR, 40_00)));
        assertThat(totalFor(snapshot.income(), CashflowCategory.SALARY), is(Money.of(CurrencyUnit.EUR, 2_000_00)));
        assertThat(totalFor(snapshot.income(), CashflowCategory.RENT_RECEIVED), is(Money.of(CurrencyUnit.EUR, 150_00)));
        assertThat(totalFor(snapshot.income(), CashflowCategory.DIVIDENDS), is(Money.of(CurrencyUnit.EUR, 40_00)));
        assertThat(totalFor(snapshot.income(), CashflowCategory.DEPOSITS), is(Money.of(CurrencyUnit.EUR, 500_00)));
    }

    @Test
    public void testMonthlyTotalsSubtractExpensesFromIncome()
    {
        var client = sampleClient();
        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2026);

        var january = 0;
        var february = 1;

        assertThat(report.totalExpenses().getValue(january), is(180_00L));
        assertThat(report.totalIncome().getValue(january), is(2_690_00L));
        assertThat(report.net().getValue(january), is(2_510_00L));

        assertThat(report.lineFor(CashflowCategory.GROCERIES).getValue(january), is(80_00L));
        assertThat(report.lineFor(CashflowCategory.FUEL).getValue(january), is(60_00L));
        assertThat(report.lineFor(CashflowCategory.GYM).getValue(january), is(40_00L));
        assertThat(report.lineFor(CashflowCategory.SALARY).getValue(january), is(2_000_00L));
        assertThat(report.lineFor(CashflowCategory.RENT_RECEIVED).getValue(january), is(150_00L));
        assertThat(report.lineFor(CashflowCategory.DIVIDENDS).getValue(january), is(40_00L));
        assertThat(report.lineFor(CashflowCategory.DEPOSITS).getValue(january), is(500_00L));

        assertThat(report.totalExpenses().getValue(february), is(50_00L));
        assertThat(report.totalIncome().getValue(february), is(0L));
        assertThat(report.net().getValue(february), is(-50_00L));
        assertThat(report.lineFor(CashflowCategory.GROCERIES).getValue(february), is(50_00L));

        assertThat(report.realizedTrades().getSum(), is(0L));
        assertThat(report.net().getSum(), is(report.totalIncome().getSum() - report.totalExpenses().getSum()
                        + report.realizedTrades().getSum()));
        assertThat(report.net().getValue(january),
                        is(report.totalIncome().getValue(january) - report.totalExpenses().getValue(january)
                                        + report.realizedTrades().getValue(january)));
    }

    @Test
    public void testCategorizedRemovalCountsAsExpenseAndUncategorizedRemovalDoesNot()
    {
        var client = new Client();
        var account = new Account();
        account.setCurrencyCode(CurrencyUnit.EUR);
        client.addAccount(account);

        account.addTransaction(removal(CashflowCategory.GROCERIES, 45_00, 2026, Month.MARCH, 4));
        account.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.MARCH, 5, 9, 0), CurrencyUnit.EUR,
                        20_00, null, AccountTransaction.Type.REMOVAL));
        account.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.MARCH, 6, 9, 0), CurrencyUnit.EUR,
                        70_00, null, AccountTransaction.Type.DIVIDENDS));

        var snapshot = CashflowCollector.collect(client, new TestCurrencyConverter());
        assertThat(snapshot.totalExpenses(), is(Money.of(CurrencyUnit.EUR, 45_00)));
        assertThat(snapshot.totalIncome(), is(Money.of(CurrencyUnit.EUR, 70_00)));
        assertThat(snapshot.net(), is(Money.of(CurrencyUnit.EUR, 25_00)));
        assertThat(CashflowCollector.categoryOf(account.getTransactions().get(1)), is(nullValue()));

        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2026);
        var march = 2;
        assertThat(report.totalExpenses().getValue(march), is(45_00L));
        assertThat(report.totalIncome().getValue(march), is(70_00L));
        assertThat(report.net().getValue(march), is(25_00L));

        account.getTransactions().get(0).setNote("ether.fi | Market | Downtown");
        var places = CashflowCollector.expensesByPlace(client, new TestCurrencyConverter(), 2026);
        assertThat(places.size(), is(1));
        assertThat(places.get(0).place(), is("Downtown"));
        assertThat(places.get(0).total(), is(Money.of(CurrencyUnit.EUR, 45_00)));

        account.getTransactions().get(0).setNote("Market");
        assertThat(CashflowCollector.placeOf(account.getTransactions().get(0)), is("Unknown"));
    }

    @Test
    public void testIncomeAccountDepositsCountAndHoldingDepositsDoNot()
    {
        var client = new Client();
        var income = new Account("Salary Bank");
        income.setCurrencyCode(CurrencyUnit.EUR);
        income.setCashflowRole(CashflowRole.INCOME);
        client.addAccount(income);

        var holding = new Account("Broker");
        holding.setCurrencyCode(CurrencyUnit.EUR);
        holding.setCashflowRole(CashflowRole.HOLDING);
        client.addAccount(holding);

        var card = new Account("ether.fi Card");
        card.setCurrencyCode(CurrencyUnit.EUR);
        card.setCashflowRole(CashflowRole.HOLDING);
        client.addAccount(card);

        income.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.MARCH, 19, 9, 0), CurrencyUnit.EUR,
                        100_00, null, AccountTransaction.Type.DEPOSIT));
        holding.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.MARCH, 20, 9, 0), CurrencyUnit.EUR,
                        200_00, null, AccountTransaction.Type.DEPOSIT));
        var categorized = new AccountTransaction(LocalDateTime.of(2026, Month.MARCH, 20, 10, 0), CurrencyUnit.EUR, 50_00,
                        null, AccountTransaction.Type.DEPOSIT);
        categorized.setCashflowCategory(CashflowCategory.SALARY);
        holding.addTransaction(categorized);
        var funding = new AccountTransaction(LocalDateTime.of(2026, Month.MARCH, 21, 9, 0), CurrencyUnit.EUR, 100_00,
                        null, AccountTransaction.Type.DEPOSIT);
        funding.setNote("ether.fi:abc | Card funding | Funding");
        card.addTransaction(funding);

        var snapshot = CashflowCollector.collect(client, new TestCurrencyConverter());
        assertThat(snapshot.totalIncome(), is(Money.of(CurrencyUnit.EUR, 150_00)));
        assertThat(totalFor(snapshot.income(), CashflowCategory.DEPOSITS), is(Money.of(CurrencyUnit.EUR, 100_00)));
        assertThat(totalFor(snapshot.income(), CashflowCategory.SALARY), is(Money.of(CurrencyUnit.EUR, 50_00)));
        assertThat(CashflowCollector.categoryOf(client, income, income.getTransactions().get(0)),
                        is(CashflowCategory.DEPOSITS));
        assertThat(CashflowCollector.categoryOf(client, holding, holding.getTransactions().get(0)), is(nullValue()));
        assertThat(CashflowCollector.categoryOf(client, card, card.getTransactions().get(0)), is(nullValue()));

        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2026);
        assertThat(report.totalIncome().getValue(2), is(150_00L));
        assertThat(report.lineFor(CashflowCategory.DEPOSITS).getValue(2), is(100_00L));
    }

    @Test
    public void testSuggestedRolesAndRoleSurviveXmlSaveAndLoad() throws IOException
    {
        var client = new Client();
        var bank = new Account("Salary Bank");
        bank.setCurrencyCode(CurrencyUnit.EUR);
        client.addAccount(bank);
        var deposit = new AccountTransaction(LocalDateTime.of(2026, Month.MARCH, 19, 9, 0), CurrencyUnit.EUR, 100_00,
                        null, AccountTransaction.Type.DEPOSIT);
        deposit.setNote("Monthly deposit");
        bank.addTransaction(deposit);

        var groceries = new Account("Groceries");
        groceries.setCurrencyCode(CurrencyUnit.EUR);
        client.addAccount(groceries);
        groceries.addTransaction(removal(CashflowCategory.GROCERIES, 20_00, 2026, Month.MARCH, 4));

        var card = new Account("ether.fi Card");
        card.setCurrencyCode(CurrencyUnit.EUR);
        client.addAccount(card);

        CashflowRole.suggestDefaults(client);
        assertThat(bank.getCashflowRole(), is(CashflowRole.INCOME));
        assertThat(groceries.getCashflowRole(), is(CashflowRole.SPENDING));
        assertThat(card.getCashflowRole(), is(CashflowRole.HOLDING));

        var file = java.io.File.createTempFile("cashflow-role", ".xml");
        file.deleteOnExit();
        ClientFactory.save(client, file);
        var reloaded = ClientFactory.load(file, null, new NullProgressMonitor());
        assertThat(reloaded.getAccounts().stream().filter(account -> "Salary Bank".equals(account.getName())).findFirst()
                        .orElseThrow().getCashflowRole(), is(CashflowRole.INCOME));
        assertThat(CashflowCollector.collect(reloaded, new TestCurrencyConverter()).totalIncome(),
                        is(Money.of(CurrencyUnit.EUR, 100_00)));
    }

    @Test
    public void testSamplePortfolioHasCategorizedCashflow() throws IOException
    {
        var sample = new java.io.File("../docs/Sample-Portfolio.xml");
        if (!sample.exists())
            sample = new java.io.File("docs/Sample-Portfolio.xml");

        var client = ClientFactory.load(sample, null, new NullProgressMonitor());
        var snapshot = CashflowCollector.collect(client, new TestCurrencyConverter());

        assertThat(totalFor(snapshot.expenses(), CashflowCategory.GROCERIES).getAmount() > 0, is(true));
        assertThat(totalFor(snapshot.expenses(), CashflowCategory.FUEL).getAmount() > 0, is(true));
        assertThat(totalFor(snapshot.expenses(), CashflowCategory.GYM).getAmount() > 0, is(true));
        assertThat(totalFor(snapshot.income(), CashflowCategory.SALARY).getAmount() > 0, is(true));
        assertThat(totalFor(snapshot.income(), CashflowCategory.RENT_RECEIVED).getAmount() > 0, is(true));
        assertThat(totalFor(snapshot.income(), CashflowCategory.DIVIDENDS).getAmount() > 0, is(true));
        assertThat(client.getAccounts().stream().flatMap(account -> account.getTransactions().stream())
                        .anyMatch(tx -> tx.getType() == AccountTransaction.Type.REMOVAL
                                        && CashflowCategory.GROCERIES.name().equals(tx.getCategory())),
                        is(true));
        assertThat(snapshot.net(), is(snapshot.totalIncome().subtract(snapshot.totalExpenses())));

        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2025);
        var december2026 = (2026 - 2025) * 12 + Month.DECEMBER.getValue() - 1;
        if (december2026 < report.noOfMonths())
        {
            assertThat(report.totalExpenses().getValue(december2026) > 0, is(true));
            assertThat(report.totalIncome().getValue(december2026) > 0, is(true));
            assertThat(report.net().getValue(december2026), is(report.totalIncome().getValue(december2026)
                            - report.totalExpenses().getValue(december2026)
                            + report.realizedTrades().getValue(december2026)));
        }
    }

    @Test
    public void testClosedWinningTradeAddsToRealizedTradesAndNet()
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buyPrice(security, "2026-01-10", 5.0, 100.0).sellPrice(security, "2026-03-15", 5.0, 180.0);

        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2026);
        var march = 2;
        assertThat(report.realizedTrades().getValue(march), is(400_00L));
        assertThat(report.realizedTrades().getSum(), is(400_00L));
        assertThat(report.totalIncome().getSum(), is(0L));
        assertThat(report.totalExpenses().getSum(), is(0L));
        assertThat(report.net().getValue(march), is(400_00L));
        assertThat(report.net().getSum(), is(400_00L));
    }

    @Test
    public void testClosedLosingTradeReducesNet()
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buyPrice(security, "2026-02-02", 5.0, 100.0).sellPrice(security, "2026-04-20", 5.0, 60.0);

        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2026);
        var april = 3;
        assertThat(report.realizedTrades().getValue(april), is(-200_00L));
        assertThat(report.net().getValue(april), is(-200_00L));
        assertThat(report.net().getSum(), is(-200_00L));
    }

    @Test
    public void testOpenTradeIsNotCountedAsRealized()
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        var security = new SecurityBuilder().addPrice("2026-03-01", 180_0000_0000L).addTo(client);
        portfolio.buyPrice(security, "2026-01-10", 5.0, 100.0);

        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2026);
        assertThat(report.realizedTrades().getSum(), is(0L));
        assertThat(report.realizedLeveragedTrades().getSum(), is(0L));
        assertThat(report.net().getSum(), is(0L));
    }

    @Test
    public void testClosedLeveragedTradeIsShownSeparatelyWithoutChangingNet()
    {
        var client = new Client();
        var portfolio = new PortfolioBuilder();
        portfolio.addTo(client);
        client.getPortfolios().get(0).setDefaultLeverageHundredths(1_000);
        var security = new SecurityBuilder().addTo(client);
        portfolio.buyPrice(security, "2026-01-10", 10.0, 100.0).sellPrice(security, "2026-03-15", 10.0, 102.0);

        var report = CashflowCollector.collectMonthly(client, new TestCurrencyConverter(), 2026);
        var march = 2;
        assertThat(report.realizedTrades().getValue(march), is(20_00L));
        assertThat(report.realizedLeveragedTrades().getValue(march), is(20_00L));
        assertThat(report.net().getValue(march), is(20_00L));
        assertThat(report.net().getSum(), is(20_00L));
    }

    @Test
    public void testCategorySurvivesXmlSaveAndLoad() throws IOException
    {
        var client = sampleClient();
        var file = java.io.File.createTempFile("cashflow", ".xml");
        file.deleteOnExit();

        ClientFactory.save(client, file);
        var reloaded = ClientFactory.load(file, null, new NullProgressMonitor());

        var snapshot = CashflowCollector.collect(reloaded, new TestCurrencyConverter());
        assertThat(snapshot.totalExpenses(), is(Money.of(CurrencyUnit.EUR, 230_00)));
        assertThat(totalFor(snapshot.expenses(), CashflowCategory.GROCERIES), is(Money.of(CurrencyUnit.EUR, 130_00)));
        assertThat(reloaded.getAccounts().get(0).getTransactions().stream()
                        .filter(t -> t.getType() == AccountTransaction.Type.REMOVAL)
                        .anyMatch(t -> CashflowCategory.GROCERIES.name().equals(t.getCategory())), is(true));
    }

    private static Client sampleClient()
    {
        var client = new Client();
        var account = new Account();
        account.setCurrencyCode(CurrencyUnit.EUR);
        account.setCashflowRole(CashflowRole.INCOME);
        client.addAccount(account);

        account.addTransaction(expense(CashflowCategory.GROCERIES, 50_00, 2));
        account.addTransaction(expense(CashflowCategory.GROCERIES, 30_00, 3));
        account.addTransaction(expense(CashflowCategory.FUEL, 60_00, 4));
        account.addTransaction(expense(CashflowCategory.GYM, 40_00, 5));

        var salary = new AccountTransaction(LocalDateTime.of(2026, Month.JANUARY, 1, 9, 0), CurrencyUnit.EUR, 2_000_00,
                        null, AccountTransaction.Type.INCOME);
        salary.setCashflowCategory(CashflowCategory.SALARY);
        account.addTransaction(salary);

        account.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.JANUARY, 6, 9, 0), CurrencyUnit.EUR,
                        150_00, null, AccountTransaction.Type.RENT));
        account.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.JANUARY, 9, 9, 0), CurrencyUnit.EUR,
                        40_00, null, AccountTransaction.Type.DIVIDENDS));

        account.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.JANUARY, 7, 9, 0), CurrencyUnit.EUR,
                        500_00, null, AccountTransaction.Type.DEPOSIT));
        account.addTransaction(new AccountTransaction(LocalDateTime.of(2026, Month.JANUARY, 8, 9, 0), CurrencyUnit.EUR,
                        20_00, null, AccountTransaction.Type.REMOVAL));

        account.addTransaction(removal(CashflowCategory.GROCERIES, 50_00, 2026, Month.FEBRUARY, 4));

        return client;
    }

    private static AccountTransaction expense(CashflowCategory category, long amount, int day)
    {
        var transaction = new AccountTransaction(LocalDateTime.of(2026, Month.JANUARY, day, 9, 0), CurrencyUnit.EUR,
                        amount, null, AccountTransaction.Type.EXPENSE);
        transaction.setCashflowCategory(category);
        return transaction;
    }

    private static AccountTransaction removal(CashflowCategory category, long amount, int year, Month month, int day)
    {
        var transaction = new AccountTransaction(LocalDateTime.of(year, month, day, 9, 0), CurrencyUnit.EUR, amount, null,
                        AccountTransaction.Type.REMOVAL);
        transaction.setCashflowCategory(category);
        return transaction;
    }

    private static Money totalFor(java.util.List<CashflowCollector.CategoryTotal> totals, CashflowCategory category)
    {
        return totals.stream().filter(total -> total.category() == category).findFirst().orElseThrow().total();
    }
}
