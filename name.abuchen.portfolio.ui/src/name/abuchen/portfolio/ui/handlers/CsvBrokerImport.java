package name.abuchen.portfolio.ui.handlers;

import java.io.File;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.e4.ui.model.application.ui.basic.MPart;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.wizard.WizardDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Shell;

import name.abuchen.portfolio.datatransfer.DuplicateImportGuard;
import name.abuchen.portfolio.datatransfer.Extractor;
import name.abuchen.portfolio.datatransfer.SecurityCache;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.ui.Messages;
import name.abuchen.portfolio.ui.PortfolioPlugin;
import name.abuchen.portfolio.ui.UIConstants;
import name.abuchen.portfolio.ui.editor.FilePathHelper;
import name.abuchen.portfolio.ui.editor.PortfolioPart;
import name.abuchen.portfolio.ui.wizards.datatransfer.ImportExtractedItemsWizard;

final class CsvBrokerImport
{
    private CsvBrokerImport()
    {
    }

    static void run(MPart part, Shell shell, Client client, Extractor extractor)
    {
        if (client.getAccounts().isEmpty())
        {
            MessageDialog.openError(shell, Messages.LabelError, Messages.MsgErrorAccountNotExist);
            return;
        }

        if (client.getPortfolios().isEmpty())
        {
            MessageDialog.openError(shell, Messages.LabelError, Messages.MsgErrorPortfolioNotExist);
            return;
        }

        try
        {
            var portfolioPart = (PortfolioPart) part.getObject();
            var helper = new FilePathHelper(portfolioPart, UIConstants.Preferences.CSV_IMPORT_PATH);

            var fileDialog = new FileDialog(shell, SWT.OPEN | SWT.MULTI);
            fileDialog.setText(extractor.getLabel());
            fileDialog.setFilterNames(MessageFormat.format("{0} ({1})", extractor.getLabel(), "*.csv")); //$NON-NLS-1$ //$NON-NLS-2$
            fileDialog.setFilterExtensions("*.csv;*.CSV"); //$NON-NLS-1$
            fileDialog.setFilterPath(helper.getPath());
            fileDialog.open();

            String[] filenames = fileDialog.getFileNames();
            if (filenames.length == 0)
                return;

            helper.savePath(fileDialog.getFilterPath());

            List<Extractor.InputFile> files = new ArrayList<>();
            for (String filename : filenames)
                files.add(new Extractor.InputFile(new File(fileDialog.getFilterPath(), filename)));

            var cache = new SecurityCache(client);
            Map<File, List<Exception>> errorsByFile = new HashMap<>();
            var items = new ArrayList<Extractor.Item>();
            for (var file : files)
            {
                var errors = new ArrayList<Exception>();
                items.addAll(extractor.extract(cache, file, errors));
                if (!errors.isEmpty())
                    errorsByFile.put(file.getFile(), errors);
            }

            extractor.postProcessing(items);
            DuplicateImportGuard.markAlreadyImported(client, items);

            Map<Extractor, List<Extractor.Item>> result = new HashMap<>();
            result.put(extractor, items);
            cache.addMissingSecurityItems(result);

            var wizard = new ImportExtractedItemsWizard(client, portfolioPart.getPreferenceStore(), result,
                            errorsByFile);
            new WizardDialog(Display.getDefault().getActiveShell(), wizard).open();
        }
        catch (IllegalArgumentException e)
        {
            PortfolioPlugin.log(e);
            MessageDialog.openError(shell, Messages.LabelError, e.getMessage());
        }
    }
}
