package com.jvminspector.terminal;

import com.jvminspector.terminal.tabs.TabView;

import org.jline.utils.*;

import java.util.*;

/** One-based positions in the preview's 149-column article, below the three header rows. */
public final class InspectorGrid {
    public static final AttributedStyle
            TEXT = AttributedStyle.DEFAULT.backgroundRgb(0x1c1e20).foregroundRgb(0xd6d8d8),
            DIM = TEXT.foregroundRgb(0x98a1a5),
            MINT = TEXT.foregroundRgb(0x76e2cb),
            GOLD = TEXT.foregroundRgb(0xe9bb77),
            WHITE = TEXT.foregroundRgb(0xf1f3f4).bold(),
            SELECT = TEXT.backgroundRgb(0x304640).foregroundRgb(0xeefffa),
            ACTIVE = TEXT.backgroundRgb(0x76e2cb).foregroundRgb(0x102421).bold(),
            EDGE = TEXT.foregroundRgb(0x656e72);
    private static final AttributedStyle LOW_COLOR_SELECT =
            AttributedStyle.DEFAULT.background(6).foreground(0).bold();
    private final int width, height;
    public final AttributedStyle selection;
    private final AttributedStringBuilder[] rows;

    InspectorGrid(int columns, int lines, int colors) {
        // JLine rounds the preview green to neutral gray in the xterm palette.
        selection =
                colors >= 256 && colors < 16777216
                        ? SELECT.backgroundRgb(0x005f5f).bold()
                        : colors < 256 ? LOW_COLOR_SELECT : SELECT;
        width = columns;
        height = lines - 6;
        rows = new AttributedStringBuilder[lines];
        Arrays.setAll(rows, i -> new AttributedStringBuilder());
    }

    private int x(int column) {
        return Math.round((column - 1) * width / 149f);
    }

    private int y(int row) {
        return Math.round((row - 1) * height / 30f);
    }

    public int span(int col, int w) {
        return x(col + w) - x(col);
    }

    public int inside(int row, int h) {
        return Math.max(1, y(row + h) - y(row) - 2);
    }

    public static AttributedString line(String s, AttributedStyle style) {
        return new AttributedString(TabView.clean(s), style);
    }

    private static void pad(AttributedStringBuilder row, int to) {
        row.style(TEXT).append(" ".repeat(Math.max(0, to - row.columnLength())));
    }

    public void strip(int row, AttributedString left, AttributedString right) {
        var out = rows[row];
        int end = width - (row == rows.length - 1 ? 1 : 0);
        if (left.columnLength() + right.columnLength() + 1 > end && row != 0)
            right = AttributedString.EMPTY;
        int split = end - Math.min(end, right.columnLength());
        out.append(left.columnSubSequence(0, split));
        pad(out, split);
        out.style(AttributedStyle.DEFAULT).append(right.columnSubSequence(0, end));
    }

    public AttributedString styled(String value, int size) {
        boolean selected = value.startsWith("> ");
        if (selected) value = "▸ " + value.substring(2);
        var style = selected ? selection : TEXT;
        if (value.startsWith("#") || value.startsWith("~") || value.startsWith("!")) {
            style =
                    switch (value.charAt(0)) {
                        case '#' -> MINT;
                        case '~' -> GOLD;
                        default -> DIM;
                    };
            value = value.substring(1);
        }
        var out = new AttributedStringBuilder();
        var stateInk = style.foregroundRgb(value.contains("TIMED_WAITING") ? 0xe9bb77 : 0x76e2cb);
        int stateStart = value.indexOf("TIMED_WAITING");
        int stateLength = 13;
        if (stateStart < 0) {
            stateStart = value.indexOf("RUNNABLE");
            stateLength = 8;
        }
        int column = 0;
        for (char c : TabView.clean(value).toCharArray()) {
            var ink =
                    switch (c) {
                        case '░' -> style.foregroundRgb(0x41484c);
                        case '█' ->
                                style.foregroundRgb(
                                        style == GOLD || value.startsWith("Timed waiting")
                                                ? 0xe9bb77
                                                : 0x76e2cb);
                        case '▓' -> style.foregroundRgb(0xe9bb77);
                        case '▒' -> style.foregroundRgb(0x9cbeed);
                        default -> style;
                    };
            if ((!selected || selection != LOW_COLOR_SELECT)
                    && stateStart >= 0
                    && column >= stateStart
                    && column < stateStart + stateLength) ink = stateInk;
            out.style(ink).append(c);
            column++;
        }
        if (selected)
            out.style(selection).append(" ".repeat(Math.max(0, size - out.columnLength())));
        return out.toAttributedString();
    }

    public void panel(int col, int row, int w, int h, String title, List<String> content) {
        int size = span(col, w) - 4;
        paint(
                col,
                row,
                w,
                h,
                title,
                content.stream().limit(inside(row, h)).map(s -> styled(s, size)).toList());
    }

    public void paint(int col, int row, int w, int h, String title, List<AttributedString> content) {
        int start = x(col),
                size = span(col, w),
                top = 3 + y(row),
                bottom = Math.max(top + 2, 3 + y(row + h) - 1);
        var label = line(" " + title + " ", WHITE).columnSubSequence(0, size - 3);
        for (int i = top; i <= bottom; i++) {
            var out = rows[i];
            if (out.columnLength() > start)
                throw new IllegalStateException("Panels must be drawn left to right: " + title);
            pad(out, start);
            out.style(EDGE);
            if (i == top)
                // JLine applies the builder style over attributed spans, including their
                // backgrounds.
                out.append("┌─")
                        .style(AttributedStyle.DEFAULT)
                        .append(label)
                        .style(EDGE)
                        .append("─".repeat(size - 3 - label.columnLength()))
                        .append('┐');
            else if (i == bottom) out.append('└').append("─".repeat(size - 2)).append('┘');
            else {
                out.append("│ ").style(AttributedStyle.DEFAULT);
                if (i - top - 1 < content.size())
                    out.append(content.get(i - top - 1).columnSubSequence(0, size - 4));
                pad(out, start + size - 2);
                out.style(EDGE).append(" │");
            }
        }
    }

    List<AttributedString> finish() {
        for (int i = 0; i < rows.length; i++) pad(rows[i], width - (i == rows.length - 1 ? 1 : 0));
        return Arrays.stream(rows)
                .map(r -> r.toAttributedString().columnSubSequence(0, width))
                .toList();
    }
}
