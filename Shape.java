package dev.quillrivers;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** Geometry only: smoothing lines and measuring shapes. */
final class Shape {
    record Point(double x, double z) {}

    private Shape() {}

    /** Smooth curve (Catmull-Rom) through the points, sampled about every half block. */
    static List<Point> curve(List<BlockPos> p) {
        List<Point> out = new ArrayList<>();
        for (int i = 0; i < p.size() - 1; i++) {
            BlockPos a = p.get(Math.max(i - 1, 0));
            BlockPos b = p.get(i);
            BlockPos c = p.get(i + 1);
            BlockPos d = p.get(Math.min(i + 2, p.size() - 1));
            int steps = Math.max(2, (int) (Math.hypot(c.getX() - b.getX(), c.getZ() - b.getZ()) * 2));
            for (int s = 0; s < steps; s++) {
                double t = s / (double) steps;
                out.add(new Point(
                        spline(a.getX(), b.getX(), c.getX(), d.getX(), t) + 0.5,
                        spline(a.getZ(), b.getZ(), c.getZ(), d.getZ(), t) + 0.5));
            }
        }
        BlockPos last = p.get(p.size() - 1);
        out.add(new Point(last.getX() + 0.5, last.getZ() + 0.5));
        return out;
    }

    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t
                + (3 * b - a - 3 * c + d) * t * t * t);
    }

    static boolean inside(List<BlockPos> poly, double x, double z) {
        boolean in = false;
        for (int i = 0, j = poly.size() - 1; i < poly.size(); j = i++) {
            double xi = poly.get(i).getX() + 0.5, zi = poly.get(i).getZ() + 0.5;
            double xj = poly.get(j).getX() + 0.5, zj = poly.get(j).getZ() + 0.5;
            if ((zi > z) != (zj > z) && x < (xj - xi) * (z - zi) / (zj - zi) + xi) {
                in = !in;
            }
        }
        return in;
    }

    static double edgeDistance(List<BlockPos> poly, double x, double z) {
        double best = Double.MAX_VALUE;
        for (int i = 0, j = poly.size() - 1; i < poly.size(); j = i++) {
            double ax = poly.get(j).getX() + 0.5, az = poly.get(j).getZ() + 0.5;
            double dx = poly.get(i).getX() + 0.5 - ax, dz = poly.get(i).getZ() + 0.5 - az;
            double len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / len));
            best = Math.min(best, Math.hypot(x - ax - t * dx, z - az - t * dz));
        }
        return best;
    }
}
