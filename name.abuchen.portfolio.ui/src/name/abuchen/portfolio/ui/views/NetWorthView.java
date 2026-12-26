package name.abuchen.portfolio.ui.views;

import java.time.LocalDate;

import jakarta.inject.Inject;

import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.layout.GridLayoutFactory;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;

import name.abuchen.portfolio.money.CurrencyConverterImpl;
import name.abuchen.portfolio.money.ExchangeRateProviderFactory;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.ClientSnapshot;
import name.abuchen.portfolio.snapshot.NetWorthCollector;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.SignedValueColors;
import name.abuchen.portfolio.ui.util.swt.ThemeChrome;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

public class NetWorthView extends AbstractFinanceView
{
    @Inject
    private ExchangeRateProviderFactory factory;

    private Label cashValue;
    private Label securitiesValue;
    private Label totalValue;
    private TableViewer table;

    @Override
    protected String getDefaultTitle()
    {
        return Messages.LabelNetWorth;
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
        new Label(summary, SWT.NONE).setText(Messages.LabelNetWorthCash);
        cashValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelNetWorthSecurities);
        securitiesValue = new Label(summary, SWT.NONE);
        new Label(summary, SWT.NONE).setText(Messages.LabelNetWorth);
        totalValue = new Label(summary, SWT.NONE);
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
        var helper = new ShowHideColumnHelper(NetWorthView.class.getSimpleName(), getPreferenceStore(), table, layout);

        var name = new Column(Messages.ColumnName, SWT.LEFT, 240);
        name.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return ((Line) element).name;
            }
        });
        name.setSorter(ColumnViewerSorter.createIgnoreCase(e -> ((Line) e).name));
        helper.addColumn(name);

        var amount = new Column(Messages.ColumnAmount, SWT.RIGHT, 140);
        amount.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Money.format(((Line) element).amount);
            }

            @Override
            public Color getForeground(Object element)
            {
                return SignedValueColors.foreground(((Line) element).amount);
            }
        });
        amount.setSorter(ColumnViewerSorter.create(e -> ((Line) e).amount));
        helper.addColumn(amount);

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
        var snapshot = ClientSnapshot.create(getClient(), converter, LocalDate.now());
        var worth = NetWorthCollector.collect(snapshot);
        cashValue.setText(Values.Money.format(worth.cash()));
        securitiesValue.setText(Values.Money.format(worth.securities()));
        totalValue.setText(Values.Money.format(worth.total()));
        SignedValueColors.apply(cashValue, worth.cash());
        SignedValueColors.apply(securitiesValue, worth.securities());
        SignedValueColors.apply(totalValue, worth.total());

        var lines = new java.util.ArrayList<Line>();
        for (var account : snapshot.getAccounts())
            lines.add(new Line(account.getAccount().getName(), account.getFunds()));
        for (var position : snapshot.getJointPortfolio().getPositions())
            lines.add(new Line(position.getInvestmentVehicle().getName(), position.calculateValue()));
        table.setInput(lines);
    }

    private record Line(String name, name.abuchen.portfolio.money.Money amount)
    {
    }
}
