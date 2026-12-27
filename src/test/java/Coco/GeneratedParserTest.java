package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/** End-to-end tests, which compile generated scanners and parsers and run them. */
class GeneratedParserTest {
  private static final String LETTERS_AND_DIGITS =
      "CHARACTERS digit = \"0123456789\". letter = 'a'..'z'.\n";

  private static final String CALC =
      """
      import java.util.*;
      COMPILER Calc
        public List<Integer> results = new ArrayList<Integer>();
        public Map<String, Integer> vars = new TreeMap<String, Integer>();
        public int pragmas = 0;
      CHARACTERS
        digit  = "0123456789".
        letter = 'a'..'z'.
      TOKENS
        ident  = letter {letter | digit}.
        number = digit {digit}.
        let    = "let".
      PRAGMAS
        flag = '#' letter {letter}. (. pragmas++; .)
      COMMENTS FROM "/*" TO "*/" NESTED
      COMMENTS FROM "{" TO "}" NESTED
      IGNORE '\\n' + '\\r'
      PRODUCTIONS
      Calc = {Stat}.
      Stat (. int n; String name; .)
      = SYNC
        ( "print" Expr<out n>             (. results.add(n); .)
        | let ident                       (. name = t.val; .)
          '=' Expr<out n>                 (. vars.put(name, n); .)
        )
        WEAK ';'.
      Expr<out int n> (. int m; .)
      = Term<out n>
        { '+' Term<out m>                 (. n += m; .)
        | '-' Term<.out m.>               (. n -= m; .)
        }.
      Term<out int n> (. int m; .)
      = Factor<out n, 1> {'*' Factor<out m, 1> (. n *= m; .)}.
      Factor<out int n, int sign>         (. n = 0; .)
      = number                            (. n = sign * Integer.parseInt(t.val); .)
      | ident                             (. if (!vars.containsKey(t.val)) semErr("undefined " + t.val);
                                             else n = sign * vars.get(t.val); .)
      | '-' Factor<out n, -sign>
      | '(' Expr<out n> ')'               (. n *= sign; .).
      END Calc.
      """;

  @TempDir Path dir;

  private CocoRun generate(String grammar) throws Exception {
    CocoRun run = CocoRun.on(dir, CocoRun.FRAMES, "gen", "", grammar);
    assertEquals(0, run.errorCount(), run::messages);
    return run;
  }

  private GeneratedParser parse(String grammar, String input) throws Exception {
    return GeneratedParser.parse(generate(grammar), "gen", input);
  }

  @Test
  void calculatorEvaluatesExpressions() throws Exception {
    GeneratedParser p =
        parse(
            CALC,
            """
            let x1 = 2 + 3 * 4;   /* comment /* nested */ */
            #flag print x1;       { another { nested } one }
            print -(x1 - 4) * 2; #a #b
            """);
    assertEquals("", p.messages());
    assertEquals("[14, -20]", p.get("results").toString());
    assertEquals("{x1=14}", p.get("vars").toString());
    assertEquals(3, p.get("pragmas"));
  }

  @Test
  void calculatorReportsErrorsAndRecovers() throws Exception {
    GeneratedParser p =
        parse(
            CALC,
            """
            print 1 + ;
            print y;
            print 2 print 3;
            ) print 4;
            """);
    assertEquals(
        """
        -- line 1 col 11: invalid Factor
        -- line 2 col 7: undefined y
        -- line 3 col 9: ";" expected
        -- line 4 col 1: EOF expected
        """,
        p.messages().replace(System.lineSeparator(), "\n"));
    assertEquals(4, p.errorCount());
    assertEquals("[1, 0, 2, 3]", p.get("results").toString());
  }

  /** Parses input with productions for T, which can use Num, Pair, and the field s. */
  private GeneratedParser parseWithOut(String productions, String input) throws Exception {
    return parse(
        "import java.util.*;\nCOMPILER T public String s = \"\"; int[] a = new int[2];\n"
            + LETTERS_AND_DIGITS
            + "TOKENS id = letter {letter}. num = digit {digit}.\nPRODUCTIONS\n"
            + productions
            + "\nNum<out int n> = num (. n = Integer.parseInt(t.val); .).\n"
            + "Scaled<out int n, int f> = Num<out n> (. n *= f; .).\n"
            + "Pair<out Map<String, List<Integer>> m> (. m = new TreeMap<>(); .)\n"
            + "  = id Num<out int n> (. m.put(t.val, List.of(n)); .).\nEND T.",
        input);
  }

  static Stream<Arguments> typedOutDeclaresVariable() {
    return Stream.of(
        // the same variable in several places and blocks, visible in the whole production
        arguments("T = Num<out int n> {',' Num<out int n>} (. s += n; .).", "1,2,3", "3"),
        arguments("T = (Num<out int n> | '-' Scaled<out int n, -1>) (. s += n; .).", "- 4", "-4"),
        arguments("T = ['-' Num<out int n>] (. s += n; .) id.", "x", "0"),
        // with and without type
        arguments("T = Num<out int n> (. s += n; .) ',' Num<out n> (. s += n; .).", "1,2", "12"),
        arguments("T = Num<out n> (. s += n; .) [',' Num<out int n> (. s += n; .)].", "1,2", "12"),
        // several variables, and variables that are the output attribute of the production
        arguments("T = Num<out int a> ',' Num<out long b> (. s += a + b; .).", "1,2", "3"),
        arguments("T = A<out long n> (. s += n; .). A<out int n> = Num<out int n>.", "5", "5"),
        // the example in README.md
        arguments(
            """
            T = Sum<out int n>                  (. s += n; .).
            Sum<out int n>
            = Num<out n> { '+' Num<out int m>   (. n += m; .)
                         | '-' Num<out int m>   (. n -= m; .)
                         }.
            """,
            "7 + 2 - 4",
            "5"),
        // syntax variants
        arguments("T = Num<.out int n.> ',' Scaled<.out int n, 2.> (. s += n; .).", "1,2", "4"),
        arguments("T = Num<^int n> ',' Scaled<^ int  n, 3> (. s += n; .).", "1,2", "6"),
        // types with several tokens, white space does not matter
        arguments(
            "T = Pair<out Map<String, List<Integer>> m> [Pair<out Map<String,List<Integer>>m>]"
                + " (. s += m; .).",
            "x 1",
            "{1=[1]}"),
        arguments(
            "T = Pair<out java.util.Map<String, List<Integer>> m> (. s += m; .).",
            "x 1",
            "{1=[1]}"),
        arguments(
            "T = A<out int[] b> (. s += b[1]; .). A<out int[] b> = num (. b = new int[] {1, 2}; .).",
            "1",
            "2"),
        // the implicit declaration precedes the explicit ones
        arguments("T (. int m = n + 1; .) = Num<out int n> (. s += m + n; .).", "1", "2"),
        // output to existing variables is not a declaration
        arguments(
            "T = Num<out a[0]> ',' Scaled<out this.a[Math.max(0, 1)], 2> (. s += a[0] + a[1]; .).",
            "1,2",
            "5"));
  }

  @ParameterizedTest
  @MethodSource
  void typedOutDeclaresVariable(String productions, String input, String expected)
      throws Exception {
    GeneratedParser p = parseWithOut(productions, input);
    assertEquals("", p.messages());
    assertEquals(expected, p.get("s"));
  }

  @ParameterizedTest
  @CsvSource({
    "boolean, false",
    "char, '\0'",
    "byte, 0",
    "short, 0",
    "int, 0",
    "long, 0",
    "float, 0.0",
    "double, 0.0",
    "String, null"
  })
  void typedOutHasDefaultValue(String type, String expected) throws Exception {
    String production =
        "T = [A<out %1$s v>] (. s += v; .) num. A<out %1$s v> = id (. v = s2(); .).";
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\"; %s s2() { return v0; } %s v0;\n"
                    .formatted(type, type)
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter. num = digit.\nPRODUCTIONS "
                + production.formatted(type)
                + " END T.",
            "1");
    assertEquals("", p.messages());
    assertEquals(expected.equals("'\\0'") ? "\0" : expected, p.get("s"));
  }

  @Test
  void ignoreCaseKeepsTheOriginalTokenValue() throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\"; IGNORECASE\n"
                + "CHARACTERS letter = 'A'..'Z'.\n"
                + "TOKENS id = letter {letter}.\n"
                + "PRODUCTIONS T = \"Begin\" {id (. s += t.val + \",\"; .)} \"END\". END T.",
            "bEGIN Foo BAR end");
    assertEquals("", p.messages());
    assertEquals("Foo,BAR,", p.get("s"));
  }

  @Test
  void contextDependentTokens() throws Exception {
    // the classic example: 1..2 is a range and not two real numbers
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS int = digit {digit} | digit {digit} CONTEXT(\"..\").\n"
                + "       real = digit {digit} '.' {digit}.\n"
                + "PRODUCTIONS T = {int (. s += \"int \" + t.val + \";\"; .)\n"
                + "  | real (. s += \"real \" + t.val + \";\"; .) | \"..\" (. s += \"..;\"; .)}. END T.",
            "1..23 4.5 6");
    assertEquals("", p.messages());
    assertEquals("int 1;..;int 23;real 4.5;int 6;", p.get("s"));
  }

  @ParameterizedTest
  @CsvSource({"a = 1, assign", "a ( 1 ), call"})
  void resolversSelectAnAlternativeByLookahead(String input, String expected) throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s;\n"
                + "  boolean isAssign() { Token x = scanner.peek(); scanner.resetPeek();"
                + " return x.val.equals(\"=\"); }\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}.\n"
                + "PRODUCTIONS T = IF(isAssign()) id '=' num (. s = \"assign\"; .)\n"
                + "  | id '(' num ')' (. s = \"call\"; .). END T.",
            input);
    assertEquals("", p.messages());
    assertEquals(expected, p.get("s"));
  }

  @ParameterizedTest
  @CsvSource({"a, 1, 0", "f, 6, 0", "g, 0, 1"})
  void manyAlternativesUseSwitch(String input, int expected, int errors) throws Exception {
    CocoRun run =
        generate(
            "COMPILER T public int n;\n"
                + "PRODUCTIONS T = \"a\" (. n = 1; .) | \"b\" (. n = 2; .) | \"c\" (. n = 3; .)\n"
                + "  | \"d\" (. n = 4; .) | \"e\" (. n = 5; .) | \"f\" (. n = 6; .). END T.");
    assertTrue(run.parserSource().contains("switch (la.kind) {"));

    GeneratedParser p = GeneratedParser.parse(run, "gen", input);
    assertEquals(expected, p.get("n"));
    assertEquals(errors, p.errorCount());
  }

  @Test
  void tokenKindsCanBeUsedInSemanticActions() throws Exception {
    // a unicode escape for a line break must not end up in a comment
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}. eol = \"\\u000a\".\n"
                + "PRAGMAS option = '$' {letter}. (. s += la.kind + \" \"; .)\n"
                + "PRODUCTIONS T = {ANY (. s += t.kind + (la.kind == TokenKind.EOF ? \"\" : \" \"); .)}\n"
                + "  (\"id\" | \":=\" | \"\\u20ac\" | \"\\\"\" |). END T.",
            "a 1 $x \n b");
    assertEquals("", p.messages());
    // pragmas are processed as soon as they are the lookahead token
    assertEquals("ID OPTION NUM EOL ID", p.get("s"));
  }

  @Test
  void anyMatchesEverythingUpToTheTerminator() throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}.\n"
                + "PRODUCTIONS T = '<' {ANY (. s += t.val; .)} '>' (ANY | id) num. END T.",
            "< a 1 < b > c 2");
    assertEquals("", p.messages());
    assertEquals("a1<b", p.get("s"));
  }

  @Test
  void weakSeparatorsSkipToTheNextElement() throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}.\n"
                + "PRODUCTIONS T = id (. s += t.val; .) {WEAK ',' id (. s += t.val; .)} '.'. END T.",
            "a, b 1 c, d.");
    assertEquals(1, p.errorCount(), p.messages());
    assertEquals("abcd", p.get("s"));
  }

  @ParameterizedTest
  @CsvSource({"true, 1", "false, 0"})
  void checkEofOption(boolean check, int errors) throws Exception {
    GeneratedParser p =
        parse("$checkEOF=" + check + "\nCOMPILER T PRODUCTIONS T = \"a\". END T.", "a a");
    assertEquals(errors, p.errorCount());
  }
}
