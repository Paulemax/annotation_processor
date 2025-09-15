package org.paul.annotation_processor;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

/**
 * Integration-like test that compiles real .java files (not inline strings) and runs the
 * PatchDtoGenerator against them, asserting a generated artefact exists.
 */
class PatchDtoGeneratorIntegrationTest {

  @Test
  void compilesFixtureSourcesAndGeneratesDemo() throws IOException {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null) {
      throw new IllegalStateException("No system JavaCompiler found. Run tests on a JDK.");
    }

    // Prepare temp dirs for sources and outputs
    Path tempSrc = Files.createTempDirectory("processor-fixtures-src");
    Path tempOut = Files.createTempDirectory("processor-out");

    // Copy our fixture .java files from test resources into the temp source tree
    copyFixture(tempSrc, "/org/paul/annotation_processor/testmodel/DomainModelBarCopy.java");
    copyFixture(tempSrc, "/org/paul/annotation_processor/testmodel/DomainModelFooCopy.java");

    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();

    try (StandardJavaFileManager fm = compiler.getStandardFileManager(diagnostics, null, null)) {
      fm.setLocationFromPaths(StandardLocation.SOURCE_OUTPUT, List.of(tempOut));
      fm.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(tempOut));

      // Collect .java files from tempSrc
      List<Path> sources = List.of(
          tempSrc.resolve("org/paul/annotation_processor/testmodel/DomainModelBarCopy.java"),
          tempSrc.resolve("org/paul/annotation_processor/testmodel/DomainModelFooCopy.java")
      );

      Iterable<? extends JavaFileObject> srcFiles =
          fm.getJavaFileObjectsFromPaths(sources);

      JavaCompiler.CompilationTask task = compiler.getTask(
          null, fm, diagnostics,
          List.of("--release", "21"),
          null,
          srcFiles);

      // Run our processor explicitly
      task.setProcessors(List.of(new PatchDtoGenerator()));

      boolean ok = task.call();
      if (!ok) {
        diagnostics.getDiagnostics().forEach(d -> System.out.println("[DEBUG_LOG] " + d));
      }
      assertTrue(ok, "Compilation with PatchDtoGenerator should succeed");

      // Verify that expected classes were generated under the testmodel.generated package
      Path base = tempOut.resolve(Path.of("org", "paul", "annotation_processor", "testmodel", "generated"));
      for (Path p : List.of(
          base.resolve("AddPatch.java"),
          base.resolve("ReplacePatch.java"),
          base.resolve("IntegerAddPatch.java"),
          base.resolve("StringAddPatch.java"),
          base.resolve("StringReplacePatch.java")
      )) {
        assertTrue(Files.exists(p), "Expected generated source to exist: " + p);
      }
    }
  }

  private static void copyFixture(Path tempSrcRoot, String resourcePath) throws IOException {
    // resourcePath starts with "/"; we want to preserve package dirs under tempSrcRoot
    Path dest = tempSrcRoot.resolve(resourcePath.substring(1));
    Files.createDirectories(dest.getParent());
    try (InputStream in = PatchDtoGeneratorIntegrationTest.class.getResourceAsStream(resourcePath)) {
      if (in == null) {
        throw new IOException("Fixture not found on classpath: " + resourcePath);
      }
      Files.copy(in, dest);
    }
  }
}
