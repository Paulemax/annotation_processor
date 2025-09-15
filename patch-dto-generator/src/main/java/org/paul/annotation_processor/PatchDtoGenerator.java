package org.paul.annotation_processor;

import static org.paul.annotation_processor.JsonPatchOp.ADD;
import static org.paul.annotation_processor.JsonPatchOp.REPLACE;

import com.google.auto.service.AutoService;
import java.io.Writer;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.tools.JavaFileObject;

@AutoService(Processor.class)
@SupportedAnnotationTypes({"org.paul.annotation_processor.PatchableField"})
@SupportedSourceVersion(SourceVersion.RELEASE_21)
public class PatchDtoGenerator extends AbstractProcessor {

  private static boolean generated = false;

  private final Set<String> generatedTypes = new HashSet<>();

  @Override
  public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
    Elements elementUtils = processingEnv.getElementUtils();

    for (Element element : roundEnv.getElementsAnnotatedWith(PatchableField.class)) {
      PatchableField ann = element.getAnnotation(PatchableField.class);
      TypeMirror type = element.asType();
      String typeName = type.toString();

      PackageElement pkg = elementUtils.getPackageOf(element);
      String basePackage = pkg.isUnnamed() ? "" : pkg.getQualifiedName().toString();
      String targetPackage = basePackage.isEmpty() ? "generated" : basePackage + ".generated";

      String simpleBase = simpleName(typeName);

      for (JsonPatchOp op : ann.operations()) {
        String opCamel = op.name().substring(0, 1) + op.name().substring(1).toLowerCase(); // ADD -> Add, REPLACE -> Replace
        String simpleGeneratedClass = simpleBase + opCamel + "Patch"; // e.g., IntegerAddPatch
        String fqcn = targetPackage + "." + simpleGeneratedClass;
        String interfaceSimpleName = (op == ADD) ? "AddPatch" : "ReplacePatch";
        String interfaceFqcn = targetPackage + "." + interfaceSimpleName;

        try {
          ensureMarkerInterface(targetPackage, interfaceSimpleName, interfaceFqcn);
          generatePatchRecord(targetPackage, simpleGeneratedClass, interfaceSimpleName, element, fqcn);
        } catch (Exception e) {
          e.printStackTrace();
        }
      }
    }

    return true;
  }

  private static String simpleName(String qualified) {
    int idx = qualified.lastIndexOf('.');
    String name = idx >= 0 ? qualified.substring(idx + 1) : qualified;
    int gen = name.indexOf('<');
    return gen >= 0 ? name.substring(0, gen) : name;
  }

  private void ensureMarkerInterface(String targetPackage, String interfaceSimpleName, String interfaceFqcn) throws Exception {
    if (!generatedTypes.add(interfaceFqcn)) {
      return; // already created
    }
    JavaFileObject file = processingEnv.getFiler().createSourceFile(interfaceFqcn);
    try (Writer writer = file.openWriter()) {
      if (!targetPackage.isEmpty()) {
        writer.write("package " + targetPackage + ";\n");
      }
      // Plain marker interface (not sealed) to avoid round-ordering issues
      writer.write("public interface " + interfaceSimpleName + " {}");
    }
  }

  private void generatePatchRecord(String targetPackage, String simpleClassName, String interfaceSimpleName, Element element, String fqcn) throws Exception {
    if (!generatedTypes.add(fqcn)) {
      return; // already generated this type in a previous round
    }
    JavaFileObject builderFile = processingEnv.getFiler().createSourceFile(fqcn, element);
    try (Writer writer = builderFile.openWriter()) {
      if (!targetPackage.isEmpty()) {
        writer.write("package " + targetPackage + ";\n");
      }
      writer.write("public record " + simpleClassName + "(");
      // Keep it minimal to avoid unresolved annotation dependencies
      writer.write("String bar, Integer baz");
      writer.write(") implements " + interfaceSimpleName + " {}");
    }
  }

}
