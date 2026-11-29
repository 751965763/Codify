package io.github.kevin.codify.converter;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mapstruct.Mapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 用真实 javac + MapStruct 处理器验证共享配置的编译期严格策略。 */
class MapStructStrictMappingTest {

    @TempDir
    Path classesDir;

    @Test
    void sharedConfigRejectsUnmappedTargetDuringCompilation() throws IOException {
        CompilationResult result = compileMapper("");

        assertFalse(result.success(), "共享配置下漏映射目标属性必须使编译失败");
        assertTrue(result.errors().stream().anyMatch(error ->
                        error.contains("Unmapped target property") && error.contains("missing")),
                "编译错误应明确指出漏映射的 missing 属性: " + result.errors());
    }

    @Test
    void explicitIgnoreMakesTheSameMappingCompile() throws IOException {
        CompilationResult result = compileMapper("@Mapping(target = \"missing\", ignore = true)");

        assertTrue(result.success(), "显式忽略 Service 管理的目标属性后应编译通过: " + result.errors());
        assertTrue(result.errors().isEmpty(), result.errors().toString());
    }

    private CompilationResult compileMapper(String methodMapping) throws IOException {
        String source = """
                package io.github.kevin.codify.converter.strictfixture;

                import io.github.kevin.codify.converter.BaseMapperConfig;
                import org.mapstruct.Mapper;
                import org.mapstruct.Mapping;

                public final class StrictMappingFixture {
                    public static class Source {
                        private String mapped;
                        public String getMapped() { return mapped; }
                        public void setMapped(String mapped) { this.mapped = mapped; }
                    }

                    public static class Target {
                        private String mapped;
                        private String missing;
                        public String getMapped() { return mapped; }
                        public void setMapped(String mapped) { this.mapped = mapped; }
                        public String getMissing() { return missing; }
                        public void setMissing(String missing) { this.missing = missing; }
                    }

                    @Mapper(config = BaseMapperConfig.class)
                    public interface TestMapper {
                        %s
                        Target map(Source source);
                    }
                }
                """.formatted(methodMapping);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "严格映射编译测试需要 JDK");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavaFileObject fixture = new SourceFileObject(source);
        boolean success;
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(
                diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            List<String> options = List.of(
                    "-proc:full",
                    "-processor", "org.mapstruct.ap.MappingProcessor",
                    "-processorpath", mapStructProcessorPath(),
                    "-classpath", System.getProperty("java.class.path"),
                    "-d", classesDir.toString(),
                    "-encoding", "UTF-8");
            List<JavaFileObject> compilationUnits = new ArrayList<>();
            compilationUnits.add(fixture);
            fileManager.getJavaFileObjectsFromPaths(List.of(
                    Path.of("src/main/java/io/github/kevin/codify/converter/BaseMapperConfig.java")))
                    .forEach(compilationUnits::add);
            success = compiler.getTask(null, fileManager, diagnostics, options, null,
                    compilationUnits).call();
        }
        List<String> errors = diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
                .map(message -> message == null ? "" : message)
                .toList();
        return new CompilationResult(success, errors);
    }

    private static String mapStructProcessorPath() {
        try {
            Path apiJar = Path.of(Mapper.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            String fileName = apiJar.getFileName().toString();
            assertTrue(fileName.startsWith("mapstruct-") && fileName.endsWith(".jar"),
                    "无法从 MapStruct API jar 文件名识别版本: " + apiJar);
            String version = fileName.substring("mapstruct-".length(), fileName.length() - ".jar".length());
            Path processorJar = apiJar.getParent().getParent().getParent()
                    .resolve("mapstruct-processor").resolve(version)
                    .resolve("mapstruct-processor-" + version + ".jar");
            assertTrue(Files.isRegularFile(processorJar), "缺少同版本 MapStruct 处理器: " + processorJar);
            return processorJar.toString();
        } catch (URISyntaxException exception) {
            throw new IllegalStateException("无法定位 MapStruct API jar", exception);
        }
    }

    private record CompilationResult(boolean success, List<String> errors) {
    }

    private static final class SourceFileObject extends SimpleJavaFileObject {
        private final String source;

        private SourceFileObject(String source) {
            super(URI.create("string:///io/github/kevin/codify/converter/strictfixture/StrictMappingFixture.java"),
                    JavaFileObject.Kind.SOURCE);
            this.source = source;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return source;
        }
    }
}
