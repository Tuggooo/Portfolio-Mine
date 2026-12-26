package name.abuchen.portfolio.model;

import java.util.EnumMap;
import java.util.Map;

public final class MonthlyBudget
{
    private static final String PREFIX = "budget.";

    private MonthlyBudget()
    {
    }

    public static void set(Client client, CashflowCategory category, long amount)
    {
        if (amount <= 0)
            client.removeProperty(PREFIX + category.name());
        else
            client.setProperty(PREFIX + category.name(), Long.toString(amount));
    }

    public static long get(Client client, CashflowCategory category)
    {
        var value = client.getProperty(PREFIX + category.name());
        if (value == null || value.isBlank())
            return 0;
        try
        {
            return Long.parseLong(value);
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }

    public static Map<CashflowCategory, Long> all(Client client)
    {
        var budgets = new EnumMap<CashflowCategory, Long>(CashflowCategory.class);
        for (var category : CashflowCategory.expenseCategories())
            budgets.put(category, get(client, category));
        return budgets;
    }
}
