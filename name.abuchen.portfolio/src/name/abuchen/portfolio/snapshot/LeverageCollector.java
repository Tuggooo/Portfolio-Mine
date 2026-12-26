package name.abuchen.portfolio.snapshot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.Security;
import name.abuchen.portfolio.money.CurrencyConverter;
import name.abuchen.portfolio.snapshot.trades.Trade;
import name.abuchen.portfolio.snapshot.trades.TradeCollector;
import name.abuchen.portfolio.snapshot.trades.TradeCollectorException;

public final class LeverageCollector
{
    private LeverageCollector()
    {
    }

    public static List<Trade> openLeveragedTrades(Client client, CurrencyConverter converter)
    {
        var trades = new ArrayList<Trade>();
        var collector = new TradeCollector(client, converter);
        var traded = tradedSecurities(client);
        for (var security : client.getSecurities())
        {
            if (!traded.contains(security))
                continue;
            try
            {
                for (var trade : collector.collect(security))
                {
                    if (!trade.isClosed() && trade.isLeveraged())
                        trades.add(trade);
                }
            }
            catch (TradeCollectorException ignored)
            {
                // Keep the dashboard available when one security cannot be matched.
            }
        }
        return trades;
    }

    private static Set<Security> tradedSecurities(Client client)
    {
        var traded = new HashSet<Security>();
        for (var portfolio : client.getPortfolios())
        {
            for (var transaction : portfolio.getTransactions())
            {
                if (transaction.getSecurity() != null)
                    traded.add(transaction.getSecurity());
            }
        }
        return traded;
    }
}
