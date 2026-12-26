package name.abuchen.portfolio.ui.util.swt;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.ScrolledComposite;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Region;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Tree;

import name.abuchen.portfolio.model.Dashboard;
import name.abuchen.portfolio.ui.UIConstants;
import name.abuchen.portfolio.ui.util.Colors;

public final class ThemeChrome
{
    private static final String CARD = "theme-card";
    private static final String TABLE = "theme-table";
    private static final String SHADOW_PARENT = "theme-shadow-parent";
    private static final String HOST = "theme-card-host";
    private static final String THEME_STAMP = "theme-stamp";
    private static final String ROUND_SIZE = "theme-round-size";
    private static final int RADIUS = 12;
    private static final int SHADOW_LAYERS = 2;
    private static final String CSS_CLASS = UIConstants.CSS.CLASS_NAME;

    private static final List<Control> TABLES = new ArrayList<>();
    private static final List<Composite> CARDS = new ArrayList<>();

    private ThemeChrome()
    {
    }

    public static boolean isDark()
    {
        var background = Colors.theme().defaultBackground();
        var luminance = (0.299 * background.getRed() + 0.587 * background.getGreen() + 0.114 * background.getBlue())
                        / 255d;
        return luminance < 0.5d;
    }

    public static Color pageBackground()
    {
        return isDark() ? Colors.getColor(5, 5, 5) : Colors.getColor(245, 245, 247);
    }

    public static Color cardBackground()
    {
        return isDark() ? Colors.getColor(28, 28, 30) : Colors.WHITE;
    }

    public static Color cardBorder()
    {
        return isDark() ? Colors.getColor(72, 72, 74) : Colors.getColor(199, 199, 204);
    }

    public static Color headerBackground()
    {
        return isDark() ? Colors.getColor(58, 58, 60) : Colors.getColor(229, 229, 234);
    }

    public static Color headerForeground()
    {
        return isDark() ? Colors.getColor(242, 242, 247) : Colors.getColor(29, 29, 31);
    }

    public static void installReportChrome(Composite sash, Control body)
    {
        if (sash == null || sash.isDisposed() || body == null || body.isDisposed())
            return;

        sash.setBackground(pageBackground());
        paintPage(body);

        var css = cssClass(body);
        if (body instanceof ScrolledComposite || "dashboard".equals(css))
        {
            decorateDashboardWidgets(body);
        }
        else if (!"overview-page".equals(css) && !Boolean.TRUE.equals(body.getData(CARD)) && !containsCard(body)
                        && containsTableOrTree(body))
        {
            wrapInCard(sash, body);
        }

        applyTables(sash.getParent() != null ? sash.getParent() : sash);
        sash.getDisplay().asyncExec(() -> {
            if (!sash.isDisposed())
                applyTables(sash.getParent() != null ? sash.getParent() : sash);
        });
    }

    public static void decorateCard(Composite card)
    {
        if (card == null || card.isDisposed() || Boolean.TRUE.equals(card.getData(CARD)))
            return;

        card.setData(CARD, Boolean.TRUE);
        var existingClass = cssClass(card);
        if (existingClass == null || existingClass.isBlank())
            card.setData(CSS_CLASS, "theme-card"); //$NON-NLS-1$
        else if (!existingClass.contains("theme-card")) //$NON-NLS-1$
            card.setData(CSS_CLASS, existingClass + " theme-card"); //$NON-NLS-1$
        card.setBackground(cardBackground());
        tintTree(card);
        CARDS.add(card);
        installShadowParent(card.getParent());

        card.addPaintListener(e -> paintCard(e.gc, card));
        card.addListener(SWT.Resize, e -> {
            applyRoundRegion(card);
            card.redraw();
            if (!card.getParent().isDisposed())
                card.getParent().redraw();
        });
        card.addDisposeListener(e -> {
            CARDS.remove(card);
            var region = card.getRegion();
            card.setRegion(null);
            if (region != null)
                region.dispose();
        });

        applyRoundRegion(card);
    }

    public static void applyTables(Control root)
    {
        if (root == null || root.isDisposed())
            return;

        apply(root);
        if (root instanceof Composite composite)
        {
            for (var child : composite.getChildren())
                applyTables(child);
        }
    }

    public static void apply(Control control)
    {
        if (control instanceof Table table)
            styleHeader(table);
        else if (control instanceof Tree tree)
            styleHeader(tree);
    }

    public static void refresh()
    {
        TABLES.removeIf(Control::isDisposed);
        CARDS.removeIf(Control::isDisposed);

        for (var table : TABLES)
        {
            table.setData(THEME_STAMP, null);
            styleHeader(table);
        }

        for (var card : CARDS)
        {
            card.setBackground(cardBackground());
            tintTree(card);
            card.redraw();
            if (!card.getParent().isDisposed())
            {
                card.getParent().setBackground(pageBackground());
                card.getParent().redraw();
            }
        }
    }

    private static void wrapInCard(Composite sash, Control body)
    {
        if (Boolean.TRUE.equals(sash.getData(HOST)) || Boolean.TRUE.equals(body.getData(HOST)))
            return;

        var host = new Composite(sash, SWT.NONE);
        host.setData(HOST, Boolean.TRUE);
        host.setBackground(pageBackground());
        var hostLayout = new FillLayout();
        hostLayout.marginWidth = 12;
        hostLayout.marginHeight = 8;
        host.setLayout(hostLayout);

        var card = new Composite(host, SWT.NONE);
        var cardLayout = new FillLayout();
        cardLayout.marginWidth = 10;
        cardLayout.marginHeight = 8;
        card.setLayout(cardLayout);
        decorateCard(card);

        var layoutData = body.getLayoutData();
        body.setParent(card);
        body.setBackground(cardBackground());
        if (layoutData != null)
            host.setLayoutData(layoutData);

        host.moveAbove(null);
        for (var child : sash.getChildren())
        {
            if (child != host && child != body && child instanceof Composite leftover
                            && !(child instanceof org.eclipse.swt.widgets.Label))
            {
                leftover.setParent(card);
            }
        }
        if (body.getParent() != card)
            body.setParent(card);

        tintTree(card);
    }

    private static void decorateDashboardWidgets(Control root)
    {
        Control content = root;
        if (root instanceof ScrolledComposite scrolled && scrolled.getContent() != null)
            content = scrolled.getContent();

        paintPage(content);
        if (!(content instanceof Composite dashboard))
            return;

        dashboard.setBackground(pageBackground());
        for (var column : dashboard.getChildren())
        {
            if (!(column instanceof Composite columnComposite))
                continue;

            columnComposite.setBackground(pageBackground());
            for (var widget : columnComposite.getChildren())
            {
                if (!(widget instanceof Composite widgetComposite))
                    continue;

                if (isDashboardChrome(widgetComposite))
                {
                    widgetComposite.setBackground(pageBackground());
                    continue;
                }

                decorateCard(widgetComposite);
            }
        }
    }

    private static boolean isDashboardChrome(Composite widget)
    {
        var data = widget.getData();
        if (data instanceof Dashboard.Widget dashboardWidget)
        {
            var type = dashboardWidget.getType();
            return "HEADING".equals(type) || "VERTICAL_SPACEER".equals(type) || "VERTICAL_SPACER".equals(type); //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$
        }
        return widget.getChildren().length == 0;
    }

    private static void styleHeader(Control control)
    {
        var stamp = themeStamp();
        if (Boolean.TRUE.equals(control.getData(TABLE)) && Objects.equals(control.getData(THEME_STAMP), stamp))
            return;

        if (!Boolean.TRUE.equals(control.getData(TABLE)))
        {
            control.setData(TABLE, Boolean.TRUE);
            TABLES.add(control);
        }

        control.setData(THEME_STAMP, stamp);

        var background = isInsideCard(control) ? cardBackground() : pageBackground();
        if (control instanceof Table table)
        {
            table.setBackground(background);
            table.setForeground(Colors.theme().defaultForeground());
            table.setHeaderBackground(headerBackground());
            table.setHeaderForeground(headerForeground());
            table.setLinesVisible(false);
        }
        else if (control instanceof Tree tree)
        {
            tree.setBackground(background);
            tree.setForeground(Colors.theme().defaultForeground());
            tree.setHeaderBackground(headerBackground());
            tree.setHeaderForeground(headerForeground());
            tree.setLinesVisible(false);
        }
    }

    private static boolean isInsideCard(Control control)
    {
        var current = control;
        while (current != null)
        {
            if (Boolean.TRUE.equals(current.getData(CARD)))
                return true;
            current = current.getParent();
        }
        return false;
    }

    private static void installShadowParent(Composite parent)
    {
        if (parent == null || Boolean.TRUE.equals(parent.getData(SHADOW_PARENT)))
            return;

        parent.setData(SHADOW_PARENT, Boolean.TRUE);
        parent.setBackground(pageBackground());
        parent.addPaintListener(e -> paintShadows(e.gc, parent));
        parent.addListener(SWT.Resize, e -> parent.redraw());
    }

    private static void paintCard(GC gc, Composite card)
    {
        var bounds = card.getClientArea();
        if (bounds.width < 4 || bounds.height < 4)
            return;

        gc.setAntialias(SWT.ON);
        gc.setBackground(cardBackground());
        gc.fillRoundRectangle(0, 0, bounds.width - 1, bounds.height - 1, RADIUS, RADIUS);
        gc.setForeground(cardBorder());
        gc.setLineWidth(2);
        gc.drawRoundRectangle(1, 1, bounds.width - 3, bounds.height - 3, RADIUS, RADIUS);
    }

    private static void paintShadows(GC gc, Composite parent)
    {
        gc.setAntialias(SWT.ON);
        var dark = isDark();
        for (var child : parent.getChildren())
        {
            if (!Boolean.TRUE.equals(child.getData(CARD)) || !child.isVisible())
                continue;

            var bounds = child.getBounds();
            for (var i = SHADOW_LAYERS; i >= 1; i--)
            {
                gc.setAlpha(dark ? 28 + i * 18 : 16 + i * 16);
                gc.setBackground(Colors.getColor(0, 0, 0));
                gc.fillRoundRectangle(bounds.x + i, bounds.y + i + 2, bounds.width, bounds.height, RADIUS + 2,
                                RADIUS + 2);
            }
            gc.setAlpha(255);
        }
    }

    private static void applyRoundRegion(Composite card)
    {
        var size = card.getSize();
        if (size.x < 4 || size.y < 4)
            return;

        var previousSize = card.getData(ROUND_SIZE);
        if (previousSize instanceof Point point && point.x == size.x && point.y == size.y && card.getRegion() != null)
            return;

        var region = new Region();
        region.add(roundRectPolygon(size.x, size.y, RADIUS));
        var previous = card.getRegion();
        card.setRegion(region);
        card.setData(ROUND_SIZE, new Point(size.x, size.y));
        if (previous != null)
            previous.dispose();
    }

    private static int[] roundRectPolygon(int width, int height, int radius)
    {
        var r = Math.max(1, Math.min(radius, Math.min(width, height) / 2));
        var points = new ArrayList<Integer>();
        addArc(points, width - r - 1, r, r, -90, 0);
        addArc(points, width - r - 1, height - r - 1, r, 0, 90);
        addArc(points, r, height - r - 1, r, 90, 180);
        addArc(points, r, r, r, 180, 270);

        var array = new int[points.size()];
        for (var i = 0; i < points.size(); i++)
            array[i] = points.get(i);
        return array;
    }

    private static void addArc(List<Integer> points, int cx, int cy, int r, int startDeg, int endDeg)
    {
        for (var angle = startDeg; angle <= endDeg; angle += 8)
        {
            var radians = Math.toRadians(angle);
            points.add(cx + (int) Math.round(Math.cos(radians) * r));
            points.add(cy + (int) Math.round(Math.sin(radians) * r));
        }
    }

    public static void decorateDashboard(Control root)
    {
        decorateDashboardWidgets(root);
        applyTables(root);
    }

    private static boolean containsCard(Control control)
    {
        if (Boolean.TRUE.equals(control.getData(CARD)))
            return true;
        if (control instanceof Composite composite)
        {
            for (var child : composite.getChildren())
            {
                if (containsCard(child))
                    return true;
            }
        }
        return false;
    }

    private static boolean containsTableOrTree(Control control)
    {
        if (control instanceof Table || control instanceof Tree)
            return true;
        if (control instanceof Composite composite)
        {
            for (var child : composite.getChildren())
            {
                if (containsTableOrTree(child))
                    return true;
            }
        }
        return false;
    }

    private static void paintPage(Control control)
    {
        if (control == null || control.isDisposed() || Boolean.TRUE.equals(control.getData(CARD)))
            return;
        control.setBackground(pageBackground());
    }

    private static void tintTree(Control control)
    {
        if (control == null || control.isDisposed())
            return;

        if (!(control instanceof Table) && !(control instanceof Tree))
            control.setBackground(cardBackground());

        if (control instanceof Composite composite)
        {
            for (var child : composite.getChildren())
            {
                if (Boolean.TRUE.equals(child.getData(CARD)))
                    continue;
                tintTree(child);
            }
        }
    }

    private static String cssClass(Control control)
    {
        var data = control.getData(CSS_CLASS);
        return data instanceof String string ? string : null;
    }

    private static Integer themeStamp()
    {
        return isDark() ? 1 : 0;
    }
}
