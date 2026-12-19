package gbuild.ui;

/** Keeps the window on its screen: never taller or wider than the free area, never hanging off an edge. */
public final class WindowFit {

    /** Space left between the window and the screen edge when it has to be moved or cut. */
    public static final double MARGIN = 8;

    public record Box(double x, double y, double w, double h) {}

    private WindowFit() {}

    /** {@code window} moved and cut to fit {@code area} (the screen without the taskbar); unchanged when it fits. */
    public static Box fit(Box window, Box area) {
        double w = Math.min(window.w(), area.w() - 2 * MARGIN);
        double h = Math.min(window.h(), area.h() - 2 * MARGIN);
        double x = window.x(), y = window.y();
        double right = area.x() + area.w(), bottom = area.y() + area.h();
        if (x + w > right) x = right - MARGIN - w;
        if (y + h > bottom) y = bottom - MARGIN - h;
        if (x < area.x()) x = area.x() + MARGIN;
        if (y < area.y()) y = area.y() + MARGIN;
        return new Box(x, y, w, h);
    }
}
