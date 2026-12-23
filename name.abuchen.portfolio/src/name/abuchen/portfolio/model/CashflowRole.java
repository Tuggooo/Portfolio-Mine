package name.abuchen.portfolio.model;

import java.util.HashSet;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;

public enum CashflowRole
{
    INCOME, HOLDING, SPENDING;

    private static final ResourceBundle RESOURCES = ResourceBundle.getBundle("name.abuchen.portfolio.model.labels"); //$NON-NLS-1$

    public static CashflowRole parse(String value)
    {
        if (value == null || value.isBlank())
            return HOLDING;

        try
        {
            return CashflowRole.valueOf(value);
        }
        catch (IllegalArgumentException ignore)
        {
            return HOLDING;
        }
    }

    public static void suggestDefaults(Client client)
    {
        var portfolioCash = new HashSet<Account>();
        for (Portfolio portfolio : client.getPortfolios())
        {
            if (portfolio.getReferenceAccount() != null)
                portfolioCash.add(portfolio.getReferenceAccount());
        }

        for (Account account : client.getAccounts())
        {
            var updatedAt = account.getUpdatedAt();
            account.setCashflowRole(suggest(account, portfolioCash));
            account.setUpdatedAt(updatedAt);
        }
    }

    static CashflowRole suggest(Account account, Set<Account> portfolioCash)
    {
        if (portfolioCash.contains(account))
            return HOLDING;

        var name = account.getName() == null ? "" : account.getName().toLowerCase(Locale.ROOT);
        if (name.contains("ether.fi") || name.equals("cash"))
            return HOLDING;

        var hasDeposit = false;
        var hasRent = false;
        var hasExpenseRemoval = false;
        var monthlyDeposit = false;

        for (AccountTransaction transaction : account.getTransactions())
        {
            if (transaction.getType() == AccountTransaction.Type.DEPOSIT)
            {
                hasDeposit = true;
                var note = transaction.getNote();
                if (note != null && note.toLowerCase(Locale.ROOT).contains("monthly deposit"))
                    monthlyDeposit = true;
            }
            else if (transaction.getType() == AccountTransaction.Type.RENT)
            {
                hasRent = true;
            }
            else if (transaction.getType() == AccountTransaction.Type.REMOVAL
                            || transaction.getType() == AccountTransaction.Type.EXPENSE)
            {
                var category = CashflowCategory.parse(transaction.getCategory());
                if (category != null && category.isExpense())
                    hasExpenseRemoval = true;
            }
        }

        if (hasExpenseRemoval && !hasDeposit)
            return SPENDING;
        if (hasDeposit && (hasRent || monthlyDeposit || name.contains("bank")))
            return INCOME;
        return HOLDING;
    }

    @Override
    public String toString()
    {
        return RESOURCES.getString("cashflowRole." + name()); //$NON-NLS-1$
    }
}
