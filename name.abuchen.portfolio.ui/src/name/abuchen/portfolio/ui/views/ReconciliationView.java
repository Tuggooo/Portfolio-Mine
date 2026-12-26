package name.abuchen.portfolio.ui.views;

import java.time.LocalDate;
import java.util.List;

import jakarta.inject.Inject;

import org.eclipse.jface.action.ToolBarManager;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;

import name.abuchen.portfolio.datatransfer.QuoteSetup;
import name.abuchen.portfolio.model.ClosePosition;
import name.abuchen.portfolio.money.CurrencyConverterImpl;
import name.abuchen.portfolio.money.ExchangeRateProviderFactory;
import name.abuchen.portfolio.money.Values;
import name.abuchen.portfolio.snapshot.ReconciliationReport;
import name.abuchen.portfolio.snapshot.ReconciliationReport.Issue;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.editor.AbstractFinanceView;
import name.abuchen.portfolio.ui.util.SimpleAction;
import name.abuchen.portfolio.ui.util.viewers.Column;
import name.abuchen.portfolio.ui.util.viewers.ColumnViewerSorter;
import name.abuchen.portfolio.ui.util.viewers.ShowHideColumnHelper;

@SuppressWarnings("nls")
public class ReconciliationView extends AbstractFinanceView
{
    @Inject
    private ExchangeRateProviderFactory factory;

    private TableViewer table;

    @Override
    protected String getDefaultTitle()
    {
        return Messages.LabelReconciliation;
    }

    @Override
    protected void addButtons(ToolBarManager toolBar)
    {
        toolBar.add(new SimpleAction(Messages.LabelClosePosition, a -> closeSelected()));
        toolBar.add(new SimpleAction(Messages.LabelAssignQuoteFeeds, a -> {
            QuoteSetup.assignMissing(getClient());
            markDirty();
            notifyModelUpdated();
        }));
    }

    @Override
    protected Control createBody(Composite parent)
    {
        var container = new Composite(parent, SWT.NONE);
        var layout = new TableColumnLayout();
        container.setLayout(layout);

        table = new TableViewer(container, SWT.FULL_SELECTION | SWT.MULTI);
        var helper = new ShowHideColumnHelper(ReconciliationView.class.getSimpleName(), getPreferenceStore(), table,
                        layout);

        var kind = new Column("Issue", SWT.LEFT, 140);
        kind.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return label(((Issue) element).kind());
            }
        });
        kind.setSorter(ColumnViewerSorter.createIgnoreCase(e -> label(((Issue) e).kind())));
        helper.addColumn(kind);

        var subject = new Column(Messages.ColumnName, SWT.LEFT, 220);
        subject.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                return ((Issue) element).subject();
            }
        });
        subject.setSorter(ColumnViewerSorter.createIgnoreCase(e -> ((Issue) e).subject()));
        helper.addColumn(subject);

        var detail = new Column(Messages.ColumnPortfolio, SWT.LEFT, 220);
        detail.setLabelProvider(new ColumnLabelProvider()
        {
            @Override
            public String getText(Object element)
            {
                var issue = (Issue) element;
                if (issue.kind() == ReconciliationReport.Kind.NEGATIVE_SHARES
                                || issue.kind() == ReconciliationReport.Kind.OPEN_POSITION)
                    return issue.detail() + "  " + Values.Share.format(issue.shares());
                return issue.detail();
            }
        });
        detail.setSorter(ColumnViewerSorter.createIgnoreCase(e -> ((Issue) e).detail()));
        helper.addColumn(detail);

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
        List<Issue> issues = ReconciliationReport.collect(getClient(), converter, LocalDate.now());
        table.setInput(issues);
        updateTitle(Messages.LabelReconciliation + " (" + issues.size() + ")");
    }

    private void closeSelected()
    {
        var selection = (IStructuredSelection) table.getSelection();
        if (selection.isEmpty())
            return;
        if (!MessageDialog.openConfirm(table.getControl().getShell(), Messages.LabelClosePosition,
                        Messages.MsgClosePositionConfirm))
            return;

        for (var element : selection.toList())
        {
            var issue = (Issue) element;
            if (issue.portfolio() != null && issue.security() != null)
                ClosePosition.close(getClient(), issue.portfolio(), issue.security(), LocalDate.now());
        }
        markDirty();
        notifyModelUpdated();
    }

    private static String label(ReconciliationReport.Kind kind)
    {
        return switch (kind)
        {
            case NEGATIVE_SHARES -> "Negative shares";
            case OPEN_POSITION -> "Open position";
            case NEGATIVE_CASH -> "Negative cash";
            case MISSING_QUOTE -> "Missing quote";
            case MISSING_FEED -> "Missing quote feed";
        };
    }
}
