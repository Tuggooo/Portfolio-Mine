package name.abuchen.portfolio.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.PortfolioSnapshot;
import name.abuchen.portfolio.snapshot.SecurityPosition;

public final class ClosePosition
{
    private ClosePosition()
    {
    }

    public static PortfolioTransaction close(Client client, Portfolio portfolio, Security security, LocalDate date)
    {
        var shares = sharesHeld(portfolio, security);
        if (shares == 0)
            return null;

        var price = security.getSecurityPrice(date);
        var amount = marketValue(Math.abs(shares), price == null ? 0 : price.getValue());

        var transaction = new PortfolioTransaction();
        transaction.setType(shares > 0 ? PortfolioTransaction.Type.DELIVERY_OUTBOUND
                        : PortfolioTransaction.Type.DELIVERY_INBOUND);
        transaction.setSecurity(security);
        transaction.setDateTime(date.atStartOfDay());
        transaction.setCurrencyCode(security.getCurrencyCode());
        transaction.setShares(Math.abs(shares));
        transaction.setAmount(amount);
        transaction.setNote("Closed position");
        portfolio.addTransaction(transaction);
        client.touch();
        return transaction;
    }

    public static long sharesHeld(Portfolio portfolio, Security security)
    {
        long shares = 0;
        for (var transaction : portfolio.getTransactions())
        {
            if (transaction.getSecurity() != security)
                continue;
            shares += switch (transaction.getType())
            {
                case BUY, DELIVERY_INBOUND, TRANSFER_IN -> transaction.getShares();
                case SELL, DELIVERY_OUTBOUND, TRANSFER_OUT -> -transaction.getShares();
            };
        }
        return shares;
    }

    static long marketValue(long shares, long price)
    {
        return BigDecimal.valueOf(shares) //
                        .movePointLeft(Values.Share.precision()) //
                        .multiply(BigDecimal.valueOf(price), Values.MC) //
                        .movePointLeft(Values.Quote.precisionDeltaToMoney()) //
                        .setScale(0, RoundingMode.HALF_UP).longValue();
    }

    public static SecurityPosition position(PortfolioSnapshot snapshot, Security security)
    {
        return snapshot.getPositionsBySecurity().get(security);
    }
}
