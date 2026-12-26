package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TraceTest {
  private static final String GRAMMAR =
      """
      COMPILER T
      CHARACTERS digit = "0123456789". letter = 'a'..'z'.
      TOKENS
        id  = letter {letter}.
        num = digit {digit} | digit CONTEXT("..").
        let = "let".
      PRAGMAS opt = '$'. (. .)
      PRODUCTIONS
      T = SYNC {A<out int n>} WEAK ';' (let | id) [ANY].
      A<.out int n.> = (. n = 0; .) num.
      END T.
      """;

  @TempDir Path dir;

  @Test
  void padsStrings() {
    Trace trace = new Trace(dir.toString());
    assertEquals("  ab", trace.formatString("ab", 4));
    assertEquals("ab  ", trace.formatString("ab", -4));
    assertEquals("abcd", trace.formatString("abcd", 2));
    assertEquals("abcd", trace.formatString("abcd", -2));
  }

  @Test
  void writesToTraceFile() throws IOException {
    Trace trace = new Trace(dir.toString());
    trace.write("a");
    trace.write("b", 3);
    trace.writeLine();
    trace.writeLine("c");
    trace.writeLine("d", -3);
    trace.close();
    assertEquals(List.of("a  b", "c", "d  "), Files.readAllLines(dir.resolve("trace.txt")));
  }

  @Test
  void createsNoFileWithoutOutput() {
    new Trace(dir.toString()).close();
    assertFalse(Files.exists(dir.resolve("trace.txt")));
  }

  @Test
  void reportsUnwritableFile() {
    Trace trace = new Trace(dir.resolve("missing").toString());
    assertThrows(FatalError.class, () -> trace.write("a"));
  }

  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '`',
      value = {
        "A, ---------- states ----------",
        "A, E(num         )",
        "A, context",
        "A, digit:    '0'..'9'",
        "F, First & follow symbols:",
        "F, first:   num",
        "G, Graph nodes:",
        "I, First: node = ",
        "J, ANY and SYNC sets:",
        "P, 6 terminals",
        "S, Symbol Table:",
        "S, `_let = \"let\".`",
        "X, Cross reference list:"
      })
  void switchesSelectTheOutput(String option, String expected) throws IOException {
    CocoRun run = CocoRun.on(dir, CocoRun.FRAMES, null, option, GRAMMAR);
    assertEquals(0, run.errorCount(), run::messages);
    String trace = run.traceOutput();
    assertTrue(trace.contains(expected), trace);
  }

  @Test
  void crossReferenceListsDefinitionsAsNegativeLines() throws IOException {
    CocoRun run = CocoRun.on(dir, CocoRun.FRAMES, null, "X", GRAMMAR);
    String line =
        run.traceOutput().lines().filter(l -> l.startsWith("  A ")).findFirst().orElseThrow();
    assertEquals(List.of("A", "-10", "9"), List.of(line.trim().split("\\s+")));
  }

  @Test
  void pragmaInTheGrammarEnablesOutput() throws IOException {
    assertTrue(CocoRun.on(dir, "$S\n" + GRAMMAR).traceOutput().contains("Symbol Table:"));
  }

  @Test
  void ownGrammarWithAllSwitches() throws IOException {
    Path grammar = Files.copy(Path.of("src/main/coco/Coco.atg"), dir.resolve("Coco.atg"));
    CocoRun run = CocoRun.on(dir, CocoRun.FRAMES, null, "AFGIJPSX", Files.readString(grammar));
    assertEquals(0, run.errorCount());
    // long symbol sets and reference lists are wrapped
    assertTrue(
        run.traceOutput()
            .lines()
            .dropWhile(l -> !l.startsWith("First & follow symbols:"))
            .takeWhile(l -> !l.startsWith("ANY and SYNC sets:"))
            .allMatch(l -> l.length() <= 80));
  }
}
