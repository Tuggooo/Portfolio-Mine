package name.abuchen.portfolio.datatransfer;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import name.abuchen.portfolio.Messages;
import name.abuchen.portfolio.model.Account;
import name.abuchen.portfolio.model.Client;
import name.abuchen.portfolio.model.Portfolio;
import name.abuchen.portfolio.model.Transaction;

public final class DuplicateImportGuard
{
    private DuplicateImportGuard()
    {
    }

    public static void markAlreadyImported(Client client, List<Extractor.Item> items)
    {
        var notes = existingNotes(client);
        for (var item : items)
        {
            if (item.isSkipped() || item.isFailure())
                continue;

            var note = noteOf(item);
            if (note == null || note.isBlank())
                continue;

            if (alreadyPresent(notes, note))
                item.setFailureMessage(Messages.ImportMsgAlreadyImported);
        }
    }

    static boolean alreadyPresent(Set<String> notes, String note)
    {
        if (notes.contains(note))
            return true;

        for (var existing : notes)
        {
            if (existing.equals(note) || existing.startsWith(note + " |") || existing.endsWith(" · " + note)
                            || existing.contains(" · " + note + " ·") || existing.contains("| " + note))
                return true;
        }
        return false;
    }

    private static String noteOf(Extractor.Item item)
    {
        var subject = item.getSubject();
        return subject == null ? null : subject.getNote();
    }

    private static Set<String> existingNotes(Client client)
    {
        var notes = new HashSet<String>();
        for (Account account : client.getAccounts())
        {
            for (var transaction : account.getTransactions())
                add(notes, transaction);
        }
        for (Portfolio portfolio : client.getPortfolios())
        {
            for (var transaction : portfolio.getTransactions())
                add(notes, transaction);
        }
        return notes;
    }

    private static void add(Set<String> notes, Transaction transaction)
    {
        if (transaction.getNote() != null && !transaction.getNote().isBlank())
            notes.add(transaction.getNote());
    }
}
