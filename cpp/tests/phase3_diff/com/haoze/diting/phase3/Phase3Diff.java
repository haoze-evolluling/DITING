package com.haoze.diting.phase3;

import com.haoze.diting.core.rule.RuleIndexNative;
import com.haoze.diting.core.rule.RuleSnapshotNative;
import com.haoze.diting.core.rule.RustRuleIndexCompiler;
import com.haoze.diting.rule.RuleImportNative;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Comparator;
import java.util.stream.Stream;

public final class Phase3Diff {
    private static final RustRuleIndexCompiler COMPILER = new RustRuleIndexCompiler();
    private static final RuleSnapshotNative SNAPSHOT = new RuleSnapshotNative();
    private static final RuleIndexNative INDEX = new RuleIndexNative();
    private static final RuleImportNative IMPORT = new RuleImportNative();

    public static void main(String[] args) throws Exception {
        System.load(args[0]);
        BufferedReader reader =
                new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            String label = parts[0];
            String method = parts[1];
            String first = parts.length > 2 ? parts[2] : "null";
            String second = parts.length > 3 ? parts[3] : "null";
            String third = parts.length > 4 ? parts[4] : "null";
            String result;
            try {
                result = dispatch(method, first, second, third);
            } catch (Throwable error) {
                result = "ERROR:" + error.getClass().getName() + ":" + error.getMessage();
            }
            System.out.println(label + "\t" + result);
        }
    }

    private static String dispatch(String method, String first, String second, String third)
            throws Exception {
        return switch (method) {
            case "ruleCompilerCompile" ->
                    encodeBytes(COMPILER.compile(decodeBytes(first), parseFlag(second)));
            case "ruleCompilerCompileFile" ->
                    encodeOptionalBytes(compileFile(first, second, third));
            case "snapshotBuild" -> encodeBytes(SNAPSHOT.build(decodeBytes(first)));
            case "snapshotBuildFile" -> encodeOptionalBytes(buildFile(first, second));
            case "indexPaths" ->
                    encodeBytes(INDEX.paths(Integer.parseInt(first)));
            case "indexDtriValidate" -> encodeBytes(INDEX.dtriValidate(decodeBytes(first)));
            case "indexSnapshotPlan" -> encodeBytes(INDEX.snapshotPlan(decodeBytes(first)));
            case "indexTriePaths" -> encodeBytes(INDEX.triePaths(decodeBytes(first)));
            case "indexAppAllowlist" -> encodeBytes(INDEX.appAllowlist(decodeBytes(first)));
            case "indexRuleFingerprint" -> encodeBytes(INDEX.ruleFingerprint(decodeBytes(first)));
            case "indexRewriteRules" -> encodeBytes(INDEX.rewriteRules(decodeBytes(first)));
            case "ruleImportCall" -> encodeBytes(IMPORT.call(decodeBytes(first)));
            default -> throw new IllegalArgumentException("unknown method " + method);
        };
    }

    private static boolean parseFlag(String token) {
        return "1".equals(token) || "true".equals(token);
    }

    private static byte[] compileFile(String inputToken, String flag, String outputMode)
            throws Exception {
        Path dir = Files.createTempDirectory("diting-phase3-file-");
        try {
            Path input = prepareInput(dir, inputToken);
            Path output = prepareOutput(dir, outputMode);
            boolean ok = COMPILER.compileFile(
                    input == null ? null : input.toString(),
                    output == null ? null : output.toString(),
                    parseFlag(flag));
            if (!ok || output == null || !Files.isRegularFile(output)) {
                return null;
            }
            return Files.readAllBytes(output);
        } finally {
            deleteTree(dir);
        }
    }

    private static byte[] buildFile(String inputToken, String outputMode) throws Exception {
        Path dir = Files.createTempDirectory("diting-phase3-file-");
        try {
            Path input = prepareInput(dir, inputToken);
            Path output = prepareOutput(dir, outputMode);
            boolean ok = SNAPSHOT.buildFile(
                    input == null ? null : input.toString(),
                    output == null ? null : output.toString());
            if (!ok || output == null || !Files.isRegularFile(output)) {
                return null;
            }
            return Files.readAllBytes(output);
        } finally {
            deleteTree(dir);
        }
    }

    private static Path prepareInput(Path dir, String token) throws Exception {
        if ("null".equals(token)) {
            return null;
        }
        Path input = dir.resolve("input.bin");
        if ("missing".equals(token)) {
            return input;
        }
        Files.write(input, Base64.getDecoder().decode(token));
        return input;
    }

    private static Path prepareOutput(Path dir, String mode) throws Exception {
        if ("null".equals(mode)) {
            return null;
        }
        if ("dir".equals(mode)) {
            return dir;
        }
        if ("missing-parent".equals(mode)) {
            return dir.resolve("missing").resolve("out.bin");
        }
        return dir.resolve("out.bin");
    }

    private static void deleteTree(Path dir) throws Exception {
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (Exception ignored) {
                }
            });
        }
    }

    private static byte[] decodeBytes(String token) {
        if ("null".equals(token)) {
            return null;
        }
        return Base64.getDecoder().decode(token);
    }

    private static String encodeBytes(byte[] value) {
        if (value == null) {
            return "null";
        }
        return Base64.getEncoder().encodeToString(value);
    }

    private static String encodeOptionalBytes(byte[] value) {
        if (value == null) {
            return "0";
        }
        return "1:" + Base64.getEncoder().encodeToString(value);
    }
}
