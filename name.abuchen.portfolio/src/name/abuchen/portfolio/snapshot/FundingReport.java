package name.abuchen.portfolio.snapshot;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.money.CurrencyConverter;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.money.MutableMoney;

public final class FundingReport
{
    public record MonthLine(YearMonth month, Money received, Money paid, Money net)
    {
    }

    public record Entry(AccountTransaction transaction, String accountName)
    {
    }

    public record Report(List<MonthLine> months, List<Entry> entries, Money received, Money paid, Money net)
    {
    }

    private FundingReport()
    {
    }

    public static Report collect(Client client, CurrencyConverter converter)
    {
        var received = MutableMoney.of(converter.getTermCurrency());
        var paid = MutableMoney.of(converter.getTermCurrency());
        var byMonth = new TreeMap<YearMonth, long[]>();
        var entries = new ArrayList<Entry>();

        for (var account : client.getAccounts())
        {
            for (var transaction : account.getTransactions())
            {
                if (transaction.getType() != AccountTransaction.Type.INTEREST
                                && transaction.getType() != AccountTransaction.Type.INTEREST_CHARGE)
                    continue;

                var amount = transaction.getMonetaryAmount().with(converter.at(transaction.getDateTime()));
                var month = YearMonth.from(transaction.getDateTime());
                var bucket = byMonth.computeIfAbsent(month, key -> new long[2]);
                if (transaction.getType() == AccountTransaction.Type.INTEREST)
                {
                    received.add(amount);
                    bucket[0] += amount.getAmount();
                }
                else
                {
                    paid.add(amount);
                    bucket[1] += amount.getAmount();
                }
                entries.add(new Entry(transaction, account.getName()));
            }
        }

        entries.sort(Comparator.comparing((Entry entry) -> entry.transaction().getDateTime()).reversed());

        var months = new ArrayList<MonthLine>();
        for (var entry : byMonth.entrySet())
        {
            var in = Money.of(converter.getTermCurrency(), entry.getValue()[0]);
            var out = Money.of(converter.getTermCurrency(), entry.getValue()[1]);
            months.add(new MonthLine(entry.getKey(), in, out, Money.of(converter.getTermCurrency(),
                            in.getAmount() - out.getAmount())));
        }

        return new Report(months, entries, received.toMoney(), paid.toMoney(),
                        Money.of(converter.getTermCurrency(), received.getAmount() - paid.getAmount()));
    }
}
