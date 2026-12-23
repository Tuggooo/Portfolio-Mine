package name.abuchen.portfolio.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Leverage is stored in hundredths, so 10.00x is 1000. Values up to 1.00x are
 * treated as an ordinary unleveraged position.
 */
public final class Leverage
{
    public static final int ONE = 100;
    public static final int MAX = 10_000;
    public static final int CFD_DEFAULT = 1_000;

    private Leverage()
    {
    }

    public static boolean isLeveraged(int hundredths)
    {
        return hundredths > ONE;
    }

    public static int clamp(int hundredths)
    {
        if (hundredths <= ONE)
            return 0;
        return Math.min(hundredths, MAX);
    }

    public static long marginFromNotional(long notional, int hundredths)
    {
        if (!isLeveraged(hundredths) || notional == 0)
            return 0;
        return BigDecimal.valueOf(notional).multiply(BigDecimal.valueOf(ONE))
                        .divide(BigDecimal.valueOf(hundredths), 0, RoundingMode.HALF_UP).longValue();
    }

    public static long exposureFromMargin(long margin, int hundredths)
    {
        if (!isLeveraged(hundredths) || margin == 0)
            return 0;
        return BigDecimal.valueOf(margin).multiply(BigDecimal.valueOf(hundredths))
                        .divide(BigDecimal.valueOf(ONE), 0, RoundingMode.HALF_UP).longValue();
    }

    public static String format(int hundredths)
    {
        if (!isLeveraged(hundredths))
            return ""; //$NON-NLS-1$

        var format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT)); //$NON-NLS-1$
        return format.format(hundredths / (double) ONE) + "x"; //$NON-NLS-1$
    }

    public static int parseHundredths(String text)
    {
        if (text == null)
            return 0;

        var cleaned = text.trim().toLowerCase(Locale.ROOT).replace("x", "").replace(",", "."); //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$ //$NON-NLS-4$
        if (cleaned.isEmpty())
            return 0;

        try
        {
            var value = new BigDecimal(cleaned);
            return clamp(value.multiply(BigDecimal.valueOf(ONE)).setScale(0, RoundingMode.HALF_UP).intValue());
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }

    public static void suggestCfdDefaults(Client client)
    {
        for (Portfolio portfolio : client.getPortfolios())
        {
            if (portfolio.getDefaultLeverageHundredths() > ONE)
                continue;

            var name = portfolio.getName();
            if (name != null && name.toLowerCase(Locale.ROOT).contains("cfd")) //$NON-NLS-1$
            {
                var updatedAt = portfolio.getUpdatedAt();
                portfolio.setDefaultLeverageHundredths(CFD_DEFAULT);
                portfolio.setUpdatedAt(updatedAt);
            }
        }
    }
}
