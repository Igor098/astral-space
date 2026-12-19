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

class PortRuleTypeSafetyTest {
    private static final String IMPORTS = """
        import java.util.List;
        import java.util.Set;
        import ru.greatdragonx.astralspace.common.machine.port.PortRule;
        import ru.greatdragonx.astralspace.common.machine.port.PortRules;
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

    @Test
    void shouldCompileMatchingResourceIdAndModePairs() throws Exception {
        CompilationResult result = compile("""
            PortRule<EnergyPortId, EnergyPortMode> energy = new PortRule<>(
                new EnergyPortId("north"), EnergyPortMode.INPUT, Set.of(EnergyPortMode.INPUT));
            PortRule<ItemPortId, ItemPortMode> item = new PortRule<>(
                new ItemPortId("north"), ItemPortMode.INPUT, Set.of(ItemPortMode.INPUT));
            PortRule<FluidPortId, FluidPortMode> fluid = new PortRule<>(
                new FluidPortId("north"), FluidPortMode.INPUT, Set.of(FluidPortMode.INPUT));

            PortRules<EnergyPortId, EnergyPortMode> energyRules =
                new PortRules<>(FIXED, List.of(energy));
            PortRules<ItemPortId, ItemPortMode> itemRules =
                new PortRules<>(FIXED, List.of(item));
            PortRules<FluidPortId, FluidPortMode> fluidRules =
                new PortRules<>(FIXED, List.of(fluid));
            """);
        assertTrue(result.success(), result.diagnostics());
    }

    @Test
    void shouldRejectIncompatibleExplicitPortRuleType() throws Exception {
        assertRejected("""
            PortRule<EnergyPortId, ItemPortMode> rule = null;
            """);
    }

    @Test
    void shouldRejectIncompatibleInferredPortRuleType() throws Exception {
        assertRejected("""
            var rule = new PortRule<>(
                new EnergyPortId("north"), ItemPortMode.INPUT, Set.of(ItemPortMode.INPUT));
            """);
    }

    @Test
    void shouldRejectIncompatibleExplicitPortRulesType() throws Exception {
        assertRejected("""
            PortRules<FluidPortId, EnergyPortMode> rules = null;
            """);
    }

    @Test
    void shouldRejectForeignResourceRuleInTypedPortRules() throws Exception {
        assertRejected("""
            PortRule<ItemPortId, ItemPortMode> item = new PortRule<>(
                new ItemPortId("north"), ItemPortMode.INPUT, Set.of(ItemPortMode.INPUT));
            PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(FIXED, List.of(item));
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

        String classpath = Path.of(PortRule.class.getProtectionDomain()
            .getCodeSource()
            .getLocation()
            .toURI()).toString();
        String source =
            IMPORTS + "class PortRuleTypeProbe { void probe() {\n" + statements + "\n} }";
        JavaFileObject unit = new SimpleJavaFileObject(
            URI.create("string:///PortRuleTypeProbe.java"),
            JavaFileObject.Kind.SOURCE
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
