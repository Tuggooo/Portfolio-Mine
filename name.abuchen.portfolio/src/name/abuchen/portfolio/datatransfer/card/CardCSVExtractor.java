package name.abuchen.portfolio.datatransfer.card;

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
import name.abuchen.portfolio.datatransfer.SecurityCache;
import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.CashflowCategory;
import name.abuchen.portfolio.model.Client;

@SuppressWarnings("nls")
public class CardCSVExtractor implements Extractor
{
    public CardCSVExtractor(Client client)
    {
        // Client is accepted so the import handler can construct every extractor the same way.
    }

    @Override
    public String getLabel()
    {
        return Messages.CardCSVLabel;
    }

    @Override
    public List<Item> extract(SecurityCache securityCache, InputFile inputFile, List<Exception> errors)
    {
        var items = new ArrayList<Item>();
        var source = inputFile.getName();

        try
        {
            var content = CsvSupport.read(inputFile);
            if (!tryParse(content, ',', source, items, errors) && !tryParse(content, ';', source, items, errors))
            {
                errors.add(new IllegalArgumentException(MessageFormat.format(Messages.CardCSVMsgFileNotSupported, source)));
            }
        }
        catch (IOException e)
        {
            errors.add(e);
        }

        return items;
    }

    private boolean tryParse(String content, char delimiter, String source, List<Item> items, List<Exception> errors)
    {
        try (var parser = CsvSupport.parse(content, delimiter))
        {
            var header = parser.getHeaderMap();
            var etherFi = CsvSupport.hasHeaders(header, "timestamp", "type", "description", "amount", "currency",
                            "transaction id");
            var generic = CsvSupport.hasHeaders(header, "Date", "Amount", "Description")
                            || CsvSupport.hasHeaders(header, "date", "amount", "description");
            if (!etherFi && !generic)
                return false;

            for (CSVRecord record : parser)
            {
                try
                {
                    if (etherFi)
                        processEtherFi(record, source, items);
                    else
                        processGeneric(record, source, items);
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

    private void processEtherFi(CSVRecord record, String source, List<Item> items)
    {
        var type = CsvSupport.field(record, "type").toLowerCase(Locale.ROOT);
        var description = CsvSupport.field(record, "description").trim();
        var amount = CsvSupport.decimal(CsvSupport.field(record, "amount")).abs();
        var currency = CsvSupport.cashCurrency(CsvSupport.field(record, "currency"));
        var categoryText = CsvSupport.field(record, "category");
        var id = CsvSupport.field(record, "transaction id");
        var date = CsvSupport.parseDateTime(CsvSupport.field(record, "timestamp"));

        switch (type)
        {
            case "card_spend" -> items.add(expense(date, currency, amount, id, description, categoryOf(categoryText),
                            source));
            case "cashback_claim" -> items.add(cash(AccountTransaction.Type.INCOME, date, currency, amount, id,
                            description, CashflowCategory.REFUNDS, source));
            case "topup", "due_on_ramp" -> items.add(cash(AccountTransaction.Type.DEPOSIT, date, currency, amount, id,
                            description, null, source));
            case "completed_withdrawal" -> items.add(cash(AccountTransaction.Type.REMOVAL, date, currency, amount, id,
                            description, null, source));
            default -> items.add(unsupported(date, currency, id, description, source, type));
        }
    }

    private void processGeneric(CSVRecord record, String source, List<Item> items)
    {
        var dateText = first(record, "Date", "date");
        var amount = CsvSupport.decimal(first(record, "Amount", "amount"));
        var description = first(record, "Description", "description");
        var currency = CsvSupport.cashCurrency(first(record, "Currency", "currency"));
        if (currency.isEmpty())
            currency = "EUR";
        var categoryText = first(record, "Category", "category");
        var id = first(record, "Id", "ID", "id");
        if (id.isEmpty())
            id = dateText + "-" + description + "-" + amount.toPlainString();

        var type = amount.signum() < 0 || categoryText.toLowerCase(Locale.ROOT).contains("expense")
                        ? AccountTransaction.Type.EXPENSE
                        : AccountTransaction.Type.INCOME;
        var category = type == AccountTransaction.Type.EXPENSE ? categoryOf(categoryText) : CashflowCategory.OTHER_INCOME;
        if (type == AccountTransaction.Type.EXPENSE)
            items.add(expense(CsvSupport.parseDateTime(dateText), currency, amount.abs(), id, description, category,
                            source));
        else
            items.add(cash(type, CsvSupport.parseDateTime(dateText), currency, amount.abs(), id, description, category,
                            source));
    }

    private Item expense(java.time.LocalDateTime date, String currency, BigDecimal amount, String id, String place,
                    CashflowCategory category, String source)
    {
        return cash(AccountTransaction.Type.EXPENSE, date, currency, amount, id, place, category, source);
    }

    private Item cash(AccountTransaction.Type type, java.time.LocalDateTime date, String currency, BigDecimal amount,
                    String id, String place, CashflowCategory category, String source)
    {
        var transaction = new AccountTransaction();
        transaction.setType(type);
        transaction.setDateTime(date);
        transaction.setCurrencyCode(currency.isEmpty() ? "EUR" : currency);
        transaction.setAmount(CsvSupport.money(amount));
        transaction.setNote(id + " | " + place + " | " + place);
        transaction.setSource(source);
        if (category != null)
            transaction.setCashflowCategory(category);
        return new TransactionItem(transaction);
    }

    private Item unsupported(java.time.LocalDateTime date, String currency, String id, String description, String source,
                    String type)
    {
        var item = cash(AccountTransaction.Type.DEPOSIT, date, currency, BigDecimal.ZERO, id, description, null, source);
        item.setFailureMessage(MessageFormat.format(Messages.CardCSVMsgUnsupportedType, type));
        return item;
    }

    static CashflowCategory categoryOf(String categoryText)
    {
        var text = categoryText == null ? "" : categoryText.toLowerCase(Locale.ROOT);
        var mcc = text.length() >= 4 && Character.isDigit(text.charAt(0)) ? text.substring(0, 4) : "";
        return switch (mcc)
        {
            case "5411", "5422", "5441", "5451", "5462", "5499" -> CashflowCategory.GROCERIES;
            case "5541", "5542" -> CashflowCategory.FUEL;
            case "5812", "5813", "5814" -> CashflowCategory.DINING;
            case "4111", "4121", "4131", "4789" -> CashflowCategory.TRANSPORT;
            case "5912", "8011", "8021", "8062", "8099" -> CashflowCategory.HEALTH;
            case "7832", "7922", "7994" -> CashflowCategory.ENTERTAINMENT;
            case "7011", "4511" -> CashflowCategory.TRAVEL;
            case "7997" -> CashflowCategory.GYM;
            case "4814", "4899" -> CashflowCategory.SUBSCRIPTIONS;
            case "6300" -> CashflowCategory.INSURANCE;
            case "8220", "8299" -> CashflowCategory.EDUCATION;
            case "5200", "5211", "5251", "5311", "5331", "5399", "5651", "5691", "5732", "5931", "5942" -> CashflowCategory.SHOPPING;
            default -> namedCategory(text);
        };
    }

    private static CashflowCategory namedCategory(String text)
    {
        if (text.contains("grocer"))
            return CashflowCategory.GROCERIES;
        if (text.contains("fuel") || text.contains("gas"))
            return CashflowCategory.FUEL;
        if (text.contains("gym"))
            return CashflowCategory.GYM;
        if (text.contains("restaurant") || text.contains("dining"))
            return CashflowCategory.DINING;
        return CashflowCategory.OTHER_EXPENSE;
    }

    private static String first(CSVRecord record, String... names)
    {
        for (var name : names)
        {
            var value = CsvSupport.field(record, name);
            if (!value.isEmpty())
                return value;
        }
        return "";
    }
}
