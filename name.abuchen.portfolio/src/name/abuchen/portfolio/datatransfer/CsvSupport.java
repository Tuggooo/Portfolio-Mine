package name.abuchen.portfolio.datatransfer;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import name.abuchen.portfolio.money.Values;

@SuppressWarnings("nls")
public final class CsvSupport
{
    private CsvSupport()
    {
    }

    public static String read(Extractor.InputFile inputFile) throws IOException
    {
        var content = Files.readString(inputFile.getFile().toPath(), StandardCharsets.UTF_8);
        if (content.startsWith("\uFEFF"))
            content = content.substring(1);
        return content;
    }

    public static CSVParser parse(String content, char delimiter) throws IOException
    {
        var format = CSVFormat.DEFAULT.builder() //
                        .setDelimiter(delimiter) //
                        .setHeader() //
                        .setSkipHeaderRecord(true) //
                        .setIgnoreEmptyLines(true) //
                        .setTrim(true) //
                        .get();
        return CSVParser.parse(new StringReader(content), format);
    }

    public static boolean hasHeaders(Map<String, Integer> headerMap, String... names)
    {
        if (headerMap == null)
            return false;
        for (var name : names)
        {
            if (!headerMap.containsKey(name))
                return false;
        }
        return true;
    }

    public static String field(CSVRecord record, String name)
    {
        if (!record.isMapped(name))
            return "";
        var value = record.get(name);
        return value == null ? "" : value.trim();
    }

    public static BigDecimal decimal(String value)
    {
        if (value == null || value.isBlank())
            return BigDecimal.ZERO;
        var cleaned = value.replace(",", "").replace(" ", "");
        var space = cleaned.indexOf(' ');
        if (space > 0)
            cleaned = cleaned.substring(0, space);
        if (cleaned.isEmpty() || "-".equals(cleaned))
            return BigDecimal.ZERO;
        return new BigDecimal(cleaned);
    }

    public static long money(BigDecimal value)
    {
        return value.abs().movePointRight(Values.Money.precision()).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    public static long shares(BigDecimal value)
    {
        return value.abs().movePointRight(Values.Share.precision()).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    public static LocalDateTime parseDateTime(String value)
    {
        if (value == null || value.isBlank())
            throw new IllegalArgumentException("Missing timestamp");

        var text = value.trim();
        try
        {
            return OffsetDateTime.parse(text).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        }
        catch (DateTimeParseException ignored)
        {
            // try the remaining formats
        }

        try
        {
            return LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        }
        catch (DateTimeParseException ignored)
        {
            // try a space-separated UTC stamp
        }

        if (text.endsWith(" UTC"))
        {
            return LocalDateTime.parse(text.substring(0, text.length() - 4),
                            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        }

        if (text.chars().allMatch(Character::isDigit))
        {
            var epoch = Long.parseLong(text);
            if (text.length() > 11)
                epoch = epoch / 1000;
            return LocalDateTime.ofInstant(Instant.ofEpochSecond(epoch), ZoneOffset.UTC);
        }

        throw new IllegalArgumentException("Unsupported timestamp: " + value);
    }

    public static String cashCurrency(String currency)
    {
        if (currency == null)
            return "";
        var code = currency.trim().toUpperCase();
        if ("USDT".equals(code) || "USDC".equals(code))
            return "USD";
        return code;
    }
}
