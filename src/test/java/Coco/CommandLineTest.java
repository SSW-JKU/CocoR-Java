package Coco;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs {@link Coco#main} in a separate JVM, because it ends with System.exit. */
class CommandLineTest {
  private static final String FRAMES = CocoRun.FRAMES.toString();

  @TempDir Path dir;
  private String grammar;

  private record Result(int exitCode, String output) {}

  private static Result coco(String... args) throws IOException, InterruptedException {
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    // pass on the JaCoCo agent, so that the coverage of the new JVM is recorded, too
    ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
        .filter(arg -> arg.startsWith("-javaagent:"))
        .forEach(command::add);
    command.addAll(List.of("-cp", Path.of("target/classes").toString(), "Coco.Coco"));
    command.addAll(List.of(args));

    Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    return new Result(process.waitFor(), output);
  }

  private static void assertResult(int exitCode, String output, Result result) {
    assertAll(
        () -> assertEquals(exitCode, result.exitCode),
        () -> assertTrue(result.output.contains(output), result.output));
  }

  @BeforeEach
  void writeGrammar() throws IOException {
    grammar =
        Files.writeString(dir.resolve("T.atg"), "COMPILER T PRODUCTIONS T = \"t\". END T.")
            .toString();
  }

  @Test
  void printsUsageWithoutArguments() throws Exception {
    assertResult(1, "Usage: Coco Grammar.ATG {Option}", coco());
  }

  @Test
  void treatsAnOptionWithoutValueAsTheGrammar() throws Exception {
    assertResult(1, "Could not open file -package", coco(grammar, "-package"));
  }

  @Test
  void generatesNextToTheGrammarByDefault() throws Exception {
    assertResult(0, "0 errors detected", coco(grammar, "-frames", FRAMES));
    assertTrue(Files.exists(dir.resolve("Scanner.java")));
    assertTrue(Files.exists(dir.resolve("Parser.java")));
  }

  @Test
  void acceptsAllOptions() throws Exception {
    Path out = Files.createDirectory(dir.resolve("out"));
    Result result =
        coco("-package", "a.b", "-frames", FRAMES, "-trace", "S", "-o", out.toString(), grammar);
    assertResult(0, "trace output is in " + dir.resolve("trace.txt"), result);
    assertTrue(Files.readString(out.resolve("Parser.java")).contains("package a.b;"));
    assertTrue(Files.exists(out.resolve("Scanner.java")));
  }

  @Test
  void failsForErrorsInTheGrammar() throws Exception {
    Files.writeString(Path.of(grammar), "COMPILER T PRODUCTIONS T = A. END T.");
    Result result = coco(grammar, "-frames", FRAMES);
    assertResult(1, "No production for A", result);
    assertResult(1, "1 errors detected", result);
  }

  @Test
  void failsForMissingFiles() throws Exception {
    String missing = dir.resolve("missing.atg").toString();
    assertResult(1, "Could not open file " + missing, coco(missing));
    assertResult(1, "Cannot find : Parser.frame", coco(grammar));
  }
}
