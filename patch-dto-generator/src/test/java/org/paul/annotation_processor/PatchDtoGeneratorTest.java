package org.paul.annotation_processor;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

class PatchDtoGeneratorTest {

  @Test
  void processorRunsAndGeneratesDemoClass() throws IOException {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null) {
      fail("No system JavaCompiler found. Ensure tests run on a JDK, not a JRE.");
      return;
    }

    Path tempOut = Files.createTempDirectory("processor-test-out");

    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();

    try (StandardJavaFileManager fm = compiler.getStandardFileManager(diagnostics, null, null)) {
      // Direct generated sources to a temp directory we control
      fm.setLocationFromPaths(StandardLocation.SOURCE_OUTPUT, List.of(tempOut));
      fm.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(tempOut));

      JavaFileObject src = new SimpleJavaFileObject(URI.create("string:///x/X.java"), JavaFileObject.Kind.SOURCE) {
        @Override public CharSequence getCharContent(boolean ignore) {
          return "package x;\n" +
                 "import org.paul.annotation_processor.PatchableField;\n" +
                 "import org.paul.annotation_processor.JsonPatchOp;\n" +
                 "public class X { @PatchableField(operations = JsonPatchOp.ADD) Integer f; }\n";
        }
      };

      JavaCompiler.CompilationTask task = compiler.getTask(
          null, fm, diagnostics,
          List.of("--release", "21"),
          null,
          List.of(src));

      // Run our processor explicitly
      task.setProcessors(List.of(new PatchDtoGenerator()));

      boolean ok = task.call();
      if (!ok) {
        diagnostics.getDiagnostics().forEach(d -> System.out.println("[DEBUG_LOG] " + d));
      }
      assertTrue(ok, "Compilation with PatchDtoGenerator should succeed");

      // Verify that our processor generated the expected source in the x.generated package
      Path dtoGenerated = tempOut.resolve(Path.of("x", "generated", "FAddDto.java"));
      assertTrue(Files.exists(dtoGenerated), "Expected generated source to exist: " + dtoGenerated);
      Path ifaceGenerated = tempOut.resolve(Path.of("x", "generated", "AddPatch.java"));
      assertTrue(Files.exists(ifaceGenerated), "Expected sealed interface to exist: " + ifaceGenerated);
    }
  }
}
