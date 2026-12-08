package org.decobol.cli;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.decobol.parser.*;

public final class Decobol {
    private Decobol() {}

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err, new ProLeapParserAdapter()));
    }

    public static int run(String[] args, PrintStream out, PrintStream err, CobolSourceParser parser) {
        if (args.length == 1 && args[0].equals("--help")) { help(out); return 0; }
        if (args.length < 2 || !(args[0].equals("analyze") || args[0].equals("ast"))) { help(err); return 2; }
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
            if (args[0].equals("ast")) {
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

    private static void help(PrintStream out) {
        out.println("Usage: decobol analyze <input.cbl> [--format FIXED|VARIABLE|TANDEM] [--output report.json]");
        out.println("       decobol ast <input.cbl> [--format FIXED|VARIABLE|TANDEM] [--output ast.json]");
        out.println("       decobol --help");
        out.println("Exit codes: 0 parsed, 1 incomplete, 2 invalid arguments, 3 internal or output failure.");
    }
}
