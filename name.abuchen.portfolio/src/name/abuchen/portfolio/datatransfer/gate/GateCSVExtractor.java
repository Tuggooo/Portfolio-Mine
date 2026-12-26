package name.abuchen.portfolio.datatransfer.gate;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.commons.csv.CSVRecord;

import name.abuchen.portfolio.Messages;
import name.abuchen.portfolio.datatransfer.CsvSupport;
import name.abuchen.portfolio.datatransfer.Extractor;
import name.abuchen.portfolio.datatransfer.QuoteSetup;
import name.abuchen.portfolio.datatransfer.SecurityCache;
import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.BuySellEntry;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.PortfolioTransaction;
import name.abuchen.portfolio.model.Security;
import name.abuchen.portfolio.model.Transaction.Unit;
import name.abuchen.portfolio.money.Money;

@SuppressWarnings("nls")
public class GateCSVExtractor implements Extractor
{
    public GateCSVExtractor(Client client)
    {
        // Client is accepted so the import handler can construct every extractor the same way.
    }

    @Override
    public String getLabel()
    {
        return Messages.GateCSVLabel;
    }

    @Override
    public List<Item> extract(SecurityCache securityCache, InputFile inputFile, List<Exception> errors)
    {
        var items = new ArrayList<Item>();
        var source = inputFile.getName();

        try
        {
            var content = CsvSupport.read(inputFile);
            if (!tryParse(content, ',', securityCache, source, items, errors)
                            && !tryParse(content, ';', securityCache, source, items, errors))
            {
                errors.add(new IllegalArgumentException(MessageFormat.format(Messages.GateCSVMsgFileNotSupported, source)));
            }
        }
        catch (IOException e)
        {
            errors.add(e);
        }

        return items;
    }

    private boolean tryParse(String content, char delimiter, SecurityCache securityCache, String source,
                    List<Item> items, List<Exception> errors)
    {
        try (var parser = CsvSupport.parse(content, delimiter))
        {
            var header = parser.getHeaderMap();
            var futures = CsvSupport.hasHeaders(header, "trade_id", "contract", "time_utc", "side", "quantity", "price");
            var cash = CsvSupport.hasHeaders(header, "time", "type", "change", "balance");
            var spot = CsvSupport.hasHeaders(header, "time_utc", "side", "market", "deal_price", "deal_amount");
            if (!futures && !cash && !spot)
                return false;

            for (CSVRecord record : parser)
            {
                try
                {
                    if (futures)
                        processFuturesTrade(record, securityCache, source, items);
                    else if (cash)
                        processCash(record, source, items);
                    else
                        processSpot(record, securityCache, source, items);
                }
                catch (Exception e)
                {
                    errors.add(new IllegalArgumentException(record.getRecordNumber() + ": " + e.getMessage(), e));
                }
            }
            return true;
        }
        catch (IOException e)
        {
            errors.add(e);
            return true;
        }
    }

    private void processFuturesTrade(CSVRecord record, SecurityCache cache, String source, List<Item> items)
    {
        var contract = CsvSupport.field(record, "contract");
        var side = CsvSupport.field(record, "side").toLowerCase(Locale.ROOT);
        var quantity = CsvSupport.decimal(CsvSupport.field(record, "quantity"));
        var price = CsvSupport.decimal(CsvSupport.field(record, "price"));
        var tradeValue = CsvSupport.decimal(CsvSupport.field(record, "trade_value"));
        var fee = CsvSupport.decimal(CsvSupport.field(record, "fee")).abs();
        var tradeId = CsvSupport.field(record, "trade_id");
        if (contract.isEmpty() || quantity.signum() == 0)
            return;

        var base = contract.contains("/") ? contract.substring(0, contract.indexOf('/')) : contract;
        var security = lookup(cache, base + "-PERP", base + " Gate perpetual");
        var gross = tradeValue.signum() == 0 ? quantity.multiply(price) : tradeValue;
        var type = side.startsWith("sell") ? PortfolioTransaction.Type.SELL : PortfolioTransaction.Type.BUY;
        var total = type == PortfolioTransaction.Type.BUY ? gross.add(fee) : gross.subtract(fee);

        var entry = new BuySellEntry();
        entry.setType(type);
        entry.setSecurity(security);
        entry.setDate(CsvSupport.parseDateTime(CsvSupport.field(record, "time_utc")));
        entry.setCurrencyCode("USD");
        entry.setShares(CsvSupport.shares(quantity));
        entry.setAmount(CsvSupport.money(total.max(BigDecimal.ZERO)));
        entry.setNote(tradeId);
        entry.setSource(source);
        if (fee.signum() > 0)
            entry.getPortfolioTransaction().addUnit(new Unit(Unit.Type.FEE, Money.of("USD", CsvSupport.money(fee))));
        items.add(new BuySellEntryItem(entry));
    }

    private void processCash(CSVRecord record, String source, List<Item> items)
    {
        var type = CsvSupport.field(record, "type").toLowerCase(Locale.ROOT);
        var change = CsvSupport.decimal(CsvSupport.field(record, "change"));
        if (change.signum() == 0)
            return;

        AccountTransaction.Type cashType;
        if ("fund".equals(type))
            cashType = change.signum() > 0 ? AccountTransaction.Type.INTEREST : AccountTransaction.Type.INTEREST_CHARGE;
        else if ("dnw".equals(type))
            cashType = change.signum() > 0 ? AccountTransaction.Type.DEPOSIT : AccountTransaction.Type.REMOVAL;
        else
            return;

        var time = CsvSupport.field(record, "time");
        var transaction = new AccountTransaction();
        transaction.setType(cashType);
        transaction.setDateTime(CsvSupport.parseDateTime(time));
        transaction.setCurrencyCode("USD");
        transaction.setAmount(CsvSupport.money(change));
        transaction.setNote("gate-" + type + "-" + time + "-" + change.toPlainString());
        transaction.setSource(source);
        items.add(new TransactionItem(transaction));
    }

    private void processSpot(CSVRecord record, SecurityCache cache, String source, List<Item> items)
    {
        var market = CsvSupport.field(record, "market").toUpperCase(Locale.ROOT);
        var side = CsvSupport.field(record, "side");
        var tradeType = CsvSupport.field(record, "trade_type").toLowerCase(Locale.ROOT);
        var quantity = CsvSupport.decimal(CsvSupport.field(record, "deal_amount"));
        var price = CsvSupport.decimal(CsvSupport.field(record, "deal_price"));
        var money = CsvSupport.decimal(CsvSupport.field(record, "deal_money"));
        var feeText = CsvSupport.field(record, "fee");
        var fee = CsvSupport.decimal(feeText);
        var id = CsvSupport.field(record, "id");
        if (market.isEmpty() || quantity.signum() == 0)
            return;

        var base = market.contains("_") ? market.substring(0, market.indexOf('_')) : market;
        var security = lookup(cache, base, base);
        var buy = "2".equals(side) || tradeType.contains("compra") || tradeType.contains("buy")
                        || "buy".equalsIgnoreCase(side);
        var type = buy ? PortfolioTransaction.Type.BUY : PortfolioTransaction.Type.SELL;
        var gross = money.signum() == 0 ? quantity.multiply(price) : money;
        var feeInQuote = feeText.toUpperCase(Locale.ROOT).contains(base) ? fee.multiply(price) : fee;
        var total = type == PortfolioTransaction.Type.BUY ? gross.add(feeInQuote) : gross.subtract(feeInQuote);

        var entry = new BuySellEntry();
        entry.setType(type);
        entry.setSecurity(security);
        entry.setDate(CsvSupport.parseDateTime(CsvSupport.field(record, "time_utc")));
        entry.setCurrencyCode("USD");
        entry.setShares(CsvSupport.shares(quantity));
        entry.setAmount(CsvSupport.money(total.max(BigDecimal.ZERO)));
        entry.setNote(id);
        entry.setSource(source);
        if (feeInQuote.signum() > 0)
            entry.getPortfolioTransaction()
                            .addUnit(new Unit(Unit.Type.FEE, Money.of("USD", CsvSupport.money(feeInQuote))));
        items.add(new BuySellEntryItem(entry));
    }

    private Security lookup(SecurityCache cache, String ticker, String name)
    {
        var security = cache.lookup(null, ticker, null, name, () -> {
            var created = new Security(name, "USD");
            created.setTickerSymbol(ticker);
            QuoteSetup.assign(created);
            return created;
        });
        QuoteSetup.assign(security);
        return security;
    }
}
