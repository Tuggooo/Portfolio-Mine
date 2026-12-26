package name.abuchen.portfolio.ui.views;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import jakarta.inject.Inject;

import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.layout.GridLayoutFactory;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.resource.FontDescriptor;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.jface.resource.LocalResourceManager;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.ColumnPixelData;
import org.eclipse.jface.viewers.ColumnWeightData;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.events.MouseTrackAdapter;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;

import name.abuchen.portfolio.money.CurrencyConverterImpl;
import name.abuchen.portfolio.money.ExchangeRateProviderFactory;
import name.abuchen.portfolio.money.Money;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.PerformanceOverviewCollector;
import name.abuchen.portfolio.snapshot.PerformanceOverviewCollector.ChartPoint;
import name.abuchen.portfolio.snapshot.PerformanceOverviewCollector.Holding;
import name.abuchen.portfolio.snapshot.PerformanceOverviewCollector.Overview;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.UIConstants;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.Colors;
import name.abuchen.portfolio.ui.util.SignedValueColors;
import name.abuchen.portfolio.ui.util.ValueColorScheme;
import name.abuchen.portfolio.ui.util.swt.ThemeChrome;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

public class PerformanceOverviewView extends AbstractFinanceView
{
    @Inject
    private ExchangeRateProviderFactory factory;

    private Label totalValue;
    private Label totalDelta;
    private Label cashTitle;
    private Label cashValue;
    private Label investmentsValue;
    private Label highlightTitle;
    private Label highlightValue;
    private Label chartPeriod;
    private Label chartChange;
    private Canvas chart;
    private TableViewer table;
    private List<ChartPoint> chartValues = List.of();
    private int hoverIndex = -1;
    private int[] chartX = new int[0];
    private int[] chartY = new int[0];
    private Font kpiFont;
    private final DateTimeFormatter monthFormat = DateTimeFormatter.ofPattern("MMM yy", Locale.getDefault()); //$NON-NLS-1$
    private final DateTimeFormatter dayFormat = DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);

    @Override
    protected String getDefaultTitle()
    {
        return Messages.ClientEditorLabelPerformance;
    }

    @Override
    protected Control createBody(Composite parent)
    {
        var container = new Composite(parent, SWT.NONE);
        container.setData(UIConstants.CSS.CLASS_NAME, "overview-page"); //$NON-NLS-1$
        container.setBackground(pageBackground());
        GridLayoutFactory.fillDefaults().margins(16, 12).spacing(14, 14).applyTo(container);

        var resources = new LocalResourceManager(JFaceResources.getResources(), container);
        kpiFont = resources.create(FontDescriptor.createFrom(container.getFont()).setHeight(24).setStyle(SWT.BOLD));

        var cards = new Composite(container, SWT.NONE);
        cards.setData(UIConstants.CSS.CLASS_NAME, "overview-page"); //$NON-NLS-1$
        cards.setBackground(container.getBackground());
        GridLayoutFactory.fillDefaults().numColumns(4).equalWidth(true).spacing(12, 0).applyTo(cards);
        GridDataFactory.fillDefaults().grab(true, false).applyTo(cards);

        var totalCard = createCard(cards, Messages.LabelPerformanceOverviewTotalAssets);
        totalValue = totalCard.value;
        totalDelta = totalCard.delta;

        var cashCard = createCard(cards, Messages.LabelNetWorthCash);
        cashTitle = cashCard.title;
        cashValue = cashCard.value;

        var investmentsCard = createCard(cards, Messages.LabelPerformanceOverviewInvestments);
        investmentsValue = investmentsCard.value;

        var highlightCard = createCard(cards, Messages.LabelPerformanceOverviewInvestments);
        highlightTitle = highlightCard.title;
        highlightValue = highlightCard.value;

        var chartCard = new Composite(container, SWT.NONE);
        chartCard.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        chartCard.setBackground(cardBackground());
        GridLayoutFactory.fillDefaults().margins(16, 12).spacing(8, 8).applyTo(chartCard);
        GridDataFactory.fillDefaults().grab(true, false).hint(SWT.DEFAULT, 340).applyTo(chartCard);
        ThemeChrome.decorateCard(chartCard);

        var chartHeader = new Composite(chartCard, SWT.NONE);
        chartHeader.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        chartHeader.setBackground(chartCard.getBackground());
        GridLayoutFactory.fillDefaults().numColumns(2).applyTo(chartHeader);
        GridDataFactory.fillDefaults().grab(true, false).applyTo(chartHeader);

        var chartTitle = new Label(chartHeader, SWT.NONE);
        chartTitle.setText(Messages.LabelPerformanceOverviewChartTitle);
        chartTitle.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        chartTitle.setBackground(chartCard.getBackground());
        chartTitle.setForeground(Colors.theme().defaultForeground());

        chartChange = new Label(chartHeader, SWT.RIGHT);
        chartChange.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        chartChange.setBackground(chartCard.getBackground());
        GridDataFactory.fillDefaults().grab(true, false).align(SWT.END, SWT.CENTER).applyTo(chartChange);

        chartPeriod = new Label(chartCard, SWT.NONE);
        chartPeriod.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        chartPeriod.setBackground(chartCard.getBackground());
        chartPeriod.setForeground(Colors.theme().grayForeground());

        chart = new Canvas(chartCard, SWT.DOUBLE_BUFFERED);
        chart.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        chart.setBackground(chartCard.getBackground());
        GridDataFactory.fillDefaults().grab(true, true).applyTo(chart);
        chart.addPaintListener(e -> paintChart(e.gc, chart.getClientArea().width, chart.getClientArea().height));
        chart.addMouseMoveListener(e -> updateHover(e.x));
        chart.addMouseTrackListener(new MouseTrackAdapter()
        {
            @Override
            public void mouseExit(MouseEvent e)
            {
                if (hoverIndex != -1)
                {
                    hoverIndex = -1;
                    chart.redraw();
                }
            }
        });

        var tableHost = new Composite(container, SWT.NONE);
        tableHost.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        tableHost.setBackground(cardBackground());
        GridDataFactory.fillDefaults().grab(true, true).applyTo(tableHost);
        GridLayoutFactory.fillDefaults().margins(10, 8).applyTo(tableHost);
        ThemeChrome.decorateCard(tableHost);
        var tableInner = new Composite(tableHost, SWT.NONE);
        tableInner.setBackground(cardBackground());
        GridDataFactory.fillDefaults().grab(true, true).applyTo(tableInner);
        var layout = new TableColumnLayout();
        tableInner.setLayout(layout);
        table = new TableViewer(tableInner, SWT.FULL_SELECTION);
        var helper = new ShowHideColumnHelper(PerformanceOverviewView.class.getSimpleName(), getPreferenceStore(), table,
                        layout);

        var name = new Column(Messages.ColumnName, SWT.LEFT, 320);
        name.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return ((Holding) element).name();
            }
        });
        name.setSorter(ColumnViewerSorter.createIgnoreCase(e -> ((Holding) e).name()));
        helper.addColumn(name);

        var value = new Column(Messages.ColumnMarketValue, SWT.RIGHT, 160);
        value.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Money.format(((Holding) element).value());
            }

            @Override
            public Color getForeground(Object element)
            {
                return SignedValueColors.foreground(((Holding) element).value());
            }
        });
        value.setSorter(ColumnViewerSorter.create(e -> ((Holding) e).value()));
        helper.addColumn(value);

        var share = new Column(Messages.ColumnShareInPercent, SWT.RIGHT, 120);
        share.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return Values.Percent.format(((Holding) element).share());
            }

            @Override
            public Color getForeground(Object element)
            {
                var share = ((Holding) element).share();
                if (share == 0d)
                    return null;
                return share > 0 ? ValueColorScheme.current().positiveForeground()
                                : ValueColorScheme.current().negativeForeground();
            }
        });
        share.setSorter(ColumnViewerSorter.create(e -> ((Holding) e).share()));
        helper.addColumn(share);

        helper.createColumns();
        var columns = table.getTable().getColumns();
        if (columns.length == 3)
        {
            layout.setColumnData(columns[0], new ColumnWeightData(60, 240, true));
            layout.setColumnData(columns[1], new ColumnPixelData(180, true, true));
            layout.setColumnData(columns[2], new ColumnPixelData(120, true, true));
        }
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
        var overview = PerformanceOverviewCollector.collect(getClient(), converter, LocalDate.now());
        apply(overview);
    }

    private void apply(Overview overview)
    {
        totalValue.setText(Values.Money.format(overview.total()));
        SignedValueColors.apply(totalValue, overview.total());
        var delta = Values.PercentWithSign.format(overview.monthChange());
        totalDelta.setText(MessageFormat.format(Messages.LabelPerformanceOverviewMonthChange, delta));
        totalDelta.setForeground(overview.monthChange() < 0 ? ValueColorScheme.current().negativeForeground()
                        : ValueColorScheme.current().positiveForeground());

        cashTitle.setText(overview.cashLabel() == null ? Messages.LabelNetWorthCash : overview.cashLabel());
        cashValue.setText(Values.Money.format(overview.cashCard()));
        SignedValueColors.apply(cashValue, overview.cashCard());
        investmentsValue.setText(Values.Money.format(overview.investments()));
        SignedValueColors.apply(investmentsValue, overview.investments());
        highlightTitle.setText(overview.highlightLabel() == null ? Messages.LabelPerformanceOverviewInvestments
                        : overview.highlightLabel());
        highlightValue.setText(Values.Money.format(overview.highlightValue()));
        SignedValueColors.apply(highlightValue, overview.highlightValue());

        chartValues = overview.chart();
        hoverIndex = -1;
        updateChartSummary();
        chart.redraw();
        table.setInput(overview.holdings());
    }

    private void updateChartSummary()
    {
        if (chartValues.size() < 2)
        {
            chartPeriod.setText(Messages.LabelPerformanceOverviewChartEmpty);
            chartChange.setText("");
            return;
        }

        var first = chartValues.get(0);
        var last = chartValues.get(chartValues.size() - 1);
        chartPeriod.setText(MessageFormat.format(Messages.LabelPerformanceOverviewChartPeriod,
                        first.date().format(dayFormat) + "  " + Values.Money.format(first.value()),
                        last.date().format(dayFormat) + "  " + Values.Money.format(last.value())));

        var change = first.value().isZero() ? 0d
                        : (last.value().getAmount() - first.value().getAmount()) / (double) first.value().getAmount();
        chartChange.setText(MessageFormat.format(Messages.LabelPerformanceOverviewChartChange,
                        Values.PercentWithSign.format(change)));
        chartChange.setForeground(change < 0 ? ValueColorScheme.current().negativeForeground()
                        : ValueColorScheme.current().positiveForeground());
    }

    private Card createCard(Composite parent, String titleText)
    {
        var card = new Composite(parent, SWT.NONE);
        card.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        card.setBackground(cardBackground());
        GridLayoutFactory.fillDefaults().margins(16, 14).spacing(6, 4).applyTo(card);
        GridDataFactory.fillDefaults().grab(true, false).hint(SWT.DEFAULT, 112).applyTo(card);
        ThemeChrome.decorateCard(card);

        var title = new Label(card, SWT.NONE);
        title.setText(titleText);
        title.setData(UIConstants.CSS.CLASS_NAME, "kpi-label"); //$NON-NLS-1$
        title.setBackground(card.getBackground());
        title.setForeground(Colors.theme().grayForeground());

        var value = new Label(card, SWT.NONE);
        value.setData(UIConstants.CSS.CLASS_NAME, UIConstants.CSS.KPI);
        value.setBackground(card.getBackground());
        value.setForeground(Colors.theme().defaultForeground());
        value.setFont(kpiFont);
        value.setText("");

        var delta = new Label(card, SWT.NONE);
        delta.setData(UIConstants.CSS.CLASS_NAME, "overview-card"); //$NON-NLS-1$
        delta.setBackground(card.getBackground());
        delta.setForeground(Colors.theme().greenForeground());
        delta.setText("");

        return new Card(title, value, delta);
    }

    private void updateHover(int mouseX)
    {
        if (chartX.length == 0)
            return;

        var nearest = 0;
        var best = Integer.MAX_VALUE;
        for (var i = 0; i < chartX.length; i++)
        {
            var distance = Math.abs(chartX[i] - mouseX);
            if (distance < best)
            {
                best = distance;
                nearest = i;
            }
        }
        if (nearest != hoverIndex)
        {
            hoverIndex = nearest;
            chart.redraw();
        }
    }

    private void paintChart(GC gc, int width, int height)
    {
        chartX = new int[0];
        chartY = new int[0];
        if (chartValues.size() < 2 || width < 80 || height < 60)
        {
            gc.setForeground(Colors.theme().grayForeground());
            gc.drawText(Messages.LabelPerformanceOverviewChartEmpty, 8, 8, true);
            return;
        }

        var min = Long.MAX_VALUE;
        var max = Long.MIN_VALUE;
        for (var point : chartValues)
        {
            min = Math.min(min, point.value().getAmount());
            max = Math.max(max, point.value().getAmount());
        }
        if (min == max)
        {
            var pad = Math.max(1L, Math.abs(min) / 20);
            min -= pad;
            max += pad;
        }
        else
        {
            var pad = Math.max(1L, (max - min) / 10);
            min -= pad;
            max += pad;
        }

        gc.setFont(chart.getFont());
        var tickLabels = new String[4];
        var axisWidth = 0;
        for (var i = 0; i < tickLabels.length; i++)
        {
            var amount = max - (max - min) * i / (tickLabels.length - 1);
            tickLabels[i] = formatAxisAmount(amount);
            axisWidth = Math.max(axisWidth, gc.textExtent(tickLabels[i]).x);
        }

        var left = axisWidth + 16;
        var right = width - 16;
        var top = 12;
        var bottom = height - 28;
        if (right - left < 40 || bottom - top < 30)
            return;

        gc.setAntialias(SWT.ON);
        gc.setForeground(Colors.theme().grayForeground());
        for (var i = 0; i < tickLabels.length; i++)
        {
            var y = top + (bottom - top) * i / (tickLabels.length - 1);
            gc.drawText(tickLabels[i], left - 8 - gc.textExtent(tickLabels[i]).x, y - gc.textExtent(tickLabels[i]).y / 2,
                            true);
            gc.setAlpha(70);
            gc.drawLine(left, y, right, y);
            gc.setAlpha(255);
        }

        chartX = new int[chartValues.size()];
        chartY = new int[chartValues.size()];
        var points = new int[chartValues.size() * 2];
        for (var i = 0; i < chartValues.size(); i++)
        {
            var x = left + (right - left) * i / (chartValues.size() - 1);
            var ratio = (chartValues.get(i).value().getAmount() - min) / (double) (max - min);
            var y = bottom - (int) Math.round((bottom - top) * ratio);
            chartX[i] = x;
            chartY[i] = y;
            points[i * 2] = x;
            points[i * 2 + 1] = y;
        }

        var area = new int[points.length + 4];
        System.arraycopy(points, 0, area, 0, points.length);
        area[points.length] = right;
        area[points.length + 1] = bottom;
        area[points.length + 2] = left;
        area[points.length + 3] = bottom;

        gc.setAlpha(48);
        gc.setBackground(Colors.theme().hyperlink());
        gc.fillPolygon(area);
        gc.setAlpha(255);
        gc.setForeground(Colors.theme().hyperlink());
        gc.setLineWidth(2);
        gc.drawPolyline(points);
        for (var i = 0; i < chartValues.size(); i++)
            gc.fillOval(chartX[i] - 3, chartY[i] - 3, 6, 6);

        gc.setForeground(Colors.theme().grayForeground());
        var labelStep = chartValues.size() > 8 && right - left < 640 ? 2 : 1;
        for (var i = 0; i < chartValues.size(); i += labelStep)
        {
            var label = chartValues.get(i).date().format(monthFormat);
            var labelWidth = gc.textExtent(label).x;
            var x = Math.max(left, Math.min(right - labelWidth, chartX[i] - labelWidth / 2));
            gc.drawText(label, x, bottom + 6, true);
        }

        if (hoverIndex >= 0 && hoverIndex < chartValues.size())
            paintHover(gc, left, right, top, bottom);
    }

    private void paintHover(GC gc, int left, int right, int top, int bottom)
    {
        var point = chartValues.get(hoverIndex);
        gc.setForeground(Colors.theme().grayForeground());
        gc.setLineStyle(SWT.LINE_DOT);
        gc.drawLine(chartX[hoverIndex], top, chartX[hoverIndex], bottom);
        gc.setLineStyle(SWT.LINE_SOLID);
        gc.setBackground(Colors.theme().hyperlink());
        gc.fillOval(chartX[hoverIndex] - 5, chartY[hoverIndex] - 5, 10, 10);

        var text = point.date().format(dayFormat) + "   " + Values.Money.format(point.value());
        var extent = gc.textExtent(text);
        var boxWidth = extent.x + 16;
        var boxHeight = extent.y + 10;
        var boxX = chartX[hoverIndex] + 12;
        if (boxX + boxWidth > right)
            boxX = chartX[hoverIndex] - 12 - boxWidth;
        boxX = Math.max(left, boxX);
        var boxY = Math.max(top, chartY[hoverIndex] - boxHeight - 8);

        gc.setBackground(cardBackground());
        gc.fillRoundRectangle(boxX, boxY, boxWidth, boxHeight, 8, 8);
        gc.setForeground(ThemeChrome.cardBorder());
        gc.drawRoundRectangle(boxX, boxY, boxWidth, boxHeight, 8, 8);
        gc.setForeground(Colors.theme().defaultForeground());
        gc.drawText(text, boxX + 8, boxY + 5, true);
    }

    private String formatAxisAmount(long amount)
    {
        var value = amount / Values.Amount.divider();
        var abs = Math.abs(value);
        if (abs >= 1_000_000d)
            return String.format(Locale.getDefault(), "%,.1fM", value / 1_000_000d); //$NON-NLS-1$
        if (abs >= 10_000d)
            return String.format(Locale.getDefault(), "%,.0fk", value / 1_000d); //$NON-NLS-1$
        if (abs >= 1_000d)
            return String.format(Locale.getDefault(), "%,.1fk", value / 1_000d); //$NON-NLS-1$
        return String.format(Locale.getDefault(), "%,.0f", value); //$NON-NLS-1$
    }

    private Color pageBackground()
    {
        return ThemeChrome.pageBackground();
    }

    private Color cardBackground()
    {
        return ThemeChrome.cardBackground();
    }

    private record Card(Label title, Label value, Label delta)
    {
    }
}
