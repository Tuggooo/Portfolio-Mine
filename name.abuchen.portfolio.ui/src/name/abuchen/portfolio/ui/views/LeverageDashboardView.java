package name.abuchen.portfolio.ui.views;

import jakarta.inject.Inject;

import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;

import name.abuchen.portfolio.model.Leverage;
import name.abuchen.portfolio.money.CurrencyConverterImpl;
import name.abuchen.portfolio.money.ExchangeRateProviderFactory;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.LeverageCollector;
import name.abuchen.portfolio.snapshot.trades.Trade;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.SignedValueColors;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

@SuppressWarnings("nls")
public class LeverageDashboardView extends AbstractFinanceView
{
    @Inject
    private ExchangeRateProviderFactory factory;

    private TableViewer table;

    @Override
    protected String getDefaultTitle()
    {
        return Messages.LabelLeverageDashboard;
    }

    @Override
    protected Control createBody(Composite parent)
    {
        var container = new Composite(parent, SWT.NONE);
        var layout = new TableColumnLayout();
        container.setLayout(layout);
        table = new TableViewer(container, SWT.FULL_SELECTION);
        var helper = new ShowHideColumnHelper(LeverageDashboardView.class.getSimpleName(), getPreferenceStore(), table,
                        layout);

        add(helper, Messages.ColumnSecurity, 200, trade -> trade.getSecurity().getName());
        add(helper, Messages.ColumnPortfolio, 160, trade -> trade.getPortfolio().getName());
        add(helper, "Leverage", 80, trade -> Leverage.format(trade.getLeverageHundredths()));
        add(helper, "Margin", 110, trade -> trade.getMargin() == null ? "" : Values.Money.format(trade.getMargin()));
        add(helper, "Exposure", 110,
                        trade -> trade.getExposure() == null ? "" : Values.Money.format(trade.getExposure()));
        var net = new Column(Messages.LabelNet, SWT.RIGHT, 110);
        net.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Money.format(((Trade) element).getProfitLoss());
            }

            @Override
            public org.eclipse.swt.graphics.Color getForeground(Object element)
            {
                return SignedValueColors.foreground(((Trade) element).getProfitLoss());
            }
        });
        net.setSorter(ColumnViewerSorter.create(e -> ((Trade) e).getProfitLoss()));
        helper.addColumn(net);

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
        var converter = new CurrencyConverterImpl(factory, getClient().getBaseCurrency());
        var trades = LeverageCollector.openLeveragedTrades(getClient(), converter);
        table.setInput(trades);
        updateTitle(Messages.LabelLeverageDashboard + " (" + trades.size() + ")");
    }

    private static void add(ShowHideColumnHelper helper, String title, int width,
                    java.util.function.Function<Trade, String> text)
    {
        var column = new Column(title, SWT.LEFT, width);
        column.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return text.apply((Trade) element);
            }
        });
        column.setSorter(ColumnViewerSorter.createIgnoreCase(e -> text.apply((Trade) e)));
        helper.addColumn(column);
    }
}
