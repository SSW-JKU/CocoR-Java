package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BufferTest {
  @TempDir Path dir;

  /** Content where the character at every position can be predicted. */
  private static String text(int length) {
    StringBuilder b = new StringBuilder(length);
    for (int i = 0; i < length; i++) {
      b.append(charAt(i));
    }
    return b.toString();
  }

  private static char charAt(int pos) {
    return (char) ('!' + pos % 89);
  }

  private Buffer file(String content) throws IOException {
    return new Buffer(Files.writeString(dir.resolve("input"), content).toString());
  }

  private static Buffer stream(String content) {
    return new Buffer(new ByteArrayInputStream(content.getBytes(StandardCharsets.ISO_8859_1)));
  }

  private static void assertReads(String expected, Buffer b) {
    for (int i = 0; i < expected.length(); i++) {
      assertEquals(expected.charAt(i), b.Read(), "at position " + i);
    }
    assertEquals(Buffer.EOF, b.Read());
  }

  @Test
  void readsSmallFile() throws IOException {
    assertReads("abc", file("abc"));
  }

  @Test
  void readsEmptyInput() throws IOException {
    assertReads("", file(""));
    assertReads("", stream(""));
  }

  @Test
  void readsFileLargerThanTheBuffer() throws IOException {
    String content = text(150_000);
    Buffer b = file(content);
    assertReads(content, b);

    b.setPos(5);
    assertEquals(charAt(5), b.Read());
    assertEquals(content.substring(65_000, 66_000), b.GetString(65_000, 66_000));
    assertEquals(6, b.getPos(), "GetString must not move the position");
    b.Close();
  }

  @Test
  void growsWhenReadingStream() {
    String content = text(5_000);
    assertReads(content, stream(content));
  }

  @Test
  void seeksForwardAndBackwardInStream() {
    Buffer b = stream(text(5_000));
    b.setPos(3_000);
    assertEquals(charAt(3_000), b.Read());
    b.setPos(1);
    assertEquals(charAt(1), b.Read());
  }

  @Test
  void peekDoesNotConsume() throws IOException {
    Buffer b = file("ab");
    assertEquals('a', b.Peek());
    assertEquals('a', b.Read());
    assertEquals('b', b.Read());
    assertEquals(Buffer.EOF, b.Peek());
  }

  @Test
  void rejectsPositionsOutsideOfTheInput() throws IOException {
    Buffer b = file("abc");
    assertThrows(FatalError.class, () -> b.setPos(-1));
    assertThrows(FatalError.class, () -> b.setPos(4));
    b.setPos(3);
    assertEquals(Buffer.EOF, b.Read());
  }

  @Test
  void reportsMissingFile() {
    String name = dir.resolve("missing").toString();
    FatalError e = assertThrows(FatalError.class, () -> new Buffer(name));
    assertEquals("Could not open file " + name, e.getMessage());
  }

  @Test
  void reportsFailingStream() {
    Buffer b =
        new Buffer(
            new InputStream() {
              @Override
              public int read() throws IOException {
                throw new IOException("broken");
              }
            });
    assertEquals("broken", assertThrows(FatalError.class, b::Read).getMessage());
  }

  @Test
  void decodesUtf8() {
    byte[] bytes = "a\u00e4\u20ac\ud83d\ude00z".getBytes(StandardCharsets.UTF_8);
    Buffer b = new UTF8Buffer(new Buffer(new ByteArrayInputStream(bytes)));
    assertEquals('a', b.Read());
    assertEquals(0xe4, b.Read());
    assertEquals(0x20ac, b.Read());
    assertEquals(0x1f600, b.Read());
    assertEquals('z', b.Read());
    assertEquals(Buffer.EOF, b.Read());
  }
}
