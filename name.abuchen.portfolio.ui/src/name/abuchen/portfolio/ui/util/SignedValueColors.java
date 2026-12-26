package name.abuchen.portfolio.ui.util;

import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.widgets.Label;

import name.abuchen.portfolio.money.Money;

public final class SignedValueColors
{
    private SignedValueColors()
    {
    }

    public static Color foreground(long amount)
    {
        if (amount == 0)
            return null;

        return amount > 0 ? ValueColorScheme.current().positiveForeground()
                        : ValueColorScheme.current().negativeForeground();
    }

    public static Color foreground(Money money)
    {
        return money == null ? null : foreground(money.getAmount());
    }

    public static void apply(Label label, long amount)
    {
        var color = foreground(amount);
        label.setForeground(color != null ? color : Colors.theme().defaultForeground());
    }

    public static void apply(Label label, Money money)
    {
        apply(label, money == null ? 0L : money.getAmount());
    }
}
