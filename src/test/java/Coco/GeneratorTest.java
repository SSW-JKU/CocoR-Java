package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests how frame files are located and generated files are written. */
class GeneratorTest {
  private static final String GRAMMAR = "COMPILER T PRODUCTIONS T = \"t\". END T.";

  @TempDir Path dir;

  private CocoRun run(Path frames, String pkg) throws IOException {
    return CocoRun.on(dir, frames, pkg, "", GRAMMAR);
  }

  private void copyFrame(String name) throws IOException {
    Files.copy(CocoRun.FRAMES.resolve(name), dir.resolve(name));
  }

  @Test
  void writesThePackage() throws IOException {
    CocoRun run = run(CocoRun.FRAMES, "a.b");
    assertTrue(run.scannerSource().contains("package a.b;"));
    assertTrue(run.parserSource().contains("package a.b;"));
  }

  @Test
  void writesNoPackageAndNoCopyrightByDefault() throws IOException {
    CocoRun run = run(CocoRun.FRAMES, null);
    for (String source : new String[] {run.scannerSource(), run.parserSource()}) {
      assertFalse(source.contains("package "));
      assertFalse(source.contains("GNU General Public License"));
    }
  }

  @Test
  void copiesTheCopyrightFrame() throws IOException {
    Files.writeString(dir.resolve("Copyright.frame"), "// (c) me\n");
    CocoRun run = run(CocoRun.FRAMES, null);
    assertTrue(run.scannerSource().startsWith("// (c) me\n"));
    assertTrue(run.parserSource().startsWith("// (c) me\n"));
  }

  @Test
  void keepsThePreviousVersionOfGeneratedFiles() throws IOException {
    Files.writeString(dir.resolve("Parser.java"), "previous");
    run(CocoRun.FRAMES, null);
    assertEquals("previous", Files.readString(dir.resolve("Parser.java.old")));
  }

  @Test
  void fallsBackToFramesNextToTheGrammar() throws IOException {
    copyFrame("Parser.frame");
    copyFrame("Scanner.frame");
    run(dir.resolve("missing"), null);
    assertTrue(Files.exists(dir.resolve("Parser.java")));
    assertTrue(Files.exists(dir.resolve("Scanner.java")));
  }

  @Test
  void lineBreaksOfFramesDoNotMatter() throws IOException {
    CocoRun expected = run(CocoRun.FRAMES, "a.b");
    String scanner = expected.scannerSource();
    String parser = expected.parserSource();

    Path frames = Files.createDirectory(dir.resolve("frames"));
    for (String name : new String[] {"Scanner.frame", "Parser.frame"}) {
      String frame = Files.readString(CocoRun.FRAMES.resolve(name));
      Files.writeString(frames.resolve(name), frame.replace("\n", "\r\n"));
    }
    CocoRun run = run(frames, "a.b");
    assertEquals(scanner.lines().toList(), run.scannerSource().lines().toList());
    assertEquals(parser.lines().toList(), run.parserSource().lines().toList());
  }

  @Test
  void generatedCodeHasNoTabsAndTrailingBlanks() throws IOException {
    CocoRun run = run(CocoRun.FRAMES, null);
    for (String source : new String[] {run.scannerSource(), run.parserSource()}) {
      assertFalse(source.contains("\t"));
      assertTrue(source.lines().allMatch(line -> line.equals(line.stripTrailing())));
    }
  }

  @Test
  void reportsMissingFrames() throws IOException {
    FatalError e = assertThrows(FatalError.class, () -> run(dir, null));
    assertEquals("Cannot find : Parser.frame", e.getMessage());

    copyFrame("Parser.frame");
    e = assertThrows(FatalError.class, () -> run(dir, null));
    assertEquals("Cannot find : Scanner.frame", e.getMessage());
  }

  @Test
  void reportsCorruptFrames() throws IOException {
    Path frame = Files.writeString(dir.resolve("Parser.frame"), "-->begin\nno other marker");
    FatalError e = assertThrows(FatalError.class, () -> run(dir, null));
    assertEquals("Incomplete or corrupt frame file: " + frame, e.getMessage());
  }

  @Test
  void reportsUnwritableOutput() throws IOException {
    Path grammar = Files.writeString(dir.resolve("T.atg"), GRAMMAR);
    Path missing = dir.resolve("missing");
    FatalError e = assertThrows(FatalError.class, () -> CocoRun.onFile(grammar, missing));
    assertEquals("Cannot generate file: " + missing.resolve("Parser.java"), e.getMessage());
  }
}
