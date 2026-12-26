package name.abuchen.portfolio.snapshot;

import java.time.LocalDate;

import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.money.CurrencyConverter;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.money.MutableMoney;

public final class NetWorthCollector
{
    public record NetWorth(Money cash, Money securities, Money total)
    {
    }

    private NetWorthCollector()
    {
    }

    public static NetWorth collect(Client client, CurrencyConverter converter, LocalDate date)
    {
        return collect(ClientSnapshot.create(client, converter, date));
    }

    public static NetWorth collect(ClientSnapshot snapshot)
    {
        var cash = MutableMoney.of(snapshot.getCurrencyCode());
        for (var account : snapshot.getAccounts())
            cash.add(account.getFunds());

        var securities = snapshot.getJointPortfolio().getValue();
        var total = snapshot.getMonetaryAssets();
        return new NetWorth(cash.toMoney(), securities, total);
    }
}
