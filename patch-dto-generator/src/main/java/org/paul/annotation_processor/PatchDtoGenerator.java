package org.paul.annotation_processor;

import com.google.auto.service.AutoService;
import java.io.Writer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.tools.JavaFileObject;

@AutoService(Processor.class)
@SupportedAnnotationTypes({"org.paul.annotation_processor.PatchableField"})
@SupportedSourceVersion(SourceVersion.RELEASE_21)
public class PatchDtoGenerator extends AbstractProcessor {

  private final Set<String> generatedTypes = new HashSet<>();

  private static final class DtoSpec {
    final String targetPackage;
    final String simpleClassName;
    final String fqcn;
    final String fieldType;
    final String paramName;
    final String interfaceSimpleName;
    final Element element;

    DtoSpec(String targetPackage, String simpleClassName, String fqcn, String fieldType, String paramName, String interfaceSimpleName, Element element) {
      this.targetPackage = targetPackage;
      this.simpleClassName = simpleClassName;
      this.fqcn = fqcn;
      this.fieldType = fieldType;
      this.paramName = paramName;
      this.interfaceSimpleName = interfaceSimpleName;
      this.element = element;
    }
  }

  @Override
  public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
    Elements elementUtils = processingEnv.getElementUtils();

    // Group DTOs per (package, operation) so we can generate sealed interfaces with permits
    Map<String, Set<String>> groupPermits = new HashMap<>(); // key -> set of DTO simple names
    Map<String, String> groupToPackage = new HashMap<>(); // key -> target package
    Map<String, String> groupToInterface = new HashMap<>(); // key -> interface simple name
    Map<String, List<DtoSpec>> groupToDtos = new HashMap<>();

    for (Element element : roundEnv.getElementsAnnotatedWith(PatchableField.class)) {
      // Only handle fields (ignore nested classes or other kinds)
      if (element.getKind() != ElementKind.FIELD) {
        continue;
      }
      PatchableField ann = element.getAnnotation(PatchableField.class);
      TypeMirror type = element.asType();
      String typeName = type.toString();

      PackageElement pkg = elementUtils.getPackageOf(element);
      String basePackage = pkg.isUnnamed() ? "" : pkg.getQualifiedName().toString();
      String targetPackage = basePackage.isEmpty() ? "generated" : basePackage + ".generated";

      String fieldName = element.getSimpleName().toString();
      String fieldNameCap = capitalize(fieldName);

      for (JsonPatchOp op : ann.operations()) {
        String opCamel = capitalize(op.name().toLowerCase()); // ADD -> Add, REPLACE -> Replace
        String simpleGeneratedClass = fieldNameCap + opCamel + "Dto"; // e.g., BarAddDto
        String fqcn = targetPackage + "." + simpleGeneratedClass;
        String interfaceSimpleName = opCamel + "Patch"; // e.g., AddPatch, ReplacePatch
        String groupKey = targetPackage + "|" + op.name();

        groupPermits.computeIfAbsent(groupKey, k -> new HashSet<>()).add(simpleGeneratedClass);
        groupToPackage.put(groupKey, targetPackage);
        groupToInterface.put(groupKey, interfaceSimpleName);
        groupToDtos.computeIfAbsent(groupKey, k -> new ArrayList<>())
            .add(new DtoSpec(targetPackage, simpleGeneratedClass, fqcn, typeName, "new" + fieldNameCap + "Value", interfaceSimpleName, element));
      }
    }

    // Generate sealed interfaces first (one per group) with permits listing all DTOs
    for (Map.Entry<String, Set<String>> e : groupPermits.entrySet()) {
      String groupKey = e.getKey();
      String targetPackage = groupToPackage.get(groupKey);
      String interfaceSimpleName = groupToInterface.get(groupKey);
      String interfaceFqcn = targetPackage + "." + interfaceSimpleName;
      try {
        generateSealedInterface(targetPackage, interfaceSimpleName, interfaceFqcn, e.getValue());
      } catch (Exception ex) {
        ex.printStackTrace();
      }
    }

    // Now generate DTOs implementing the sealed interface
    for (Map.Entry<String, List<DtoSpec>> e : groupToDtos.entrySet()) {
      for (DtoSpec spec : e.getValue()) {
        try {
          generateDtoRecord(spec.targetPackage, spec.simpleClassName, spec.fieldType, spec.paramName, spec.element, spec.fqcn, spec.interfaceSimpleName);
        } catch (Exception ex) {
          ex.printStackTrace();
        }
      }
    }

    return true;
  }

  private static String capitalize(String s) {
    if (s == null || s.isEmpty()) return s;
    return Character.toUpperCase(s.charAt(0)) + s.substring(1);
  }

  private void generateSealedInterface(String targetPackage, String interfaceSimpleName, String interfaceFqcn, Set<String> permits) throws Exception {
    if (!generatedTypes.add(interfaceFqcn)) {
      return; // already created in previous round
    }
    JavaFileObject file = processingEnv.getFiler().createSourceFile(interfaceFqcn);
    try (Writer writer = file.openWriter()) {
      if (!targetPackage.isEmpty()) {
        writer.write("package " + targetPackage + ";\n");
      }
      writer.write("public sealed interface " + interfaceSimpleName + " permits ");
      boolean first = true;
      for (String name : permits) {
        if (!first) writer.write(", ");
        writer.write(name);
        first = false;
      }
      writer.write(" {}\n");
    }
  }

  private void generateDtoRecord(String targetPackage, String simpleClassName, String fieldType, String paramName, Element element, String fqcn, String interfaceSimpleName) throws Exception {
    if (!generatedTypes.add(fqcn)) {
      return; // already generated this type in a previous round
    }
    JavaFileObject builderFile = processingEnv.getFiler().createSourceFile(fqcn, element);
    try (Writer writer = builderFile.openWriter()) {
      if (!targetPackage.isEmpty()) {
        writer.write("package " + targetPackage + ";\n");
      }
      writer.write("public record " + simpleClassName + "(" + fieldType + " " + paramName + ") implements " + interfaceSimpleName + " {}");
    }
  }
}
