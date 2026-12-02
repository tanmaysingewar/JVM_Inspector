package com.jvminspector.terminal;

import java.util.ArrayList;
import java.util.List;

/** Two samples per braille cell, four vertical dots per terminal row. */
public final class HistoryChart {
    private static final int[][] DOTS = {{0, 1, 2, 6}, {3, 4, 5, 7}};

    private HistoryChart() {}

    public static List<String> render(List<Double> values, int width, int height, double ceiling) {
        if (width <= 0 || height <= 0) return List.of();
        int[][] cells = new int[height][width];
        int visible = Math.min(values.size(), width * 2);
        int offset = width * 2 - visible;
        for (int i = 0; i < visible; i++) {
            double value = values.get(values.size() - visible + i);
            if (!Double.isFinite(value) || value < 0 || ceiling <= 0) continue;
            int x = offset + i;
            int dots = Math.max(1, (int) Math.round(Math.clamp(value / ceiling, 0, 1) * height * 4));
            for (int y = 0; y < dots; y++) {
                int fromTop = height * 4 - 1 - y;
                cells[fromTop / 4][x / 2] |= 1 << DOTS[x % 2][fromTop % 4];
            }
        }
        var rows = new ArrayList<String>(height);
        for (var row : cells) {
            var text = new StringBuilder(width);
            for (int cell : row) text.append(cell == 0 ? ' ' : (char) (0x2800 + cell));
            rows.add(text.toString());
        }
        return List.copyOf(rows);
    }

    public static double ceiling(List<Double> values, double minimum) {
        double maximum = values.stream().filter(Double::isFinite).mapToDouble(Double::doubleValue)
                .max().orElse(0);
        double step = Math.pow(10, Math.floor(Math.log10(Math.max(minimum, maximum)))) / 2;
        return Math.max(minimum, Math.ceil(maximum / step) * step);
    }
}
