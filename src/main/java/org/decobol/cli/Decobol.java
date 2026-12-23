package org.decobol.cli;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.decobol.parser.*;
import org.decobol.project.*;
import org.decobol.ir.*;
import org.decobol.verification.*;
import org.decobol.generation.*;
import java.time.Duration;

public final class Decobol {
    private Decobol() {}

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err, new ProLeapParserAdapter()));
    }

    public static int run(String[] args, PrintStream out, PrintStream err, CobolSourceParser parser) {
        if (args.length == 1 && args[0].equals("--help")) { help(out); return 0; }
        if (args.length >= 1 && args[0].equals("generate")) return generate(args, out, err, parser);
        if (args.length >= 1 && args[0].equals("verify")) return verify(args, out, err);
        if (args.length >= 1 && args[0].equals("dependencies")) return dependencies(args, out, err, parser);
        if (args.length < 2 || !(args[0].equals("analyze") || args[0].equals("ast") || args[0].equals("ir"))) { help(err); return 2; }
        Path source;
        try { source = Path.of(args[1]); }
        catch (java.nio.file.InvalidPathException e) { err.println("Invalid input path: " + e.getInput()); return 2; }
        SourceFormat format = SourceFormat.FIXED;
        Path output = null;
        for (int i = 2; i < args.length; i++) {
            if (args[i].equals("--format") && i + 1 < args.length) {
                try { format = SourceFormat.valueOf(args[++i]); }
                catch (IllegalArgumentException e) { err.println("Invalid format. Use FIXED, VARIABLE or TANDEM."); return 2; }
            } else if (args[i].equals("--output") && i + 1 < args.length) {
                try { output = Path.of(args[++i]); }
                catch (java.nio.file.InvalidPathException e) { err.println("Invalid output path: " + e.getInput()); return 2; }
            }
            else { err.println("Invalid argument: " + args[i]); help(err); return 2; }
        }
        try {
            ParseResult result;
            String json;
            if (args[0].equals("ir")) {
                if (!(parser instanceof CobolAstParser adapter)) { err.println("IR extraction unavailable"); return 3; }
                var request = new ParseRequest(source, format);
                var ir = new IrLowerer().lower(request, adapter.parseAst(request));
                json = IrReport.write(ir);
                if (output == null) out.println(json);
                else Files.writeString(output, json + System.lineSeparator());
                return ir.structuralStatus() == IrResult.StructuralStatus.VALID &&
                        ir.supportStatus() == IrResult.SupportStatus.SUPPORTED_SUBSET ? 0 : 1;
            } else if (args[0].equals("ast")) {
                if (!(parser instanceof CobolAstParser adapter)) { err.println("AST extraction unavailable"); return 3; }
                var ast = adapter.parseAst(new ParseRequest(source, format));
                result = ast.analysis();
                json = AstReport.write(source, ast);
            } else {
                result = parser.parse(new ParseRequest(source, format));
                json = AnalysisReport.write(source, result);
            }
            if (output == null) out.println(json);
            else Files.writeString(output, json + System.lineSeparator());
            return result.status() == ParseResult.Status.PARSED ? 0 : 1;
        } catch (Exception e) {
            err.println("Analysis failed: " + e.getMessage());
            return 3;
        }
    }

    private static int generate(String[] args, PrintStream out, PrintStream err, CobolSourceParser parser) {
        if (args.length < 2) { help(err); return 2; }
        if (!(parser instanceof CobolAstParser adapter)) { err.println("Generation AST extraction unavailable"); return 3; }
        try {
            Path source = Path.of(args[1]), outputDir = null, report = null;
            SourceFormat format = SourceFormat.FIXED; boolean verify = false;
            for (int i = 2; i < args.length; i++) {
                String flag = args[i];
                if (flag.equals("--verify")) { verify = true; continue; }
                if (++i == args.length) { err.println("Missing value for " + flag); return 2; }
                String value = args[i];
                switch (flag) {
                    case "--format" -> format = SourceFormat.valueOf(value);
                    case "--output-dir" -> outputDir = Path.of(value);
                    case "--report" -> report = Path.of(value);
                    default -> { err.println("Invalid argument: " + flag); return 2; }
                }
            }
            if (outputDir == null) { err.println("--output-dir is required"); return 2; }
            var result = new GenerationService(adapter).generate(source, format, outputDir, verify);
            String json = GenerationReport.write(result, outputDir);
            if (report == null) out.println(json); else Files.writeString(report, json + System.lineSeparator());
            if (result.status() == GenerationResult.Status.INFRASTRUCTURE_ERROR ||
                    result.verification() != null && (result.verification().status() == VerificationEngine.Status.TOOLCHAIN_UNAVAILABLE ||
                            result.verification().status() == VerificationEngine.Status.INFRASTRUCTURE_ERROR)) return 3;
            if (result.status() != GenerationResult.Status.GENERATED ||
                    verify && result.verification().status() != VerificationEngine.Status.MATCH) return 1;
            return 0;
        } catch (IllegalArgumentException ex) { err.println("Invalid generation argument: " + ex.getMessage()); return 2; }
        catch (Exception ex) { err.println("Generation failed: " + ex.getMessage()); return 3; }
    }

    private static int verify(String[] args, PrintStream out, PrintStream err) {
        if (args.length < 2) { help(err); return 2; }
        try {
            Path cobol = Path.of(args[1]), output = null, cobc = Path.of("cobc"), javac = Path.of("javac"), java = Path.of("java"), stdinFile = null;
            var sources = new ArrayList<Path>(); var includes = new ArrayList<Path>(); var programArgs = new ArrayList<String>();
            String main = null, id = cobol.getFileName().toString(), profile = VerificationRequest.PROFILE; boolean retain = false;
            long compileSeconds = 20, runSeconds = 5; int limit = 1_048_576;
            for (int i = 2; i < args.length; i++) {
                String flag = args[i];
                if (flag.equals("--retain-artifacts")) { retain = true; continue; }
                if (i + 1 == args.length) { err.println("Missing value for " + flag); return 2; }
                String value = args[++i];
                switch (flag) {
                    case "--java" -> sources.add(Path.of(value));
                    case "--main-class" -> main = value;
                    case "--case-id" -> id = value;
                    case "--reference-profile" -> profile = value;
                    case "--stdin-file" -> stdinFile = Path.of(value);
                    case "--arg" -> programArgs.add(value);
                    case "--copybook-dir" -> includes.add(Path.of(value));
                    case "--cobc" -> cobc = Path.of(value);
                    case "--javac" -> javac = Path.of(value);
                    case "--java-executable" -> java = Path.of(value);
                    case "--compile-timeout-seconds" -> compileSeconds = Long.parseLong(value);
                    case "--timeout-seconds" -> runSeconds = Long.parseLong(value);
                    case "--output-limit-bytes" -> limit = Integer.parseInt(value);
                    case "--format" -> { if (!value.equals("FIXED")) { err.println("Executable verification supports FIXED only"); return 2; } }
                    case "--output" -> output = Path.of(value);
                    default -> { err.println("Invalid argument: " + flag); return 2; }
                }
            }
            if (main == null || sources.isEmpty() || !main.matches("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)*")) {
                err.println("--java and a valid --main-class are required"); return 2;
            }
            var request = new VerificationRequest(id, profile, cobol, sources, main,
                    stdinFile == null ? new byte[0] : Files.readAllBytes(stdinFile), programArgs, includes,
                    Map.of(), Duration.ofSeconds(compileSeconds), Duration.ofSeconds(runSeconds), limit,
                    cobc, javac, java, retain);
            var result = new VerificationEngine().verify(request);
            String json = VerificationReport.write(result);
            if (output == null) out.println(json); else Files.writeString(output, json + System.lineSeparator());
            return switch (result.status()) {
                case MATCH -> 0;
                case MISMATCH, MATCHING_FAILURE, COBOL_COMPILATION_FAILED, JAVA_COMPILATION_FAILED,
                    COBOL_EXECUTION_FAILED, JAVA_EXECUTION_FAILED, TIMEOUT, OUTPUT_LIMIT_EXCEEDED -> 1;
                case TOOLCHAIN_UNAVAILABLE, INFRASTRUCTURE_ERROR -> 3;
            };
        } catch (IllegalArgumentException ex) { err.println("Invalid verification argument: " + ex.getMessage()); return 2; }
        catch (Exception ex) { err.println("Verification failed: " + ex.getMessage()); return 3; }
    }

    private static int dependencies(String[] args, PrintStream out, PrintStream err, CobolSourceParser parser) {
        if (args.length < 2) { help(err); return 2; }
        Path root;
        try { root = Path.of(args[1]); }
        catch (java.nio.file.InvalidPathException ex) { err.println("Invalid project path: " + ex.getInput()); return 2; }
        SourceFormat format = SourceFormat.FIXED;
        Path output = null;
        var copyDirs = new ArrayList<Path>();
        var sourceExt = new ArrayList<>(List.of(".cbl", ".cob"));
        var copyExt = new ArrayList<>(List.of(".cpy"));
        for (int i = 2; i < args.length; i++) {
            String flag = args[i];
            if (i + 1 >= args.length) { err.println("Missing value for " + flag); return 2; }
            String value = args[++i];
            try {
                switch (flag) {
                    case "--format" -> format = SourceFormat.valueOf(value);
                    case "--output" -> output = Path.of(value);
                    case "--copybook-dir" -> copyDirs.add(root.resolve(value).normalize());
                    case "--source-ext" -> sourceExt.add(extension(value));
                    case "--copybook-ext" -> copyExt.add(extension(value));
                    default -> { err.println("Invalid argument: " + flag); return 2; }
                }
            } catch (IllegalArgumentException ex) { err.println("Invalid value for " + flag + ": " + value); return 2; }
        }
        if (!(parser instanceof CobolAstParser adapter)) { err.println("Project AST extraction unavailable"); return 3; }
        try {
            var result = new ProjectAnalyzer(adapter).analyze(new ProjectAnalyzer.Options(root, format, sourceExt, copyExt, copyDirs));
            String json = DependencyReport.write(root, result);
            if (output == null) out.println(json);
            else Files.writeString(output, json + System.lineSeparator());
            return result.status() == ProjectResult.Status.COMPLETE ? 0 : 1;
        } catch (Exception ex) { err.println("Dependency analysis failed: " + ex.getMessage()); return 3; }
    }

    private static String extension(String value) {
        if (!value.matches("\\.?[A-Za-z0-9]+")) throw new IllegalArgumentException("extension");
        return value.startsWith(".") ? value : "." + value;
    }

    private static void help(PrintStream out) {
        out.println("Usage: decobol analyze <input.cbl> [--format FIXED|VARIABLE|TANDEM] [--output report.json]");
        out.println("       decobol ast <input.cbl> [--format FIXED|VARIABLE|TANDEM] [--output ast.json]");
        out.println("       decobol ir <input.cbl> [--format FIXED|VARIABLE|TANDEM] [--output ir.json]");
        out.println("       decobol generate <input.cbl> --output-dir <dir> [--format FIXED] [--verify] [--report generation.json]");
        out.println("       decobol dependencies <project-dir> [--format FIXED|VARIABLE|TANDEM] [--copybook-dir dir] [--source-ext .cbl] [--copybook-ext .cpy] [--output dependencies.json]");
        out.println("       decobol verify <input.cbl> --java <source.java> [--java <source.java>] --main-class <name> [--format FIXED] [--reference-profile GNUCOBOL_3_2_DEFAULT_FIXED] [--stdin-file path] [--arg value] [--copybook-dir dir] [--cobc path] [--javac path] [--java-executable path] [--compile-timeout-seconds n] [--timeout-seconds n] [--output-limit-bytes n] [--retain-artifacts] [--output report.json]");
        out.println("       decobol --help");
        out.println("Exit codes: 0 parsed, 1 incomplete, 2 invalid arguments, 3 internal or output failure.");
    }
}
