package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Tests the errors and warnings that Coco/R reports for problematic grammars. */
class GrammarDiagnosticsTest {
  private static final String CHARS = "CHARACTERS d = \"0123456789\". l = 'a'..'z'.\n";
  private static final String TOKENS = CHARS + "TOKENS num = d {d}. id = l {l}.\n";

  @TempDir Path dir;

  private static String grammar(String declarations, String productions) {
    return "COMPILER T\n" + declarations + "\nPRODUCTIONS\n" + productions + "\nEND T.\n";
  }

  private void assertError(String expected, String grammar) throws IOException {
    CocoRun run = CocoRun.on(dir, grammar);
    assertTrue(run.messages().contains(expected), run::messages);
    assertTrue(run.errorCount() > 0);
    assertFalse(Files.exists(dir.resolve("Parser.java")), "must not generate a parser");
  }

  static Stream<Arguments> declarationErrors() {
    return Stream.of(
        arguments("name declared twice", "CHARACTERS a = 'a'. a = 'b'."),
        arguments("character set must not be empty", "CHARACTERS a = 'a' - 'a'."),
        arguments("undefined name", "CHARACTERS a = 'a' + b."),
        arguments("invalid SimSet", "CHARACTERS a = ."),
        arguments("unacceptable character value", "CHARACTERS a = '\\u00410'."),
        arguments("bad escape sequence in string or character", "CHARACTERS a = \"\\q\"."),
        arguments("bad escape sequence in string or character", "CHARACTERS a = \"\\u00\"."),
        arguments("bad escape sequence in string or character", "CHARACTERS a = \"\\u00zz\"."),
        arguments("name declared twice", "TOKENS a = 'a'. a = 'b'."),
        arguments("undefined name", "TOKENS a = b."),
        arguments("token might be empty", CHARS + "TOKENS a = {d}."),
        arguments("contents of {...} must not be deletable", CHARS + "TOKENS a = l {[d]}."),
        arguments("empty token not allowed", "TOKENS a = \"\"."),
        arguments("literal tokens must not contain blanks", "TOKENS a = \"a b\"."),
        arguments("a literal must not be declared with a structure", "TOKENS \"a\" = \"b\"."),
        arguments("token string declared twice", "TOKENS a = \"x\". b = \"x\"."),
        arguments("cannot be distinguished", CHARS + "TOKENS a = d. b = d."),
        arguments("cannot be distinguished", CHARS + "TOKENS a = 'x' 'y' ['z']. b = \"xy\"."),
        arguments("semantic action not allowed here", "TOKENS a = 'a'. (. foo(); .)"),
        arguments(
            "comment delimiters must be 1 or 2 characters long", "COMMENTS FROM \"abc\" TO \"x\""),
        arguments("comment delimiters must not be structured", "COMMENTS FROM ['a'] TO \"x\""),
        arguments(
            "character set contains more than 1 character", CHARS + "COMMENTS FROM d TO \"x\""));
  }

  @ParameterizedTest(name = "{0}: {1}")
  @MethodSource
  void declarationErrors(String expected, String declarations) throws IOException {
    assertError(expected, grammar(declarations, "T = \"t\"."));
  }

  static Stream<Arguments> productionErrors() {
    return Stream.of(
        arguments("name declared twice", "T = num. T = id."),
        arguments("this symbol kind not allowed on left side of production", "T = num. num = id."),
        arguments("only terminals may be weak", "T = WEAK A. A = num."),
        arguments("a literal must not have attributes", "T = \"x\"<a>."),
        arguments("attribute mismatch between declaration and use", "T = A<1>. A = num."),
        arguments("attribute mismatch between declaration and use", "T = A. A<int i> = num."),
        arguments("attribute mismatch between declaration and use", "A<out int i> = num. T = A."),
        arguments(
            "-- line 6 col 29: out variable n declared with different types",
            "T = A<out int n> A<out long n>. A<out int i> = num (. i = 0; .)."),
        arguments(
            "out variable n declared with different types",
            "T = A<out List<String> n> | id A<.out List<Integer> n.>. A<out int i> = num."),
        arguments(
            "out variable n declared with different types",
            "T = B<out int x>. B<out int n> = A<out long n>. A<out int i> = num."),
        arguments("out variable must not be var", "T = A<out var n>. A<out int i> = num."),
        arguments("attribute mismatch between declaration and use", "T = A<out int n>. A = num."),
        arguments("grammar symbol must not have attributes", "T<int i> = num."),
        arguments("missing production for grammar name", "A = num."),
        arguments("missing end of previous semantic action", "T = num (. a(); (. b(); .)."),
        arguments("bad string in semantic action", "T = num (. \"a\n .)."),
        arguments("bad string in attributes", "T = A<\"a\n>. A<String s> = num."),
        arguments("  No production for A", "T = A."),
        arguments("  A cannot be derived to terminals", "T = A. A = num A."),
        arguments("  A --> B", "T = A. A = B | num. B = [num] A."));
  }

  @ParameterizedTest(name = "{0}: {1}")
  @MethodSource
  void productionErrors(String expected, String productions) throws IOException {
    assertError(expected, grammar(TOKENS, productions));
  }

  static Stream<Arguments> warnings() {
    return Stream.of(
        arguments("  A deletable", "T = A num. A = [id]."),
        arguments("  A cannot be reached", "T = num. A = id."),
        arguments("LL1 warning in T: num is start of several alternatives", "T = num | num id."),
        arguments(
            "LL1 warning in T: num is start & successor of deletable structure", "T = [num] num."),
        arguments(
            "LL1 warning in T: contents of [...] or {...} must not be deletable",
            "T = {[num]} id."),
        arguments("LL1 warning in T: an ANY node that matches no symbol", "T = {ANY} ANY."),
        arguments("Misplaced resolver: no LL(1) conflict", "T = IF(a()) num | id."),
        arguments("Misplaced resolver: no LL(1) conflict", "T = [IF(a()) num] id."),
        arguments("Misplaced resolver: no alternative", "T = IF(a()) num."),
        arguments("Resolver will never be evaluated", "T = num | IF(a()) num id."));
  }

  @ParameterizedTest(name = "{0}: {1}")
  @MethodSource
  void warnings(String expected, String productions) throws IOException {
    CocoRun run = CocoRun.on(dir, grammar(TOKENS, productions));
    assertTrue(run.messages().contains(expected), run::messages);
    assertEquals(0, run.errorCount(), run::messages);
    assertTrue(Files.exists(dir.resolve("Parser.java")), "warnings must not prevent generation");
  }

  @Test
  void validGrammarHasNoDiagnostics() throws IOException {
    CocoRun run = CocoRun.on(dir, grammar(TOKENS, "T = num {\",\" num} | IF(a()) id | id num."));
    assertEquals("", run.messages());
  }

  @Test
  void resolverSuppressesLl1Warning() throws IOException {
    CocoRun run = CocoRun.on(dir, grammar(TOKENS, "T = IF(a(b)) num | num id."));
    assertEquals("", run.messages());
  }

  @Test
  void undefinedLiteralWithoutGeneratedScanner() throws IOException {
    // a token without a definition signals that the scanner is written by hand
    assertError("undefined string in production", grammar("TOKENS a", "T = a \"x\"."));
  }

  @Test
  void noScannerIsGeneratedForUndefinedTokens() throws IOException {
    CocoRun run = CocoRun.on(dir, grammar("TOKENS a b", "T = a b."));
    assertEquals(0, run.errorCount(), run::messages);
    assertTrue(Files.exists(dir.resolve("Parser.java")));
    assertFalse(Files.exists(dir.resolve("Scanner.java")));
  }

  @Test
  void grammarNameMustMatch() throws IOException {
    assertError("name does not match grammar name", "COMPILER T PRODUCTIONS T = \"t\". END Other.");
  }

  @Test
  void syntaxErrorsContainThePosition() throws IOException {
    assertError("-- line 2 col 9: \".\" expected", "COMPILER T PRODUCTIONS\nT = \"t\" ). END T.");
  }
}
