package name.abuchen.portfolio.ui.views;

import jakarta.inject.Inject;

import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.layout.GridLayoutFactory;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;

import name.abuchen.portfolio.money.CurrencyConverterImpl;
import name.abuchen.portfolio.money.ExchangeRateProviderFactory;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.FundingReport;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.Colors;
import name.abuchen.portfolio.ui.util.SignedValueColors;
import name.abuchen.portfolio.ui.util.ValueColorScheme;
import name.abuchen.portfolio.ui.util.swt.ThemeChrome;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

public class FundingReportView extends AbstractFinanceView
{
    @Inject
    private ExchangeRateProviderFactory factory;

    private Label receivedValue;
    private Label paidValue;
    private Label netValue;
    private TableViewer table;

    @Override
    protected String getDefaultTitle()
    {
        return Messages.LabelFundingAndInterest;
    }

    @Override
    protected Control createBody(Composite parent)
    {
        var container = new Composite(parent, SWT.NONE);
        container.setBackground(ThemeChrome.pageBackground());
        GridLayoutFactory.fillDefaults().margins(12, 10).spacing(12, 12).applyTo(container);
        var summary = new Composite(container, SWT.NONE);
        GridLayoutFactory.fillDefaults().numColumns(6).margins(16, 12).spacing(16, 0).applyTo(summary);
        GridDataFactory.fillDefaults().grab(true, false).applyTo(summary);
        new Label(summary, SWT.NONE).setText(Messages.LabelFundingReceived);
        receivedValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelFundingPaid);
        paidValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelNet);
        netValue = new Label(summary, SWT.NONE);
        ThemeChrome.decorateCard(summary);
        for (var child : summary.getChildren())
            child.setBackground(summary.getBackground());

        var tableHost = new Composite(container, SWT.NONE);
        GridDataFactory.fillDefaults().grab(true, true).applyTo(tableHost);
        GridLayoutFactory.fillDefaults().margins(10, 8).applyTo(tableHost);
        ThemeChrome.decorateCard(tableHost);
        var tableInner = new Composite(tableHost, SWT.NONE);
        tableInner.setBackground(ThemeChrome.cardBackground());
        GridDataFactory.fillDefaults().grab(true, true).applyTo(tableInner);
        var layout = new TableColumnLayout();
        tableInner.setLayout(layout);
        table = new TableViewer(tableInner, SWT.FULL_SELECTION);
        var helper = new ShowHideColumnHelper(FundingReportView.class.getSimpleName(), getPreferenceStore(), table,
                        layout);

        var month = new Column(Messages.ColumnDate, SWT.LEFT, 120);
        month.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return ((FundingReport.MonthLine) element).month().toString();
            }
        });
        month.setSorter(ColumnViewerSorter.create(e -> ((FundingReport.MonthLine) e).month()));
        helper.addColumn(month);

        addMoney(helper, Messages.LabelFundingReceived, line -> line.received(), false);
        addMoney(helper, Messages.LabelFundingPaid, line -> line.paid(), true);
        addMoney(helper, Messages.LabelNet, line -> line.net(), false);

        helper.createColumns();
        table.getTable().setHeaderVisible(true);
        table.getTable().setLinesVisible(false);
        ThemeChrome.apply(table.getTable());
        table.setContentProvider(ArrayContentProvider.getInstance());
        notifyModelUpdated();
        return container;
    }

    @Override
    public void notifyModelUpdated()
    {
        var converter = new CurrencyConverterImpl(factory, getClient().getBaseCurrency());
        var report = FundingReport.collect(getClient(), converter);
        receivedValue.setText(Values.Money.format(report.received()));
        paidValue.setText(Values.Money.format(report.paid()));
        netValue.setText(Values.Money.format(report.net()));
        SignedValueColors.apply(receivedValue, report.received());
        paidValue.setForeground(report.paid().isZero() ? Colors.theme().defaultForeground()
                        : ValueColorScheme.current().negativeForeground());
        SignedValueColors.apply(netValue, report.net());
        table.setInput(report.months());
    }

    private static void addMoney(ShowHideColumnHelper helper, String title,
                    java.util.function.Function<FundingReport.MonthLine, name.abuchen.portfolio.money.Money> value,
                    boolean outflow)
    {
        var column = new Column(title, SWT.RIGHT, 120);
        column.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Money.format(value.apply((FundingReport.MonthLine) element));
            }

            @Override
            public org.eclipse.swt.graphics.Color getForeground(Object element)
            {
                var money = value.apply((FundingReport.MonthLine) element);
                if (money == null || money.isZero())
                    return null;
                if (outflow)
                    return ValueColorScheme.current().negativeForeground();
                return SignedValueColors.foreground(money);
            }
        });
        column.setSorter(ColumnViewerSorter.create(e -> value.apply((FundingReport.MonthLine) e)));
        helper.addColumn(column);
    }
}
