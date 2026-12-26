package name.abuchen.portfolio.ui.views;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.time.LocalDate;

import org.eclipse.jface.action.ToolBarManager;
import org.eclipse.jface.dialogs.InputDialog;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;

import name.abuchen.portfolio.model.Account;
import name.abuchen.portfolio.model.RecurringCash;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.SimpleAction;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

@SuppressWarnings("nls")
public class RecurringCashView extends AbstractFinanceView
{
    private TableViewer table;

    @Override
    protected String getDefaultTitle()
    {
        return Messages.LabelRecurringCash;
    }

    @Override
    protected void addButtons(ToolBarManager toolBar)
    {
        toolBar.add(new SimpleAction("Add rent", a -> add(RecurringCash.Kind.RENT)));
        toolBar.add(new SimpleAction("Add deposit", a -> add(RecurringCash.Kind.DEPOSIT)));
        toolBar.add(new SimpleAction(Messages.LabelRecurringBookDue, a -> {
            var booked = RecurringCash.bookDue(getClient(), LocalDate.now());
            if (booked > 0)
                markDirty();
            MessageDialog.openInformation(table.getControl().getShell(), Messages.LabelRecurringCash,
                            MessageFormat.format(Messages.MsgRecurringBooked, booked));
            notifyModelUpdated();
        }));
    }

    @Override
    protected Control createBody(Composite parent)
    {
        var container = new Composite(parent, SWT.NONE);
        var layout = new TableColumnLayout();
        container.setLayout(layout);
        table = new TableViewer(container, SWT.FULL_SELECTION);
        var helper = new ShowHideColumnHelper(RecurringCashView.class.getSimpleName(), getPreferenceStore(), table,
                        layout);

        add(helper, Messages.ColumnName, 120, schedule -> schedule.kind().name());
        add(helper, Messages.ColumnAccount, 180, schedule -> accountName(schedule.accountId()));
        add(helper, Messages.ColumnAmount, 100, schedule -> Values.Amount.format(schedule.amount()));
        add(helper, "Day", 60, schedule -> Integer.toString(schedule.day()));
        add(helper, Messages.ColumnDate, 110, schedule -> schedule.start().toString());
        add(helper, "Note", 180, RecurringCash.Schedule::note);

        helper.createColumns();
        table.getTable().setHeaderVisible(true);
        table.getTable().setLinesVisible(false);
        table.setContentProvider(ArrayContentProvider.getInstance());
        notifyModelUpdated();
        return container;
    }

    @Override
    public void notifyModelUpdated()
    {
        table.setInput(RecurringCash.list(getClient()));
    }

    private void add(RecurringCash.Kind kind)
    {
        var accountName = ask("Account", firstAccountName());
        if (accountName == null)
            return;
        var account = findAccount(accountName);
        if (account == null)
        {
            MessageDialog.openError(table.getControl().getShell(), Messages.LabelError, Messages.MsgErrorAccountNotExist);
            return;
        }

        var amountText = ask("Amount", "0");
        if (amountText == null)
            return;
        var dayText = ask("Day of month", "1");
        if (dayText == null)
            return;
        var startText = ask("Start date", LocalDate.now().withDayOfMonth(1).toString());
        if (startText == null)
            return;
        var note = ask("Note", kind == RecurringCash.Kind.RENT ? "Rent" : "Deposit");
        if (note == null)
            return;

        try
        {
            var amount = new BigDecimal(amountText.trim()).movePointRight(2).longValue();
            RecurringCash.add(getClient(), kind, account, amount, Integer.parseInt(dayText.trim()),
                            LocalDate.parse(startText.trim()), note);
            markDirty();
            notifyModelUpdated();
        }
        catch (RuntimeException e)
        {
            MessageDialog.openError(table.getControl().getShell(), Messages.LabelError, e.getMessage());
        }
    }

    private String ask(String title, String initial)
    {
        var dialog = new InputDialog(table.getControl().getShell(), title, title, initial, null);
        return dialog.open() == Window.OK ? dialog.getValue() : null;
    }

    private String firstAccountName()
    {
        return getClient().getAccounts().isEmpty() ? "" : getClient().getAccounts().get(0).getName();
    }

    private Account findAccount(String name)
    {
        for (var account : getClient().getAccounts())
        {
            if (name.equalsIgnoreCase(account.getName()))
                return account;
        }
        return null;
    }

    private String accountName(String uuid)
    {
        for (var account : getClient().getAccounts())
        {
            if (uuid.equals(account.getUUID()))
                return account.getName();
        }
        return uuid;
    }

    private static void add(ShowHideColumnHelper helper, String title, int width,
                    java.util.function.Function<RecurringCash.Schedule, String> text)
    {
        var column = new Column(title, SWT.LEFT, width);
        column.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return text.apply((RecurringCash.Schedule) element);
            }
        });
        column.setSorter(ColumnViewerSorter.createIgnoreCase(e -> text.apply((RecurringCash.Schedule) e)));
        helper.addColumn(column);
    }
}
