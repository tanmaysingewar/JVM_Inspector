package com.jvminspector.monitoring;

import org.junit.jupiter.api.Test;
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
}
