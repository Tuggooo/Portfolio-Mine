package name.abuchen.portfolio.snapshot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import name.abuchen.portfolio.datatransfer.QuoteSetup;
import name.abuchen.portfolio.model.Account;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.Portfolio;
import name.abuchen.portfolio.model.Security;
import name.abuchen.portfolio.money.CurrencyConverter;
import name.abuchen.portfolio.money.Money;

public final class ReconciliationReport
{
    public enum Kind
    {
        NEGATIVE_SHARES, OPEN_POSITION, NEGATIVE_CASH, MISSING_QUOTE, MISSING_FEED
    }

    public record Issue(Kind kind, String subject, String detail, Portfolio portfolio, Security security, Account account,
                    long shares)
    {
    }

    private ReconciliationReport()
    {
    }

    public static List<Issue> collect(Client client, CurrencyConverter converter, LocalDate date)
    {
        var issues = new ArrayList<Issue>();
        var snapshot = ClientSnapshot.create(client, converter, date);

        for (var portfolioSnapshot : snapshot.getPortfolios())
        {
            var portfolio = portfolioSnapshot.getPortfolio();
            for (SecurityPosition position : portfolioSnapshot.getPositions())
            {
                if (position.getShares() != 0)
                {
                    var kind = position.getShares() < 0 ? Kind.NEGATIVE_SHARES : Kind.OPEN_POSITION;
                    issues.add(new Issue(kind, position.getInvestmentVehicle().getName(), portfolio.getName(),
                                    portfolio, (Security) position.getInvestmentVehicle(), null, position.getShares()));
                }
            }
        }

        for (var accountSnapshot : snapshot.getAccounts())
        {
            var account = accountSnapshot.getAccount();
            if (account.isRetired())
                continue;
            var funds = accountSnapshot.getFunds();
            if (funds.isNegative())
            {
                issues.add(new Issue(Kind.NEGATIVE_CASH, account.getName(), funds.toString(), null, null, account, 0));
            }
        }

        var held = heldSecurities(snapshot);
        for (Security security : client.getSecurities())
        {
            if (!held.contains(security))
                continue;
            if (QuoteSetup.needsQuote(security))
            {
                var kind = security.getPrices().isEmpty() && security.getLatest() == null ? Kind.MISSING_QUOTE
                                : Kind.MISSING_FEED;
                issues.add(new Issue(kind, security.getName(),
                                security.getTickerSymbol() == null ? "" : security.getTickerSymbol(), null, security,
                                null, 0));
            }
        }

        return issues;
    }

    private static Set<Security> heldSecurities(ClientSnapshot snapshot)
    {
        var held = new HashSet<Security>();
        for (var position : snapshot.getJointPortfolio().getPositions())
        {
            if (position.getShares() != 0 && position.getInvestmentVehicle() instanceof Security security)
                held.add(security);
        }
        return held;
    }

    public static Money cash(Account account, CurrencyConverter converter, LocalDate date)
    {
        return AccountSnapshot.create(account, converter, date).getFunds();
    }
}
