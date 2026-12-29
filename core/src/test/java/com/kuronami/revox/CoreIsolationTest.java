package com.kuronami.revox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

/**
 * Verifies that every class under {@code com.kuronami.revox.api} and
 * {@code com.kuronami.revox.core} is free of Minecraft / NeoForge / Forge / Fabric / Mojang /
 * JOML references, compiles with {@code --release 17}, and contains none of the removed effect
 * terms anywhere in main or test sources.
 */
public class CoreIsolationTest {
    private static final String[] FORBIDDEN_PACKAGES = {
            "net.minecraft",
            "net.neoforged",
            "net.minecraftforge",
            "net.fabricmc",
            "com.mojang",
            "org.joml"
    };

    @Test
    void apiAndCoreSourcesReferenceNoGameTypes() throws IOException {
        List<Path> files = collectMainSources();
        assertTrue(files.size() >= 15, "expected api/core sources, found " + files.size());
        for (Path file : files) {
            List<String> lines = Files.readAllLines(file);
            for (String line : lines) {
                String trimmed = line.trim();
                if (!trimmed.startsWith("import ")) {
                    continue;
                }
                for (String pkg : FORBIDDEN_PACKAGES) {
                    assertFalse(trimmed.contains(pkg),
                            file + " imports forbidden package " + pkg + ": " + trimmed);
                }
            }
        }
    }

    @Test
    void apiAndCoreSourcesCompileWithRelease17() throws IOException {
        List<Path> files = collectMainSources();
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "a JDK compiler is required to run this test");
        Path outDir = Files.createTempDirectory("revox-release17-check");
        List<String> args = new ArrayList<>();
        args.add("-d");
        args.add(outDir.toAbsolutePath().toString());
        args.add("--release");
        args.add("17");
        args.add("-proc:none");
        for (Path file : files) {
            args.add(file.toAbsolutePath().toString());
        }
        int exitCode = compiler.run(null, null, null, args.toArray(new String[0]));
        assertEquals(0, exitCode, "api/core sources must compile under --release 17");
    }

    @Test
    void removedEffectTermsAreAbsentFromMainAndTests() throws IOException {
        String[] forbiddenTerms = {
                "Fire" + "Plume",
                "Smoke" + "Cluster",
                "Particle" + "Engine"
        };
        Path root = coreRoot();
        List<Path> files = new ArrayList<>();
        files.addAll(collectMainSources());
        Path srcTest = root.resolve("src/test/java/com/kuronami/revox");
        assertTrue(Files.isDirectory(srcTest), "test root missing: " + srcTest);
        try (Stream<Path> walk = Files.walk(srcTest)) {
            files.addAll(walk.filter(p -> p.toString().endsWith(".java")).sorted().collect(Collectors.toList()));
        }
        assertTrue(files.size() >= 15, "expected main and test sources, found " + files.size());
        for (Path file : files) {
            String src = Files.readString(file);
            for (String term : forbiddenTerms) {
                assertFalse(src.contains(term), file + " contains forbidden term " + term);
            }
        }
    }

    private static Path coreRoot() {
        String prop = System.getProperty("revox.coreDir");
        return (prop != null && !prop.isEmpty())
                ? Paths.get(prop)
                : Paths.get("").toAbsolutePath();
    }

    private static List<Path> collectMainSources() throws IOException {
        Path root = coreRoot();
        Path srcMain = root.resolve("src/main/java/com/kuronami/revox");
        assertTrue(Files.isDirectory(srcMain), "source root missing: " + srcMain);
        try (Stream<Path> walk = Files.walk(srcMain)) {
            return walk
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> {
                        String rel = srcMain.relativize(p).toString().replace('\\', '/');
                        return rel.startsWith("api/") || rel.startsWith("core/");
                    })
                    .sorted()
                    .collect(Collectors.toList());
        }
    }
}
