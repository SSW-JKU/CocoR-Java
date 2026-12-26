package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Coco/R is written in itself: generating it must reproduce the checked-in sources. */
class BootstrapTest {

  @Test
  void regeneratesItsOwnScannerAndParser(@TempDir Path out) throws IOException {
    CocoRun run = CocoRun.onFile(Path.of("src/main/coco/Coco.atg"), out);

    assertEquals(0, run.errorCount());
    for (String file : new String[] {"Scanner.java", "Parser.java"}) {
      assertEquals(
          Files.readAllLines(Path.of("src/main/java/Coco", file)),
          Files.readAllLines(out.resolve(file)),
          file);
    }
  }
}
