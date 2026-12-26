package name.abuchen.portfolio.model;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class RecurringCash
{
    private static final String KEY = "recurring.cash";

    public enum Kind
    {
        RENT, DEPOSIT, REMOVAL
    }

    public record Schedule(String id, Kind kind, String accountId, long amount, int day, LocalDate start, String note)
    {
    }

    private RecurringCash()
    {
    }

    public static List<Schedule> list(Client client)
    {
        var schedules = new ArrayList<Schedule>();
        var raw = client.getProperty(KEY);
        if (raw == null || raw.isBlank())
            return schedules;

        for (var line : raw.split("\n"))
        {
            var parts = line.split("\\|", -1);
            if (parts.length < 7)
                continue;
            schedules.add(new Schedule(parts[0], Kind.valueOf(parts[1]), parts[2], Long.parseLong(parts[3]),
                            Integer.parseInt(parts[4]), LocalDate.parse(parts[5]), parts[6]));
        }
        return schedules;
    }

    public static Schedule add(Client client, Kind kind, Account account, long amount, int day, LocalDate start,
                    String note)
    {
        var schedule = new Schedule(UUID.randomUUID().toString(), kind, account.getUUID(), amount, day, start,
                        note == null ? "" : note.replace("|", " ").replace("\n", " "));
        var schedules = list(client);
        schedules.add(schedule);
        save(client, schedules);
        return schedule;
    }

    public static int bookDue(Client client, LocalDate today)
    {
        var booked = 0;
        for (var schedule : list(client))
        {
            var account = account(client, schedule.accountId());
            if (account == null)
                continue;

            var month = YearMonth.from(schedule.start());
            var last = YearMonth.from(today);
            while (!month.isAfter(last))
            {
                var date = month.atDay(Math.min(schedule.day(), month.lengthOfMonth()));
                if (!date.isBefore(schedule.start()) && !date.isAfter(today) && !alreadyBooked(account, schedule, month))
                {
                    account.addTransaction(transaction(schedule, account, date));
                    booked++;
                }
                month = month.plusMonths(1);
            }
        }
        if (booked > 0)
            client.touch();
        return booked;
    }

    private static boolean alreadyBooked(Account account, Schedule schedule, YearMonth month)
    {
        var marker = marker(schedule, month);
        for (var transaction : account.getTransactions())
        {
            if (marker.equals(transaction.getNote()) || (transaction.getNote() != null
                            && transaction.getNote().startsWith(marker)))
                return true;
        }
        return false;
    }

    private static AccountTransaction transaction(Schedule schedule, Account account, LocalDate date)
    {
        var type = switch (schedule.kind())
        {
            case RENT -> AccountTransaction.Type.RENT;
            case DEPOSIT -> AccountTransaction.Type.DEPOSIT;
            case REMOVAL -> AccountTransaction.Type.REMOVAL;
        };
        var transaction = new AccountTransaction();
        transaction.setType(type);
        transaction.setDateTime(date.atStartOfDay());
        transaction.setCurrencyCode(account.getCurrencyCode());
        transaction.setAmount(schedule.amount());
        transaction.setNote(marker(schedule, YearMonth.from(date))
                        + (schedule.note().isBlank() ? "" : " | " + schedule.note()));
        return transaction;
    }

    private static String marker(Schedule schedule, YearMonth month)
    {
        return "recurring:" + schedule.id() + ":" + month;
    }

    private static Account account(Client client, String uuid)
    {
        for (var account : client.getAccounts())
        {
            if (uuid.equals(account.getUUID()))
                return account;
        }
        return null;
    }

    private static void save(Client client, List<Schedule> schedules)
    {
        var lines = new ArrayList<String>();
        for (var schedule : schedules)
        {
            lines.add(String.join("|", schedule.id(), schedule.kind().name(), schedule.accountId(),
                            Long.toString(schedule.amount()), Integer.toString(schedule.day()),
                            schedule.start().toString(), schedule.note()));
        }
        client.setProperty(KEY, String.join("\n", lines));
    }
}
