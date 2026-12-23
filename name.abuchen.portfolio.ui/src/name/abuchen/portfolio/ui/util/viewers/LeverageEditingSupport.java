package name.abuchen.portfolio.ui.util.viewers;

import name.abuchen.portfolio.model.Leverage;
import name.abuchen.portfolio.model.Portfolio;

public class LeverageEditingSupport extends ColumnEditingSupport
{
    @Override
    public Object getValue(Object element)
    {
        var portfolio = (Portfolio) element;
        var text = Leverage.format(portfolio.getDefaultLeverageHundredths());
        return text.isEmpty() ? "" : text.substring(0, text.length() - 1); //$NON-NLS-1$
    }

    @Override
    public void setValue(Object element, Object value) throws Exception
    {
        var portfolio = (Portfolio) element;
        var oldValue = portfolio.getDefaultLeverageHundredths();
        portfolio.setDefaultLeverageHundredths(Leverage.parseHundredths(value != null ? value.toString() : "")); //$NON-NLS-1$
        if (oldValue != portfolio.getDefaultLeverageHundredths())
            notify(element, portfolio.getDefaultLeverageHundredths(), oldValue);
    }
}
