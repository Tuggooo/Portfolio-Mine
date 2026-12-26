package name.abuchen.portfolio.datatransfer;

import java.util.Locale;

import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.Security;
import name.abuchen.portfolio.online.QuoteFeed;
import name.abuchen.portfolio.online.impl.CoinGeckoQuoteFeed;
import name.abuchen.portfolio.online.impl.YahooFinanceQuoteFeed;

@SuppressWarnings("nls")
public final class QuoteSetup
{
    private QuoteSetup()
    {
    }

    public static void assign(Security security)
    {
        if (security == null)
            return;

        var feed = security.getFeed();
        if (feed != null && !feed.isBlank() && !QuoteFeed.MANUAL.equals(feed))
            return;

        security.setFeed(suggestedFeed(security));
    }

    public static int assignMissing(Client client)
    {
        var updated = 0;
        for (var security : client.getSecurities())
        {
            var before = security.getFeed();
            assign(security);
            if (before == null || !before.equals(security.getFeed()))
                updated++;
        }
        if (updated > 0)
            client.touch();
        return updated;
    }

    public static boolean needsQuote(Security security)
    {
        if (security == null)
            return false;
        var feed = security.getFeed();
        var missingFeed = feed == null || feed.isBlank() || QuoteFeed.MANUAL.equals(feed);
        var missingPrice = security.getPrices().isEmpty() && security.getLatest() == null;
        return missingFeed || missingPrice;
    }

    static String suggestedFeed(Security security)
    {
        var ticker = security.getTickerSymbol() == null ? "" : security.getTickerSymbol().toUpperCase(Locale.ROOT);
        var name = security.getName() == null ? "" : security.getName().toUpperCase(Locale.ROOT);
        if (looksLikeCrypto(ticker, name))
            return CoinGeckoQuoteFeed.ID;
        if (!ticker.isBlank())
            return YahooFinanceQuoteFeed.ID;
        return QuoteFeed.MANUAL;
    }

    private static boolean looksLikeCrypto(String ticker, String name)
    {
        if (name.contains("PERPETUAL") || ticker.contains("PERP"))
            return true;
        if (ticker.endsWith("-USD") || ticker.endsWith("-EUR") || ticker.endsWith("-USDT"))
            return true;
        return switch (ticker)
        {
            case "BTC", "ETH", "SOL", "CRO", "USDT", "USDC", "PYUSD", "BTC-USD", "ETH-USD", "SOL-USD", "CRO-USD" -> true;
            default -> false;
        };
    }
}
