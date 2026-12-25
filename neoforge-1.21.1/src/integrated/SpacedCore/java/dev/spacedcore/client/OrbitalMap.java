package dev.spacedcore.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphics;

/** Shared map geometry. Keep projected coordinates in doubles until rasterization:
 * a distant orbit can span hundreds of billions of pixels at maximum zoom. */
final class OrbitalMap {
    private OrbitalMap() {}

    static int bodyRadius(double earthRadii, double pixelsPerAu, int minimum) {
        return Math.max(minimum, pixel(Math.ceil(earthRadii * 6371.0 / 149_597_870.7 * pixelsPerAu)));
    }

    // Leave space for decorations without overflowing when adding their offsets.
    static int pixel(double value) {
        return (int) Math.clamp(Math.round(value), -500_000_000L, 500_000_000L);
    }

    record BodyPosition(double px, double py) {
        int x() { return pixel(px); }
        int y() { return pixel(py); }

        BodyPosition orbit(double radius, double angle) {
            return new BodyPosition(px + Math.cos(angle) * radius, py + Math.sin(angle) * radius);
        }

        BodyPosition towards(BodyPosition end, double amount) {
            double t = Math.clamp(amount, 0.0, 1.0);
            return new BodyPosition(px + (end.px - px) * t, py + (end.py - py) * t);
        }

        double heading(BodyPosition end) {
            return Math.atan2(end.py - py, end.px - px);
        }
    }

    /** Register only visible markers while drawing. Clicks resolve against the last
     * displayed frame, even for objects moving several pixels between input ticks. */
    static final class Targets<T> {
        private record Marker<T>(T target, int x, int y, int radius, int reach) {}
        private final List<Marker<T>> markers = new ArrayList<>();
        private int system;
        private MapViewport view;

        void begin(int system, MapViewport view) {
            markers.clear();
            this.system = system;
            this.view = view;
        }

        void add(T target, BodyPosition position, int radius, int reach) {
            markers.add(new Marker<>(target, position.x(), position.y(), radius, Math.max(radius, reach)));
        }

        T pick(int system, MapViewport view, double x, double y, Predicate<T> allowed) {
            if (system != this.system || !view.equals(this.view) || !view.contains(x, y)) return null;
            T best = null;
            double nearest = Double.POSITIVE_INFINITY;
            boolean direct = false;
            for (var marker : markers) {
                double dx = x - marker.x, dy = y - marker.y;
                double distance = dx * dx + dy * dy;
                if (distance > (double) marker.reach * marker.reach || !allowed.test(marker.target)) continue;
                // Prefer visible pixels to padding, then the nearest center, then the top layer.
                boolean inside = distance <= (double) marker.radius * marker.radius;
                if (inside != direct ? inside : distance <= nearest) {
                    best = marker.target;
                    nearest = distance;
                    direct = inside;
                }
            }
            return best;
        }
    }

    record MapViewport(int left, int top, int right, int bottom) {
        int width() { return right - left; }
        int height() { return bottom - top; }
        int centerX() { return (left + right) / 2; }
        int centerY() { return (top + bottom) / 2; }

        boolean contains(double x, double y) {
            return x >= left && x < right && y >= top && y < bottom;
        }

        boolean intersects(double x, double y, double radius) {
            double dx = x - Math.clamp(x, left, right - 1);
            double dy = y - Math.clamp(y, top, bottom - 1);
            return dx * dx + dy * dy <= radius * radius;
        }

        boolean intersectsBand(double x, double y, double inner, double outer) {
            double dx = Math.max(Math.abs(x - left), Math.abs(x - (right - 1)));
            double dy = Math.max(Math.abs(y - top), Math.abs(y - (bottom - 1)));
            return dx * dx + dy * dy >= inner * inner && intersects(x, y, outer);
        }

        private void span(GuiGraphics g, double from, double to, int y, int color) {
            int x0 = (int) Math.max(left, Math.ceil(from));
            int x1 = (int) Math.min(right - 1, Math.floor(to));
            if (x0 <= x1) g.fill(x0, y, x1 + 1, y + 1, color);
        }

        /** Rasterize only visible rows. A thin annulus also works for arcs whose
         * center and both ends are outside the viewport. */
        void circle(GuiGraphics g, double x, double y, double radius, int color, boolean filled) {
            if (radius <= 0) return;
            double outer = filled ? radius : radius + 0.5;
            double inner = filled ? 0 : radius - 0.5;
            if (!intersectsBand(x, y, inner, outer)) return;
            int first = (int) Math.max(top, Math.ceil(y - outer));
            int last = (int) Math.min(bottom - 1, Math.floor(y + outer));
            for (int row = first; row <= last; row++) {
                double dy = Math.abs(row - y);
                double half = Math.sqrt(Math.max(0, (outer - dy) * (outer + dy)));
                if (dy >= inner) {
                    span(g, x - half, x + half, row, color);
                } else {
                    double gap = Math.sqrt((inner - dy) * (inner + dy));
                    span(g, x - half, x - gap, row, color);
                    span(g, x + gap, x + half, row, color);
                }
            }
        }

        /** Clip the parameter interval, never the endpoints used for heading and motion. */
        void route(GuiGraphics g, BodyPosition start, BodyPosition end, int color) {
            double dx = end.px - start.px, dy = end.py - start.py;
            double lo = 0, hi = 1;
            if (dx != 0) {
                double a = (left - 1 - start.px) / dx, b = (right - start.px) / dx;
                lo = Math.max(lo, Math.min(a, b));
                hi = Math.min(hi, Math.max(a, b));
            } else if (start.px < left - 1 || start.px > right) return;
            if (dy != 0) {
                double a = (top - 1 - start.py) / dy, b = (bottom - start.py) / dy;
                lo = Math.max(lo, Math.min(a, b));
                hi = Math.min(hi, Math.max(a, b));
            } else if (start.py < top - 1 || start.py > bottom) return;
            if (lo > hi) return;
            double steps = Math.max(1, Math.ceil(Math.hypot(dx, dy) / 10));
            long first = (long) Math.ceil(lo * steps), last = (long) Math.floor(hi * steps);
            for (long i = first; i <= last; i++) {
                var dot = start.towards(end, i / steps);
                g.fill(dot.x() - 1, dot.y() - 1, dot.x() + 2, dot.y() + 2, color);
            }
        }
    }
}
