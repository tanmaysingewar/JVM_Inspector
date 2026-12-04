package com.jvminspector.terminal;

import com.jvminspector.monitoring.JVMMetrics;
import org.junit.jupiter.api.Test;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import static org.junit.jupiter.api.Assertions.*;

class MetricHistoryTest {
    private JVMMetrics metrics(int threads) {
        return new JVMMetrics(1, 1, 1048576, 2097152, 4194304, 0, 0, 8, threads, threads, List.of());
    }

    @Test
    void boundsHistoryAndKeepsNewestMeasurementsInChronologicalOrder() {
        List<MetricHistory.Sample> history = List.of();
        for (int i = 0; i < 200; i++) history = MetricHistory.append(history, metrics(i), OptionalDouble.of(i));
        assertEquals(180, history.size());
        assertEquals(20, history.getFirst().threads());
        assertEquals(199, history.getLast().threads());
        assertEquals(1.0, history.getLast().heapUsedMiB());
        var finalHistory = history;
        assertThrows(UnsupportedOperationException.class, () -> finalHistory.clear());
    }

    @Test
    void firstCpuSampleIsMissingRatherThanAFabricatedZero() {
        var history = MetricHistory.append(List.of(), metrics(2), OptionalDouble.empty());
        assertTrue(Double.isNaN(history.getFirst().cpuPercent()));
    }

    @Test
    void publishedStateDoesNotChangeWhenInputHistoryChanges() {
        var source = new ArrayList<MetricHistory.Sample>();
        source.add(new MetricHistory.Sample(12.5, 1, 3));
        var state = new LiveJvmMonitor.State(metrics(3), OptionalDouble.of(12.5), LocalTime.NOON, null, source, List.of());
        source.clear();
        assertEquals(1, state.history().size());
        assertThrows(UnsupportedOperationException.class, () -> state.history().clear());
    }
}
