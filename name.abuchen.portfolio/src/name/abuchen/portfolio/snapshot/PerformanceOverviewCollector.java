package name.abuchen.portfolio.snapshot;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.money.CurrencyConverter;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.money.MutableMoney;
import name.abuchen.portfolio.util.Interval;

public final class PerformanceOverviewCollector
{
    public record Holding(String name, Money value, double share)
    {
    }

    public record ChartPoint(LocalDate date, Money value)
    {
    }

    public record Overview(Money total, Money cash, Money investments, double monthChange, String cashLabel,
                    Money cashCard, String highlightLabel, Money highlightValue, List<Holding> holdings,
                    List<ChartPoint> chart)
    {
    }

    private PerformanceOverviewCollector()
    {
    }

    public static Overview collect(Client client, CurrencyConverter converter, LocalDate date)
    {
        var snapshot = ClientSnapshot.create(client, converter, date);
        var total = snapshot.getMonetaryAssets();
        var cash = cashTotal(snapshot, converter);
        var investments = snapshot.getJointPortfolio().getValue();

        var monthStart = date.with(TemporalAdjusters.firstDayOfMonth()).minusDays(1);
        var chartStart = date.minusMonths(11).with(TemporalAdjusters.lastDayOfMonth());
        var seriesStart = monthStart.isBefore(chartStart) ? monthStart : chartStart;
        if (seriesStart.isAfter(date))
            seriesStart = date;

        var series = PerformanceIndex.forClient(client, converter, Interval.of(seriesStart, date), new ArrayList<>());
        var previous = valuationOn(series, client, converter, monthStart);
        var monthChange = previous.isZero() ? 0d
                        : (total.getAmount() - previous.getAmount()) / (double) previous.getAmount();

        String cashLabel = null;
        var cashCard = cash;
        AccountSnapshot largestCash = null;
        for (var account : snapshot.getAccounts())
        {
            if (largestCash == null || account.getFunds().getAmount() > largestCash.getFunds().getAmount())
                largestCash = account;
        }
        if (largestCash != null)
        {
            cashLabel = largestCash.getAccount().getName();
            cashCard = largestCash.getFunds();
        }

        String highlightLabel = null;
        var highlightValue = investments;
        SecurityPosition largestSecurity = null;
        for (var position : snapshot.getJointPortfolio().getPositions())
        {
            if (largestSecurity == null
                            || position.calculateValue().getAmount() > largestSecurity.calculateValue().getAmount())
                largestSecurity = position;
        }
        if (largestSecurity != null)
        {
            highlightLabel = largestSecurity.getInvestmentVehicle().getName();
            highlightValue = largestSecurity.calculateValue();
        }

        var holdings = new ArrayList<Holding>();
        for (var position : snapshot.getJointPortfolio().getPositions())
        {
            var value = position.calculateValue();
            holdings.add(new Holding(position.getInvestmentVehicle().getName(), value, 0d));
        }
        for (var account : snapshot.getAccounts())
        {
            var value = account.getFunds();
            holdings.add(new Holding(account.getAccount().getName(), value, 0d));
        }

        var shareBasis = total.getAmount();
        var hasNegative = false;
        for (var holding : holdings)
        {
            if (holding.value().getAmount() < 0)
                hasNegative = true;
        }
        if (shareBasis <= 0 || hasNegative)
        {
            shareBasis = 0;
            for (var holding : holdings)
                shareBasis += Math.max(0L, holding.value().getAmount());
        }
        if (shareBasis <= 0)
            shareBasis = 1;

        var basis = shareBasis;
        holdings.replaceAll(holding -> new Holding(holding.name(), holding.value(),
                        holding.value().getAmount() / (double) basis));
        holdings.sort(Comparator.comparingLong((Holding holding) -> holding.value().getAmount()).reversed());

        var chart = new ArrayList<ChartPoint>();
        var cursor = chartStart;
        while (!cursor.isAfter(date))
        {
            var value = cursor.equals(date) ? total : valuationOn(series, client, converter, cursor);
            chart.add(new ChartPoint(cursor, value));
            cursor = cursor.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth());
        }
        if (chart.isEmpty() || !chart.get(chart.size() - 1).date().equals(date))
            chart.add(new ChartPoint(date, total));

        return new Overview(total, cash, investments, monthChange, cashLabel, cashCard, highlightLabel, highlightValue,
                        holdings, chart);
    }

    private static Money valuationOn(PerformanceIndex series, Client client, CurrencyConverter converter, LocalDate date)
    {
        var dates = series.getDates();
        var totals = series.getTotals();
        if (dates != null && totals != null && dates.length > 0)
        {
            var offset = (int) ChronoUnit.DAYS.between(dates[0], date);
            if (offset >= 0 && offset < dates.length && date.equals(dates[offset]))
                return Money.of(converter.getTermCurrency(), totals[offset]);
        }
        return ClientSnapshot.create(client, converter, date).getMonetaryAssets();
    }

    private static Money cashTotal(ClientSnapshot snapshot, CurrencyConverter converter)
    {
        var cash = MutableMoney.of(converter.getTermCurrency());
        for (var account : snapshot.getAccounts())
            cash.add(account.getFunds());
        return cash.toMoney();
    }
}
