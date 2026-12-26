package name.abuchen.portfolio.datatransfer.cryptocom;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
import name.abuchen.portfolio.model.AccountTransferEntry;
import name.abuchen.portfolio.model.BuySellEntry;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.PortfolioTransaction;
import name.abuchen.portfolio.model.Security;
import name.abuchen.portfolio.model.Transaction.Unit;
import name.abuchen.portfolio.money.Money;

@SuppressWarnings("nls")
public class CryptoComCSVExtractor implements Extractor
{
    public CryptoComCSVExtractor(Client client)
    {
        // Client is accepted so the import handler can construct every extractor the same way.
    }

    @Override
    public String getLabel()
    {
        return Messages.CryptoComCSVLabel;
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
                errors.add(new IllegalArgumentException(
                                MessageFormat.format(Messages.CryptoComCSVMsgFileNotSupported, source)));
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
            var trades = CsvSupport.hasHeaders(header, "time_utc", "instrument", "side", "quantity", "price", "trade_id");
            var journal = CsvSupport.hasHeaders(header, "time_utc", "journal_type", "instrument", "quantity",
                            "journal_id");
            if (!trades && !journal)
                return false;

            for (CSVRecord record : parser)
            {
                try
                {
                    if (trades)
                        processTrade(record, securityCache, source, items);
                    else
                        processJournal(record, securityCache, source, items);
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

    private void processTrade(CSVRecord record, SecurityCache cache, String source, List<Item> items)
    {
        var instrument = CsvSupport.field(record, "instrument").toUpperCase(Locale.ROOT);
        var side = CsvSupport.field(record, "side").toUpperCase(Locale.ROOT);
        var quantity = CsvSupport.decimal(CsvSupport.field(record, "quantity"));
        var price = CsvSupport.decimal(CsvSupport.field(record, "price"));
        var fee = CsvSupport.decimal(CsvSupport.field(record, "fees")).abs();
        var feeInstrument = CsvSupport.field(record, "fee_instrument").toUpperCase(Locale.ROOT);
        var tradeId = CsvSupport.field(record, "trade_id");
        var date = CsvSupport.parseDateTime(CsvSupport.field(record, "time_utc"));

        if (instrument.isEmpty() || quantity.signum() == 0)
            return;

        if (isCashPair(instrument))
        {
            items.add(cashTransfer(record, instrument, quantity, price, date, tradeId, source));
            return;
        }

        var pair = splitInstrument(instrument);
        var security = lookup(cache, pair.base, pair.perpetual ? pair.base + " perpetual" : pair.base,
                        pair.perpetual ? "USD" : CsvSupport.cashCurrency(pair.quote));
        var currency = pair.perpetual ? "USD" : CsvSupport.cashCurrency(pair.quote);
        var type = "SELL".equals(side) ? PortfolioTransaction.Type.SELL : PortfolioTransaction.Type.BUY;
        var gross = quantity.multiply(price);
        var feeInQuote = feeInQuote(fee, feeInstrument, pair, price);
        var total = type == PortfolioTransaction.Type.BUY ? gross.add(feeInQuote) : gross.subtract(feeInQuote);

        var entry = new BuySellEntry();
        entry.setType(type);
        entry.setSecurity(security);
        entry.setDate(date);
        entry.setCurrencyCode(currency);
        entry.setShares(CsvSupport.shares(quantity));
        entry.setAmount(CsvSupport.money(total.max(BigDecimal.ZERO)));
        entry.setNote(tradeId);
        entry.setSource(source);
        if (feeInQuote.signum() > 0)
            entry.getPortfolioTransaction().addUnit(new Unit(Unit.Type.FEE, Money.of(currency, CsvSupport.money(feeInQuote))));
        items.add(new BuySellEntryItem(entry));
    }

    private void processJournal(CSVRecord record, SecurityCache cache, String source, List<Item> items)
    {
        var type = CsvSupport.field(record, "journal_type").toUpperCase(Locale.ROOT);
        var instrument = CsvSupport.field(record, "instrument").toUpperCase(Locale.ROOT);
        var quantity = CsvSupport.decimal(CsvSupport.field(record, "quantity"));
        var cost = CsvSupport.decimal(CsvSupport.field(record, "cost"));
        var journalId = CsvSupport.field(record, "journal_id");
        var date = CsvSupport.parseDateTime(CsvSupport.field(record, "time_utc"));
        var amount = quantity.signum() != 0 ? quantity : cost;

        switch (type)
        {
            case "TRADING", "TRADE_FEE", "SESSION_SETTLE", "REALIZED_PNL" -> items.add(skipped(record, source, type));
            case "FIAT_OPENPAYD_DEPOSIT", "ONCHAIN_DEPOSIT", "OFFCHAIN_DEPOSIT" -> items
                            .add(cashOrDelivery(cache, instrument, amount.abs(), date, journalId, source, true));
            case "ONCHAIN_WITHDRAWAL", "OFFCHAIN_WITHDRAWAL" -> items
                            .add(cashOrDelivery(cache, instrument, amount.abs(), date, journalId, source, false));
            case "MARGIN_TRADE_INTEREST" -> items.add(cash(AccountTransaction.Type.INTEREST_CHARGE, instrument,
                            amount.abs(), date, journalId, source));
            case "FUNDING" -> {
                if (amount.signum() == 0)
                    return;
                var cashType = amount.signum() > 0 ? AccountTransaction.Type.INTEREST
                                : AccountTransaction.Type.INTEREST_CHARGE;
                items.add(cash(cashType, instrument, amount.abs(), date, journalId, source));
            }
            case "STABLECOIN_CONVERSION" -> {
                if (amount.signum() == 0)
                    return;
                var cashType = amount.signum() > 0 ? AccountTransaction.Type.DEPOSIT : AccountTransaction.Type.REMOVAL;
                items.add(cash(cashType, instrument, amount.abs(), date, journalId, source));
            }
            default -> items.add(skipped(record, source, type));
        }
    }

    private Item cashOrDelivery(SecurityCache cache, String instrument, BigDecimal amount,
                    java.time.LocalDateTime date, String note, String source, boolean inbound)
    {
        if (isCash(instrument))
            return cash(inbound ? AccountTransaction.Type.DEPOSIT : AccountTransaction.Type.REMOVAL, instrument, amount,
                            date, note, source);

        var security = lookup(cache, instrument, instrument, "USD");
        var transaction = new PortfolioTransaction();
        transaction.setType(inbound ? PortfolioTransaction.Type.DELIVERY_INBOUND
                        : PortfolioTransaction.Type.DELIVERY_OUTBOUND);
        transaction.setSecurity(security);
        transaction.setDateTime(date);
        transaction.setCurrencyCode(security.getCurrencyCode());
        transaction.setShares(CsvSupport.shares(amount));
        transaction.setAmount(0);
        transaction.setNote(note);
        transaction.setSource(source);
        return new TransactionItem(transaction);
    }

    private Item cash(AccountTransaction.Type type, String instrument, BigDecimal amount,
                    java.time.LocalDateTime date, String note, String source)
    {
        var transaction = new AccountTransaction();
        transaction.setType(type);
        transaction.setDateTime(date);
        transaction.setCurrencyCode(CsvSupport.cashCurrency(instrument));
        transaction.setAmount(CsvSupport.money(amount));
        transaction.setNote(note);
        transaction.setSource(source);
        return new TransactionItem(transaction);
    }

    private Item cashTransfer(CSVRecord record, String instrument, BigDecimal quantity, BigDecimal price,
                    java.time.LocalDateTime date, String note, String source)
    {
        var pair = splitInstrument(instrument);
        var entry = new AccountTransferEntry();
        entry.setDate(date);
        entry.setNote(note);
        entry.setSource(source);
        entry.getSourceTransaction().setCurrencyCode(CsvSupport.cashCurrency(pair.quote));
        entry.getSourceTransaction().setAmount(CsvSupport.money(quantity.multiply(price)));
        entry.getTargetTransaction().setCurrencyCode(CsvSupport.cashCurrency(pair.base));
        entry.getTargetTransaction().setAmount(CsvSupport.money(quantity));
        return new AccountTransferItem(entry, true);
    }

    private Item skipped(CSVRecord record, String source, String type)
    {
        var transaction = new AccountTransaction();
        transaction.setType(AccountTransaction.Type.DEPOSIT);
        transaction.setDateTime(CsvSupport.parseDateTime(CsvSupport.field(record, "time_utc")));
        transaction.setCurrencyCode("USD");
        transaction.setAmount(0);
        transaction.setNote(CsvSupport.field(record, "journal_id"));
        transaction.setSource(source);
        var item = new TransactionItem(transaction);
        item.setFailureMessage(MessageFormat.format(Messages.CryptoComCSVMsgSkippedJournal, type));
        return item;
    }

    private Security lookup(SecurityCache cache, String ticker, String name, String currency)
    {
        var security = cache.lookup(null, ticker, null, name, () -> {
            var created = new Security(name, currency);
            created.setTickerSymbol(ticker);
            QuoteSetup.assign(created);
            return created;
        });
        QuoteSetup.assign(security);
        return security;
    }

    private static BigDecimal feeInQuote(BigDecimal fee, String feeInstrument, Pair pair, BigDecimal price)
    {
        if (fee.signum() == 0)
            return BigDecimal.ZERO;
        if (feeInstrument.isEmpty() || feeInstrument.equals(pair.quote) || "USD".equals(CsvSupport.cashCurrency(feeInstrument)))
            return fee;
        if (feeInstrument.equals(pair.base))
            return fee.multiply(price).setScale(8, RoundingMode.HALF_UP);
        return fee;
    }

    private static boolean isCashPair(String instrument)
    {
        var pair = splitInstrument(instrument);
        return isCash(pair.base) && isCash(pair.quote);
    }

    private static boolean isCash(String instrument)
    {
        var code = CsvSupport.cashCurrency(instrument);
        return "USD".equals(code) || "EUR".equals(code) || "GBP".equals(code);
    }

    private static Pair splitInstrument(String instrument)
    {
        var perpetual = instrument.endsWith("-PERP");
        var body = perpetual ? instrument.substring(0, instrument.length() - 5) : instrument;
        if (body.contains("_"))
        {
            var parts = body.split("_", 2);
            return new Pair(parts[0], parts[1], perpetual);
        }
        if (body.endsWith("USD"))
            return new Pair(body.substring(0, body.length() - 3), "USD", perpetual);
        if (body.endsWith("EUR"))
            return new Pair(body.substring(0, body.length() - 3), "EUR", perpetual);
        return new Pair(body, "USD", perpetual);
    }

    private record Pair(String base, String quote, boolean perpetual)
    {
    }
}
