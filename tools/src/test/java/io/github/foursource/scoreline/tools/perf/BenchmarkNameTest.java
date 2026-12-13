package io.github.foursource.scoreline.tools.perf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

public class BenchmarkNameTest {
    private static final String ROOT = "io.github.foursource.scoreline.";

    // T-608: the ID cut to two digits; words run together
    @Test
    public void t608_readsTheNamesFromTheMethod() {
        assertEquals(new BenchmarkName("b03", "typical frame", "TabViewFrame", "client.ui.tabview"), BenchmarkName.of(ROOT + "client.ui.tabview.TabViewFrameBenchmark.b03_typicalFrame"));
        assertEquals(new BenchmarkName("b120", "x2 y", "Other", "net"), BenchmarkName.of(ROOT + "net.Other.b120_x2Y"));
    }

    // T-609: the first match wins instead of the longest; a package is matched by its first letters
    @ParameterizedTest
    @CsvSource({ "client.ui.tabview, TAB list", "client.ui.text, Texts", "client, Client", "net.payload, Network", "server, Server", "network, network", "client.ui.graph, Client" })
    public void t609_namesTheAreaByTheLongestPackage(String packageName, String area) {
        assertEquals(area, new BenchmarkName("b01", "", "", packageName).area());
    }
}
