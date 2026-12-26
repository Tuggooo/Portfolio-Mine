package name.abuchen.portfolio.ui.views;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.IMenuListener;
import org.eclipse.jface.action.IMenuManager;
import org.eclipse.jface.action.Separator;
import org.eclipse.jface.action.ToolBarManager;
import org.eclipse.jface.dialogs.IInputValidator;
import org.eclipse.jface.dialogs.InputDialog;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.layout.GridLayoutFactory;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.resource.FontDescriptor;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.jface.resource.LocalResourceManager;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.ColumnPixelData;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.viewers.TableViewerColumn;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.TableColumn;

import name.abuchen.portfolio.model.Account;
import name.abuchen.portfolio.model.AccountTransaction;
import name.abuchen.portfolio.model.TransactionPair;
import name.abuchen.portfolio.money.CurrencyConverter;
import name.abuchen.portfolio.money.CurrencyConverterImpl;
import name.abuchen.portfolio.money.ExchangeRateProviderFactory;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.CashflowCollector;
import name.abuchen.portfolio.snapshot.CashflowCollector.MonthlyLine;
import name.abuchen.portfolio.snapshot.CashflowCollector.MonthlyReport;
import name.abuchen.portfolio.snapshot.CashflowCollector.PlaceTotal;
import name.abuchen.portfolio.ui.Images;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.dialogs.transactions.AccountTransactionDialog;
import name.abuchen.portfolio.ui.dialogs.transactions.OpenDialogAction;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.Colors;
import name.abuchen.portfolio.ui.util.DropDown;
import name.abuchen.portfolio.ui.util.SignedValueColors;
import name.abuchen.portfolio.ui.util.SimpleAction;
import name.abuchen.portfolio.ui.util.ValueColorScheme;
import name.abuchen.portfolio.ui.util.chart.BarChart;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

import jakarta.inject.Inject;

public class ExpensesIncomeView extends AbstractFinanceView
{
    private static final String KEY_YEAR = ExpensesIncomeView.class.getSimpleName() + "-year"; //$NON-NLS-1$
    private static final String KEY_REVERSE = ExpensesIncomeView.class.getSimpleName() + "-reverse"; //$NON-NLS-1$

    @Inject
    private ExchangeRateProviderFactory factory;

    private int startYear;
    private boolean columnsInReverseOrder;
    private MonthlyReport report;

    private Label incomeValue;
    private Label expensesValue;
    private Label realizedValue;
    private Label leveragedValue;
    private Label netValue;
    private CTabFolder folder;
    private TableViewer monthTable;
    private TableColumnLayout monthLayout;
    private TableViewer transactionTable;
    private BarChart categoryChart;
    private BarChart placeChart;
    private Color barColor;
    private Font boldFont;
    private DropDown yearDropDown;

    private final DateTimeFormatter monthFormatter = DateTimeFormatter.ofPattern("MMM yy"); //$NON-NLS-1$

    @Override
    protected String getDefaultTitle()
    {
        return Messages.LabelExpensesAndIncome;
    }

    @Override
    protected void addButtons(ToolBarManager manager)
    {
        manager.add(new SimpleAction(Messages.LabelAddIncome, a -> openTransaction(AccountTransaction.Type.INCOME)));
        manager.add(new SimpleAction(Messages.LabelAddDeposit, a -> openTransaction(AccountTransaction.Type.DEPOSIT)));
        manager.add(new SimpleAction(Messages.LabelAddExpense, a -> openTransaction(AccountTransaction.Type.EXPENSE)));
        manager.add(new SimpleAction(AccountTransaction.Type.REMOVAL.toString() + "...", //$NON-NLS-1$
                        a -> openTransaction(AccountTransaction.Type.REMOVAL)));

        if (startYear == 0)
            startYear = loadStartYear();
        yearDropDown = new StartYearDropDown();
        manager.add(yearDropDown);

        manager.add(new SimpleAction(Messages.LabelColumnsInReverseOrder, a -> {
            columnsInReverseOrder = !columnsInReverseOrder;
            getPreferenceStore().setValue(KEY_REVERSE, columnsInReverseOrder);
            rebuildMonthColumns();
        }));
    }

    @Override
    protected Control createBody(Composite parent)
    {
        startYear = loadStartYear();
        columnsInReverseOrder = getPreferenceStore().getBoolean(KEY_REVERSE);

        var resources = new LocalResourceManager(JFaceResources.getResources(), parent);
        boldFont = resources.create(FontDescriptor.createFrom(parent.getFont()).setStyle(SWT.BOLD));

        var container = new Composite(parent, SWT.NONE);
        GridLayoutFactory.fillDefaults().numColumns(1).applyTo(container);

        var summary = new Composite(container, SWT.NONE);
        GridLayoutFactory.fillDefaults().numColumns(10).spacing(12, 0).applyTo(summary);
        GridDataFactory.fillDefaults().grab(true, false).applyTo(summary);
        new Label(summary, SWT.NONE).setText(Messages.LabelIncome);
        incomeValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelExpenses);
        expensesValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelRealizedTrades);
        realizedValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelRealizedLeveragedTrades);
        leveragedValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelNet);
        netValue = new Label(summary, SWT.NONE);

        folder = new CTabFolder(container, SWT.BORDER);
        GridDataFactory.fillDefaults().grab(true, true).applyTo(folder);

        createMonthTab(folder);
        barColor = new Color(80, 200, 110);
        container.addDisposeListener(e -> barColor.dispose());
        createChartTab(folder, Messages.LabelExpensesByCategory, true);
        createChartTab(folder, Messages.LabelExpensesByPlace, false);
        createTransactionsTab(folder);
        folder.setSelection(0);

        notifyModelUpdated();
        return container;
    }

    private void createMonthTab(CTabFolder folder)
    {
        var container = new Composite(folder, SWT.NONE);
        monthLayout = new TableColumnLayout();
        container.setLayout(monthLayout);

        monthTable = new TableViewer(container, SWT.FULL_SELECTION);
        monthTable.getTable().setHeaderVisible(true);
        monthTable.getTable().setLinesVisible(false);
        monthTable.setContentProvider(ArrayContentProvider.getInstance());

        var item = new CTabItem(folder, SWT.NONE);
        item.setText(Messages.LabelExpensesAndIncomeByMonth);
        item.setImage(Images.VIEW_TABLE.image());
        item.setControl(container);
    }

    private void createTransactionsTab(CTabFolder folder)
    {
        var container = new Composite(folder, SWT.NONE);
        var layout = new TableColumnLayout();
        container.setLayout(layout);

        transactionTable = new TableViewer(container, SWT.FULL_SELECTION);
        var helper = new ShowHideColumnHelper(ExpensesIncomeView.class.getSimpleName() + "Transactions",
                        getPreferenceStore(), transactionTable, layout);

        var date = new Column(Messages.ColumnDate, SWT.LEFT, 110);
        date.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Date.format(tx(element).getDateTime().toLocalDate());
            }
        });
        date.setSorter(ColumnViewerSorter.create(e -> tx(e).getDateTime()));
        helper.addColumn(date);

        var account = new Column(Messages.ColumnAccount, SWT.LEFT, 140);
        account.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return pair(element).getOwner().toString();
            }
        });
        account.setSorter(ColumnViewerSorter.createIgnoreCase(e -> pair(e).getOwner().toString()));
        helper.addColumn(account);

        var type = new Column(Messages.ColumnTransactionType, SWT.LEFT, 110);
        type.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return tx(element).getType().toString();
            }
        });
        type.setSorter(ColumnViewerSorter.createIgnoreCase(e -> tx(e).getType().toString()));
        helper.addColumn(type);

        var txCategory = new Column(Messages.ColumnCashflowCategory, SWT.LEFT, 140);
        txCategory.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                var cashflowCategory = CashflowCollector.categoryOf(getClient(), (Account) pair(element).getOwner(),
                                tx(element));
                return cashflowCategory != null ? cashflowCategory.toString() : "";
            }
        });
        txCategory.setSorter(ColumnViewerSorter.createIgnoreCase(e -> {
            var cashflowCategory = CashflowCollector.categoryOf(getClient(), (Account) pair(e).getOwner(), tx(e));
            return cashflowCategory != null ? cashflowCategory.toString() : "";
        }));
        helper.addColumn(txCategory);

        var place = new Column(Messages.ColumnPlace, SWT.LEFT, 160);
        place.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return CashflowCollector.placeOf(tx(element));
            }
        });
        place.setSorter(ColumnViewerSorter.createIgnoreCase(e -> CashflowCollector.placeOf(tx(e))));
        helper.addColumn(place);

        var amount = new Column(Messages.ColumnAmount, SWT.RIGHT, 110);
        amount.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Money.format(tx(element).getMonetaryAmount());
            }

            @Override
            public Color getForeground(Object element)
            {
                return tx(element).getType().isDebit() ? ValueColorScheme.current().negativeForeground()
                                : ValueColorScheme.current().positiveForeground();
            }
        });
        amount.setSorter(ColumnViewerSorter.create(e -> tx(e).getMonetaryAmount()));
        helper.addColumn(amount);

        var note = new Column(Messages.ColumnNote, SWT.LEFT, 220);
        note.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                var value = tx(element).getNote();
                return value != null ? value : "";
            }
        });
        note.setSorter(ColumnViewerSorter.createIgnoreCase(e -> {
            var value = tx(e).getNote();
            return value != null ? value : "";
        }));
        helper.addColumn(note);
        helper.createColumns();
        transactionTable.getTable().setHeaderVisible(true);
        transactionTable.getTable().setLinesVisible(false);
        transactionTable.setContentProvider(ArrayContentProvider.getInstance());
        transactionTable.addDoubleClickListener(event -> editSelection());

        var item = new CTabItem(folder, SWT.NONE);
        item.setText(Messages.LabelTransactions);
        item.setImage(Images.VIEW_TABLE.image());
        item.setControl(container);
    }

    @Override
    public void notifyModelUpdated()
    {
        if (monthTable == null || monthTable.getTable().isDisposed())
            return;

        var converter = new CurrencyConverterImpl(factory, getClient().getBaseCurrency());
        report = CashflowCollector.collectMonthly(getClient(), converter, startYear);

        rebuildMonthColumns();
        transactionTable.setInput(report.transactions());
        updateCharts(converter);

        var currency = getClient().getBaseCurrency();
        var income = Money.of(currency, report.totalIncome().getSum());
        var expenses = Money.of(currency, report.totalExpenses().getSum());
        var realized = Money.of(currency, report.realizedTrades().getSum());
        var leveraged = Money.of(currency, report.realizedLeveragedTrades().getSum());
        var net = Money.of(currency, report.net().getSum());
        incomeValue.setText(Values.Money.format(income));
        expensesValue.setText(Values.Money.format(expenses));
        realizedValue.setText(Values.Money.format(realized));
        leveragedValue.setText(Values.Money.format(leveraged));
        netValue.setText(Values.Money.format(net));
        SignedValueColors.apply(incomeValue, income);
        expensesValue.setForeground(expenses.isZero() ? Colors.theme().defaultForeground()
                        : ValueColorScheme.current().negativeForeground());
        SignedValueColors.apply(realizedValue, realized);
        SignedValueColors.apply(leveragedValue, leveraged);
        SignedValueColors.apply(netValue, net);
        updateTitle(Messages.LabelExpensesAndIncome);
    }

    private void createChartTab(CTabFolder folder, String title, boolean byCategory)
    {
        var chart = new BarChart(folder, title);
        if (byCategory)
            categoryChart = chart;
        else
            placeChart = chart;

        var item = new CTabItem(folder, SWT.NONE);
        item.setText(title);
        item.setImage(Images.VIEW_BARCHART.image());
        item.setControl(chart);
    }

    private void updateCharts(CurrencyConverter converter)
    {
        if (categoryChart == null || categoryChart.isDisposed() || placeChart == null || placeChart.isDisposed())
            return;

        var categories = new ArrayList<String>();
        var categoryValues = new ArrayList<Double>();
        for (MonthlyLine line : report.lines())
        {
            if (line.getKind() != CashflowCollector.LineKind.EXPENSE_CATEGORY || line.getSum() == 0)
                continue;
            categories.add(line.getCategory().toString());
            categoryValues.add(line.getSum() / Values.Amount.divider());
        }
        fillChart(categoryChart, categories, categoryValues);

        var places = CashflowCollector.expensesByPlace(getClient(), converter, startYear);
        var placeLabels = new ArrayList<String>();
        var placeValues = new ArrayList<Double>();
        var other = 0L;
        for (var index = 0; index < places.size(); index++)
        {
            PlaceTotal total = places.get(index);
            if (index < 12 || places.size() <= 13)
            {
                placeLabels.add(total.place());
                placeValues.add(total.total().getAmount() / Values.Amount.divider());
            }
            else
            {
                other += total.total().getAmount();
            }
        }
        if (other > 0)
        {
            placeLabels.add(Messages.LabelOtherPlaces);
            placeValues.add(other / Values.Amount.divider());
        }
        fillChart(placeChart, placeLabels, placeValues);
    }

    private void fillChart(BarChart chart, List<String> labels, List<Double> values)
    {
        for (var series : chart.getSeriesSet().getSeries())
            chart.getSeriesSet().deleteSeries(series.getId());

        chart.setCategories(labels);
        var data = values.stream().mapToDouble(Double::doubleValue).toArray();
        chart.addSeries("expenses", Messages.LabelExpenses, data, barColor, true);
        chart.adjustRange();
    }

    private void rebuildMonthColumns()
    {
        if (monthTable == null || monthTable.getTable().isDisposed() || report == null)
            return;

        try
        {
            monthTable.getTable().setRedraw(false);
            var count = monthTable.getTable().getColumnCount();
            createMonthColumns();
            for (var ii = 0; ii < count; ii++)
                monthTable.getTable().getColumn(0).dispose();

            applyColumnOrder();
            monthTable.setInput(report.lines());
            for (TableColumn column : monthTable.getTable().getColumns())
                column.pack();
        }
        finally
        {
            monthTable.refresh();
            monthTable.getTable().setRedraw(true);
        }
    }

    private void createMonthColumns()
    {
        var category = new TableViewerColumn(monthTable, SWT.LEFT);
        category.getColumn().setText(Messages.ColumnCashflowCategory);
        category.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return labelOf((MonthlyLine) element);
            }

            @Override
            public Font getFont(Object element)
            {
                return ((MonthlyLine) element).isTotal() ? boldFont : null;
            }
        });
        monthLayout.setColumnData(category.getColumn(), new ColumnPixelData(180));

        var date = LocalDate.of(report.startYear(), Month.JANUARY, 1);
        for (var index = 0; index < report.noOfMonths(); index++)
        {
            createValueColumn(monthFormatter.format(date), index, false);
            date = date.plusMonths(1);
        }

        createValueColumn(Messages.ColumnSum, -1, true);

        var trailing = new TableViewerColumn(monthTable, SWT.LEFT);
        trailing.getColumn().setText(Messages.ColumnCashflowCategory);
        trailing.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return labelOf((MonthlyLine) element);
            }

            @Override
            public Font getFont(Object element)
            {
                return ((MonthlyLine) element).isTotal() ? boldFont : null;
            }
        });
        monthLayout.setColumnData(trailing.getColumn(), new ColumnPixelData(180));
    }

    private void createValueColumn(String title, int index, boolean sumColumn)
    {
        var column = new TableViewerColumn(monthTable, SWT.RIGHT);
        column.getColumn().setText(title);
        column.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                var line = (MonthlyLine) element;
                var value = sumColumn ? line.getSum() : line.getValue(index);
                return line.isTotal() ? Values.Amount.format(value) : Values.Amount.formatNonZero(value);
            }

            @Override
            public Font getFont(Object element)
            {
                return ((MonthlyLine) element).isTotal() ? boldFont : null;
            }

            @Override
            public Color getForeground(Object element)
            {
                var line = (MonthlyLine) element;
                var value = sumColumn ? line.getSum() : line.getValue(index);
                return colorFor(line, value);
            }
        });
        monthLayout.setColumnData(column.getColumn(), new ColumnPixelData(sumColumn ? 90 : 55));
    }

    private void applyColumnOrder()
    {
        List<Integer> order = new ArrayList<>();
        IntStream.range(0, monthTable.getTable().getColumnCount()).forEachOrdered(order::add);
        if (columnsInReverseOrder && order.size() > 2)
            Collections.reverse(order.subList(1, order.size() - 1));
        monthTable.getTable().setColumnOrder(order.stream().mapToInt(i -> i).toArray());
    }

    private Color colorFor(MonthlyLine line, long value)
    {
        if (value == 0)
            return null;

        return switch (line.getKind())
        {
            case EXPENSE_CATEGORY, TOTAL_EXPENSES -> ValueColorScheme.current().negativeForeground();
            case INCOME_CATEGORY, TOTAL_INCOME -> ValueColorScheme.current().positiveForeground();
            case REALIZED_TRADES, REALIZED_LEVERAGED_TRADES, NET -> SignedValueColors.foreground(value);
        };
    }

    private String labelOf(MonthlyLine line)
    {
        return switch (line.getKind())
        {
            case TOTAL_EXPENSES -> Messages.LabelTotalExpenses;
            case TOTAL_INCOME -> Messages.LabelTotalIncome;
            case REALIZED_TRADES -> Messages.LabelRealizedTrades;
            case REALIZED_LEVERAGED_TRADES -> Messages.LabelRealizedLeveragedTrades;
            case NET -> Messages.LabelNet;
            case EXPENSE_CATEGORY, INCOME_CATEGORY -> line.getCategory().toString();
        };
    }

    private void openTransaction(AccountTransaction.Type type)
    {
        new OpenDialogAction(this, type.toString() + "...") //
                        .type(AccountTransactionDialog.class) //
                        .parameters(type) //
                        .run();
        notifyModelUpdated();
    }

    private void editSelection()
    {
        var selection = (IStructuredSelection) transactionTable.getSelection();
        if (selection.isEmpty())
            return;

        var pair = pair(selection.getFirstElement());
        var transaction = pair.getTransaction();

        new OpenDialogAction(this, Messages.MenuEditTransaction) //
                        .type(AccountTransactionDialog.class,
                                        d -> d.setTransaction((Account) pair.getOwner(), transaction)) //
                        .parameters(transaction.getType()) //
                        .run();
        notifyModelUpdated();
    }

    private int loadStartYear()
    {
        var now = LocalDate.now().getYear();
        var year = getPreferenceStore().getInt(KEY_YEAR);
        if (year < 1900 || year > now)
            year = now - 2;
        return year;
    }

    private void updateStartYear(int year)
    {
        startYear = year;
        getPreferenceStore().setValue(KEY_YEAR, year);
        if (yearDropDown != null)
            yearDropDown.setLabel(Messages.LabelSelectYearSince + " " + year); //$NON-NLS-1$
        notifyModelUpdated();
    }

    @SuppressWarnings("unchecked")
    private static TransactionPair<AccountTransaction> pair(Object element)
    {
        return (TransactionPair<AccountTransaction>) element;
    }

    private static AccountTransaction tx(Object element)
    {
        return pair(element).getTransaction();
    }

    private final class StartYearDropDown extends DropDown implements IMenuListener
    {
        private StartYearDropDown()
        {
            super(Messages.LabelSelectYearSince + " " + startYear); //$NON-NLS-1$
            setMenuListener(this);
        }

        @Override
        public void menuAboutToShow(IMenuManager manager)
        {
            int now = LocalDate.now().getYear();
            for (int ii = 0; ii < 10; ii++)
            {
                int year = now - ii;
                Action action = new Action(String.valueOf(year))
                {
                    @Override
                    public void run()
                    {
                        updateStartYear(year);
                    }
                };
                action.setChecked(year == startYear);
                manager.add(action);
            }

            manager.add(new Separator());
            manager.add(new SimpleAction(Messages.LabelSelectYear, a -> {
                IInputValidator validator = newText -> {
                    try
                    {
                        int year = Integer.parseInt(newText);
                        return year >= 1900 && year <= now ? null
                                        : MessageFormat.format(Messages.MsgErrorDividendsYearBetween1900AndNow,
                                                        String.valueOf(now));
                    }
                    catch (NumberFormatException nfe)
                    {
                        return MessageFormat.format(Messages.MsgErrorDividendsYearBetween1900AndNow,
                                        String.valueOf(now));
                    }
                };

                InputDialog dialog = new InputDialog(Display.getDefault().getActiveShell(), Messages.LabelYear,
                                Messages.LabelExpensesAndIncomeSelectStartYear, String.valueOf(startYear), validator);

                if (dialog.open() == InputDialog.OK)
                    updateStartYear(Integer.parseInt(dialog.getValue()));
            }));
        }
    }
}
