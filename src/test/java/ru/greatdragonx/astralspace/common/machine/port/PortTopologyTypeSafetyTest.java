package ru.greatdragonx.astralspace.common.machine.port;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.*;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class PortTopologyTypeSafetyTest {
    private static final String IMPORTS = """
        import java.util.List;
        import java.util.Set;
        import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
        import ru.greatdragonx.astralspace.common.machine.port.PortRule;
        import ru.greatdragonx.astralspace.common.machine.port.PortRules;
        import ru.greatdragonx.astralspace.common.machine.port.PortRuntimeValidator;
        import ru.greatdragonx.astralspace.common.machine.port.PortTopology;
        import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
        import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
        import ru.greatdragonx.astralspace.common.item.port.ItemPortId;
        import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;
        import ru.greatdragonx.astralspace.common.fluid.port.FluidPortId;
        import ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode;
        import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;
        """;

    @TempDir
    Path outputDirectory;

    // RPTOP-01, RPVALID-01
    @Test
    void shouldCompileMatchingTypedTopologyAndRules() throws Exception {
        CompilationResult result = compile("""
            EnergyPortId id = new EnergyPortId("north");
            PortPoint<EnergyPortId> point = new PortPoint<>(id, null, null);
            PortTopology<EnergyPortId> topology = new PortTopology<>(List.of(point));
            topology.resolvePort(id, null, null);
            java.util.Optional<EnergyPortId> found = topology.findPort(null, null, null, null);
            PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(FIXED, List.of());
            PortRuntimeValidator.validate(rules, topology, EnergyPortMode.DISABLED);
            """);
        assertTrue(result.success(), result.diagnostics());
    }

    // RPTOP-01
    @Test
    void shouldRejectForeignResourceIdInResolvePort() throws Exception {
        assertRejected("""
            PortTopology<EnergyPortId> topology = new PortTopology<>(List.of());
            topology.resolvePort(new ItemPortId("north"), null, null);
            """);
    }

    // RPTOP-01
    @Test
    void shouldRejectForeignResourcePointInTypedTopology() throws Exception {
        assertRejected("""
            PortPoint<ItemPortId> point = new PortPoint<>(new ItemPortId("north"), null, null);
            PortTopology<EnergyPortId> topology = new PortTopology<>(List.of(point));
            """);
    }

    // RPVALID-01
    @Test
    void shouldRejectRulesAndTopologyFromDifferentResources() throws Exception {
        assertRejected("""
            PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(FIXED, List.of());
            PortTopology<FluidPortId> topology = new PortTopology<>(List.of());
            PortRuntimeValidator.validate(rules, topology, EnergyPortMode.DISABLED);
            """);
    }

    // RPVALID-01
    @Test
    void shouldRejectDisabledModeFromDifferentResource() throws Exception {
        assertRejected("""
            PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(FIXED, List.of());
            PortTopology<EnergyPortId> topology = new PortTopology<>(List.of());
            PortRuntimeValidator.validate(rules, topology, ItemPortMode.DISABLED);
            """);
    }

    private void assertRejected(String statements) throws Exception {
        CompilationResult result = compile(statements);
        assertFalse(result.success(), "Compilation unexpectedly succeeded");
        assertTrue(result.hasError(), result.diagnostics());
    }

    private CompilationResult compile(String statements) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "The tests require a JDK with the Java compiler");

        String classpath = System.getProperty("astralspace.test.compileClasspath");
        assertNotNull(classpath, "Test compilation classpath must be supplied by Gradle");
        String source =
            IMPORTS + "class PortTopologyTypeProbe { void probe() {\n" + statements + "\n} }";
        JavaFileObject unit = new SimpleJavaFileObject(
            URI.create(
                "string:///PortTopologyTypeProbe.java"), JavaFileObject.Kind.SOURCE
        )
        {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        };

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(
            diagnostics,
            Locale.ROOT,
            null
        ))
        {
            boolean success = Boolean.TRUE.equals(compiler.getTask(
                null,
                files,
                diagnostics,
                List.of("-proc:none", "-classpath", classpath, "-d", outputDirectory.toString()),
                null,
                List.of(unit)
            ).call());

            boolean hasError = diagnostics.getDiagnostics().stream().anyMatch(diagnostic ->
                diagnostic.getKind() ==
                    Diagnostic.Kind.ERROR);
            String messages = diagnostics.getDiagnostics()
                .stream()
                .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
                .collect(Collectors.joining("\n"));
            return new CompilationResult(success, hasError, messages);
        }
    }

    private record CompilationResult(boolean success, boolean hasError, String diagnostics) {}
}
