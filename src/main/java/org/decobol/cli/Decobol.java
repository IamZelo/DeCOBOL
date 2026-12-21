package org.decobol.cli;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.decobol.parser.*;
import org.decobol.project.*;
import org.decobol.ir.*;

public final class Decobol {
    private Decobol() {}

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err, new ProLeapParserAdapter()));
    }

    public static int run(String[] args, PrintStream out, PrintStream err, CobolSourceParser parser) {
        if (args.length == 1 && args[0].equals("--help")) { help(out); return 0; }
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
        out.println("       decobol dependencies <project-dir> [--format FIXED|VARIABLE|TANDEM] [--copybook-dir dir] [--source-ext .cbl] [--copybook-ext .cpy] [--output dependencies.json]");
        out.println("       decobol --help");
        out.println("Exit codes: 0 parsed, 1 incomplete, 2 invalid arguments, 3 internal or output failure.");
    }
}
