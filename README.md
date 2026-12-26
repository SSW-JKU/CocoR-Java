# Coco/R for Java

Coco/R is a compiler generator, which takes an attributed grammar of a source language and generates a scanner and a parser for this language. The scanner works as a deterministic finite automaton. The parser uses recursive descent. LL(1) conflicts can be resolved by a multi-symbol lookahead or by semantic checks. Thus the class of accepted grammars is LL(k) for an arbitrary k.

http://ssw.jku.at/coco/

## Building

Building requires JDK 21 or later and Maven:

```sh
mvn install
```

This runs the tests, writes a coverage report to `target/site/jacoco/index.html`,
and installs the jar in the local Maven repository.

## Code style

`mvn verify` fails if the code is not formatted with google-java-format or
violates the rules in `config/checkstyle.xml`. To format the code, run:

```sh
mvn spotless:apply
```

Checkstyle ignores the generated files `Scanner.java` and `Parser.java`. Spotless
only ignores `Parser.java`, since it contains the semantic actions of `Coco.atg`
as they are written there. If Spotless complains about `Scanner.java`, change
`Scanner.frame` or `DFA.java` instead, and regenerate it as described below.

## Command line

```sh
java -jar target/coco-1.0.0-SNAPSHOT.jar MyLanguage.atg -frames src/main/resources/Coco
```

Run it without arguments for a list of all options.

## Use in other Maven projects

The jar contains the generator and its frame files, `Coco/Scanner.frame` and
`Coco/Parser.frame`. The following plugins generate a parser from
`src/main/coco/MyLanguage.atg` into the package `com.example` on every build.
Errors in the grammar fail the build. Coco/R is only needed at build time and
does not become a dependency of your project.

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-antrun-plugin</artifactId>
  <version>3.2.0</version>
  <executions>
    <execution>
      <id>generate-parser</id>
      <phase>generate-sources</phase>
      <goals><goal>run</goal></goals>
      <configuration>
        <target>
          <property name="frames" location="${project.build.directory}/coco-frames"/>
          <property name="out" location="${project.build.directory}/generated-sources/coco/com/example"/>
          <mkdir dir="${out}"/>
          <copy todir="${frames}" flatten="true">
            <javaresource name="Coco/Scanner.frame" classpathref="maven.plugin.classpath"/>
            <javaresource name="Coco/Parser.frame" classpathref="maven.plugin.classpath"/>
          </copy>
          <java classname="Coco.Coco" classpathref="maven.plugin.classpath" fork="true" failonerror="true">
            <arg file="src/main/coco/MyLanguage.atg"/>
            <arg line="-package com.example"/>
            <arg value="-frames"/><arg file="${frames}"/>
            <arg value="-o"/><arg file="${out}"/>
          </java>
        </target>
      </configuration>
    </execution>
  </executions>
  <dependencies>
    <dependency>
      <groupId>at.jku.ssw</groupId>
      <artifactId>coco</artifactId>
      <version>1.0.0-SNAPSHOT</version>
    </dependency>
  </dependencies>
</plugin>
<plugin>
  <groupId>org.codehaus.mojo</groupId>
  <artifactId>build-helper-maven-plugin</artifactId>
  <version>3.9.0</version>
  <executions>
    <execution>
      <id>add-generated-parser</id>
      <phase>generate-sources</phase>
      <goals><goal>add-source</goal></goals>
      <configuration>
        <sources>
          <source>${project.build.directory}/generated-sources/coco</source>
        </sources>
      </configuration>
    </execution>
  </executions>
</plugin>
```

## Migrating from the original Coco/R

The methods of Coco/R and of the generated scanners and parsers follow the Java
naming convention, unlike in the original version from the JKU website. To
migrate:

- Rename the methods used in semantic actions, resolvers, and the code that calls
  the parser, for instance `SemErr` to `semErr`, `scanner.Peek` to `scanner.peek`,
  `scanner.ResetPeek` to `scanner.resetPeek`, and `parser.Parse` to `parser.parse`.
- Do not use the original frame files, they no longer match the generated code.
  If you have customized frame files, rename the methods in them, too.
- Use the constants of the generated enum `TokenKind` instead of numbers and the
  constants in the parser, for instance `la.kind == TokenKind.IDENT` instead of
  `la.kind == _ident`. See below for the names.
- Rename productions that have the name of a parser method, such as `get` or
  `parse`.

The methods for productions still have exactly the name used in the grammar.

### Token kinds

The enum `TokenKind` in `Parser.java` has a constant for each token and pragma:

| In the grammar          | Constant                    |
|-------------------------|-----------------------------|
| `badString = ...`       | `BAD_STRING`                |
| `"while"`               | `WHILE`                     |
| `"<="`                  | `LESS_EQUAL`                |
| end of file             | `EOF`                       |
| invalid input           | `NO_SYM`                    |

If a name is already taken, a number is added, for instance `WHILE_2`. The numbers
depend on the order in the grammar. Declare such literals in the `TOKENS` section,
as in `whileKeyword = "while".`, to give them a stable name.

A scanner that is written by hand has to use `TokenKind` for `Token.kind`, too.

## Changing Coco/R's own grammar

`Scanner.java` and `Parser.java` are generated from `src/main/coco/Coco.atg`.
The test `BootstrapTest` fails if they are out of date. Regenerate them with:

```sh
java -jar target/coco-1.0.0-SNAPSHOT.jar src/main/coco/Coco.atg \
  -frames src/main/resources/Coco -o src/main/java/Coco
```

This keeps the previous versions as `*.java.old`.

## License

GPL version 2 or later, with exceptions for plugins and for the generated code.
See [license.txt](license.txt).
