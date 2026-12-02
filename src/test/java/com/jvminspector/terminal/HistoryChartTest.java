package com.jvminspector.terminal;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class HistoryChartTest {
    @Test
    void newestSamplesAppearOnRightWithoutInventingEarlierData() {
        assertEquals(List.of("  ⢸"), HistoryChart.render(List.of(10.0), 3, 1, 10));
        assertEquals(List.of("⣿"), HistoryChart.render(List.of(10.0, 10.0), 1, 1, 10));
    }

    @Test
    void unavailableSamplesLeaveGapsAndZeroHasOnlyABaselineDot() {
        assertEquals(List.of(" "), HistoryChart.render(List.of(Double.NaN, -1.0), 1, 1, 10));
        assertEquals(List.of("⢀"), HistoryChart.render(List.of(0.0), 1, 1, 10));
    }

    @Test
    void keepsOnlyVisibleSamplesAndClampsAtChartCeiling() {
        assertEquals(List.of("⣿"), HistoryChart.render(List.of(0.0, 0.0, 20.0, 20.0), 1, 1, 10));
        var graph = HistoryChart.render(List.of(1.0, 3.0, Double.NaN), 5, 4, 5);
        assertEquals(4, graph.size());
        assertTrue(graph.stream().allMatch(row -> row.length() == 5));
        assertEquals(List.of(), HistoryChart.render(List.of(1.0), 0, 4, 5));
    }

    @Test
    void scaleRemainsFiniteForEmptyAndUnavailableHistoryAndContainsRealPeaks() {
        assertEquals(5, HistoryChart.ceiling(List.of(), 5));
        assertEquals(5, HistoryChart.ceiling(List.of(Double.NaN), 5));
        assertTrue(HistoryChart.ceiling(List.of(12.5, 31.7), 5) >= 31.7);
        assertTrue(Double.isFinite(HistoryChart.ceiling(List.of(0.0), 1)));
    }
}
