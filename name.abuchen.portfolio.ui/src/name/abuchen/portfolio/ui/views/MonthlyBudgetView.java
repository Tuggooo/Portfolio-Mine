package name.abuchen.portfolio.ui.views;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import jakarta.inject.Inject;

import org.eclipse.jface.action.ToolBarManager;
import org.eclipse.jface.dialogs.InputDialog;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.DoubleClickEvent;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;

import name.abuchen.portfolio.model.CashflowCategory;
import name.abuchen.portfolio.model.MonthlyBudget;
import name.abuchen.portfolio.money.CurrencyConverterImpl;
import name.abuchen.portfolio.money.CurrencyUnit;
import name.abuchen.portfolio.money.ExchangeRateProviderFactory;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.CashflowCollector;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.SignedValueColors;
import name.abuchen.portfolio.ui.util.ValueColorScheme;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

public class MonthlyBudgetView extends AbstractFinanceView
{
    @Inject
    private ExchangeRateProviderFactory factory;

    private TableViewer table;

    @Override
    protected String getDefaultTitle()
    {
        return Messages.LabelMonthlyBudget;
    }

    @Override
    protected void addButtons(ToolBarManager toolBar)
    {
        toolBar.add(new name.abuchen.portfolio.ui.util.SimpleAction(Messages.LabelBudget, a -> editSelected()));
    }

    @Override
    protected Control createBody(Composite parent)
    {
        var container = new Composite(parent, SWT.NONE);
        var layout = new TableColumnLayout();
        container.setLayout(layout);
        table = new TableViewer(container, SWT.FULL_SELECTION);
        var helper = new ShowHideColumnHelper(MonthlyBudgetView.class.getSimpleName(), getPreferenceStore(), table,
                        layout);

        var category = new Column(Messages.ColumnName, SWT.LEFT, 180);
        category.setLabelProvider(text(line -> line.category.toString()));
        category.setSorter(ColumnViewerSorter.createIgnoreCase(e -> ((Line) e).category.toString()));
        helper.addColumn(category);
        helper.addColumn(moneyColumn(Messages.LabelBudget, line -> line.budget, false));
        helper.addColumn(moneyColumn(Messages.LabelBudgetSpent, line -> line.spent, true));
        helper.addColumn(moneyColumn(Messages.LabelBudgetRemaining, line -> line.remaining, false));
        helper.createColumns();

        table.getTable().setHeaderVisible(true);
        table.getTable().setLinesVisible(false);
        table.setContentProvider(ArrayContentProvider.getInstance());
        table.addDoubleClickListener(this::onDoubleClick);
        notifyModelUpdated();
        return container;
    }

    @Override
    public void notifyModelUpdated()
    {
        var converter = new CurrencyConverterImpl(factory, getClient().getBaseCurrency());
        var report = CashflowCollector.collectMonthly(getClient(), converter, LocalDate.now().getYear());
        var monthIndex = monthIndex(report);
        var lines = new java.util.ArrayList<Line>();
        for (var category : CashflowCategory.expenseCategories())
        {
            var budget = MonthlyBudget.get(getClient(), category);
            var monthly = report.lineFor(category);
            var spent = monthly == null || monthIndex < 0 ? 0 : monthly.getValue(monthIndex);
            lines.add(new Line(category, budget, spent, budget - spent));
        }
        table.setInput(lines);
    }

    private void onDoubleClick(DoubleClickEvent event)
    {
        editSelected();
    }

    private void editSelected()
    {
        var selection = (IStructuredSelection) table.getSelection();
        if (selection.isEmpty())
            return;
        var line = (Line) selection.getFirstElement();
        var dialog = new InputDialog(table.getControl().getShell(), Messages.LabelBudget, line.category.toString(),
                        BigDecimal.valueOf(line.budget, 2).toPlainString(), null);
        if (dialog.open() != Window.OK)
            return;
        try
        {
            var amount = new BigDecimal(dialog.getValue().trim()).movePointRight(2).longValue();
            MonthlyBudget.set(getClient(), line.category, amount);
            markDirty();
            notifyModelUpdated();
        }
        catch (NumberFormatException ignored)
        {
            // Keep the previous budget when the entered amount is not a number.
        }
    }

    private static int monthIndex(CashflowCollector.MonthlyReport report)
    {
        var start = YearMonth.of(report.startYear(), 1);
        var current = YearMonth.now();
        var index = (current.getYear() - start.getYear()) * 12 + current.getMonthValue() - 1;
        return index >= 0 && index < report.noOfMonths() ? index : -1;
    }

    private static Column moneyColumn(String title, java.util.function.ToLongFunction<Line> value, boolean outflow)
    {
        var column = new Column(title, SWT.RIGHT, 120);
        column.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Money.format(Money.of(CurrencyUnit.EUR, value.applyAsLong((Line) element)));
            }

            @Override
            public org.eclipse.swt.graphics.Color getForeground(Object element)
            {
                var amount = value.applyAsLong((Line) element);
                if (amount == 0)
                    return null;
                if (outflow)
                    return ValueColorScheme.current().negativeForeground();
                return SignedValueColors.foreground(amount);
            }
        });
        column.setSorter(ColumnViewerSorter.create(e -> value.applyAsLong((Line) e)));
        return column;
    }

    private static ColumnLabelProvider text(java.util.function.Function<Line, String> value)
    {
        return new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return value.apply((Line) element);
            }
        };
    }

    private record Line(CashflowCategory category, long budget, long spent, long remaining)
    {
    }
}
