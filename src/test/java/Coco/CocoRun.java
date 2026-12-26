package Coco;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Runs Coco/R in-process on a grammar, wired up as in {@link Coco#main}, but without exiting the
 * JVM and with the error messages captured.
 */
class CocoRun {
  static final Path FRAMES = Path.of("src/main/resources/Coco");

  final Parser parser;
  final Path outDir;
  private final ByteArrayOutputStream messages = new ByteArrayOutputStream();

  private CocoRun(Path grammar, Path outDir, Path frames, String pkg, String trace) {
    this.outDir = outDir;
    String srcDir = grammar.getParent().toString();

    parser = new Parser(new Scanner(grammar.toString()));
    parser.errors.errorStream = new PrintStream(messages, true, StandardCharsets.UTF_8);
    parser.trace = new Trace(outDir.toString());
    parser.tab = new Tab(parser);
    parser.dfa = new DFA(parser);
    parser.pgen = new ParserGen(parser);

    parser.tab.srcName = grammar.toString();
    parser.tab.srcDir = srcDir;
    parser.tab.nsName = pkg;
    parser.tab.frameDir = frames.toString();
    parser.tab.outDir = outDir.toString();
    parser.tab.setDDT(trace);

    try {
      parser.parse();
    } finally {
      parser.trace.close();
    }
  }

  /** Runs Coco/R on an existing grammar file. */
  static CocoRun onFile(Path grammar, Path outDir) {
    return new CocoRun(grammar, outDir, FRAMES, null, "");
  }

  /** Runs Coco/R on the given grammar text, using dir for all files. */
  static CocoRun on(Path dir, String grammar) throws IOException {
    return on(dir, FRAMES, null, "", grammar);
  }

  static CocoRun on(Path dir, Path frames, String pkg, String trace, String grammar)
      throws IOException {
    Path file = Files.writeString(dir.resolve("Test.atg"), grammar);
    return new CocoRun(file, dir, frames, pkg, trace);
  }

  int errorCount() {
    return parser.errors.count;
  }

  /** All reported errors and warnings. */
  String messages() {
    return messages.toString(StandardCharsets.UTF_8);
  }

  String scannerSource() throws IOException {
    return Files.readString(outDir.resolve("Scanner.java"));
  }

  String parserSource() throws IOException {
    return Files.readString(outDir.resolve("Parser.java"));
  }

  String traceOutput() throws IOException {
    return Files.readString(outDir.resolve("trace.txt"));
  }
}
