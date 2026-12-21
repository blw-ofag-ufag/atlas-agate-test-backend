package ch.blw.agate.archunit;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Validates the architecture of the application by enforcing the allowed dependencies.
 *
 * <p>A module is the first package segment after {@code ch.blw.agate} (e.g. {@code user},
 * {@code tvd}); a layer is the segment after that (e.g. {@code controller},
 * {@code service}). Modules are discovered dynamically, so adding one needs no change here.
 * {@code common} is a shared module accessible from anywhere but only through the whitelisted
 * sub-packages below. Build-time generated code (any {@code ..generated..} package, e.g. the
 * wsdl2java JAXB types) is treated as always-allowed and exempt from the layer rules.
 *
 * <p>{@code testsupport} would hold test-only endpoints that are denied on production stages; this application has none
 * yet. It is exempt from the layer rules, since forcing throwaway tooling through {@code api} contracts would let it shape
 * production interfaces, but nothing may depend on it, so it stays deletable.
 *
 * <p>Ported from {@code ModuleArchitectureTest} in atlas-agate-backend; the edge tables are the ones of the
 * macroservice architecture concept, only the {@code common} whitelist is this application's.
 */
class ModuleArchitectureTest {

  static final String MAIN_PACKAGE = "ch.blw.agate";

  /** Test-only module: may reach into any module, but must never be depended upon. */
  static final String TESTSUPPORT = "testsupport";

  static final String API = "api";
  static final String CONTROLLER = "controller";
  static final String DTO = "dto";
  static final String MAPPER = "mapper";
  static final String SERVICE = "service";
  static final String JOB = "job";
  static final String PERSISTENCE = "persistence";

  /**
   * Intra-module: which layers may depend on which other layers within the same module.
   * All other intra-module dependencies are forbidden.
   */
  static final Map<String, List<String>> INTRA_MODULE_ALLOWED = Map.of(
      API, List.of(DTO),
      CONTROLLER, List.of(SERVICE, DTO),
      DTO, List.of(),
      MAPPER, List.of(PERSISTENCE, DTO),
      SERVICE, List.of(SERVICE, API, PERSISTENCE, MAPPER, DTO),
      JOB, List.of(SERVICE),
      PERSISTENCE, List.of()
  );

  /**
   * Cross-module: which consumer layers may access which layers in a provider module.
   * Layers not listed here may not access any other module.
   */
  static final Map<String, List<String>> CROSS_MODULE_ALLOWED = Map.of(
      SERVICE, List.of(API, DTO),
      MAPPER, List.of(DTO)
  );

  /**
   * Allowed sub-packages of the common module accessible from other modules.
   */
  static final List<String> ALLOWED_COMMON_PACKAGES = List.of(
      "ch.blw.agate.common.dto",
      "ch.blw.agate.common.security",
      "ch.blw.agate.common.exceptions",
      "ch.blw.agate.common.filters",
      "ch.blw.agate.common.openapi"
  );

  /** Build-time generated code (wsdl2java): always allowed, never policed. */
  static final String GENERATED_PACKAGES = "ch.blw.agate..generated..";

  static final JavaClasses CLASSES = new ClassFileImporter()
      .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
      .importPackages(MAIN_PACKAGE);
  static final List<String> MODULES = CLASSES.stream()
      .map(JavaClass::getPackageName)
      .filter(pkg -> pkg.startsWith(MAIN_PACKAGE + "."))
      .map(pkg -> pkg.substring(MAIN_PACKAGE.length() + 1))
      .map(pkg -> pkg.contains(".") ? pkg.substring(0, pkg.indexOf(".")) : pkg)
      .distinct()
      .sorted()
      .toList();

  @Test
  void dependency_rules_are_satisfied() {
    CLASSES.stream()
        .filter(c -> c.getPackageName().startsWith(MAIN_PACKAGE + "."))
        .map(c -> new ModuleLayer(moduleOf(c.getPackageName()), layerOf(c.getPackageName())))
        .filter(ml -> !ml.module().equals(TESTSUPPORT))
        .filter(ml -> ml.layer() != null && INTRA_MODULE_ALLOWED.containsKey(ml.layer()))
        .distinct()
        .forEach(ml -> classes()
            .that(resideInAnyPackage(layer(ml.module(), ml.layer())))
            .and(not(resideInAnyPackage(GENERATED_PACKAGES)))
            .should()
            .onlyDependOnClassesThat(allowedDependenciesFor(ml.module(), ml.layer()))
            .because(String.format("%s.%s: intra=%s, cross=%s",
                ml.module(), ml.layer(),
                INTRA_MODULE_ALLOWED.get(ml.layer()),
                CROSS_MODULE_ALLOWED.getOrDefault(ml.layer(), List.of())))
            .check(CLASSES));
  }

  /**
   * Keeps {@code testsupport} a leaf: it may reach into any module, but nothing may reach back, so
   * the whole package can be deleted without touching production code. Verified to fail on a
   * type-level reference (field, parameter, return type, call). Blind spot: a {@code static final}
   * String/primitive constant is inlined by javac, so borrowing e.g. a {@code PATH} constant leaves
   * no bytecode reference and slips through; no rule can see it.
   */
  @Test
  void no_module_depends_on_testsupport() {
    noClasses()
        .that(resideOutsideOfPackage(module(TESTSUPPORT)))
        .should().dependOnClassesThat(resideInAnyPackage(module(TESTSUPPORT)))
        .because(TESTSUPPORT + " is test-only tooling and must stay removable: it may depend on any "
            + "module, but no module may depend on it")
        .check(CLASSES);
  }

  /**
   * A class directly in a module's root package belongs to no layer, so the dependency rules would not check it;
   * only {@code package-info} may sit there.
   */
  @Test
  void all_classes_reside_in_known_layers() {
    var knownLayerPatterns = new ArrayList<String>();
    MODULES.stream()
        .filter(m -> !m.equals("common") && !m.equals(TESTSUPPORT))
        .forEach(module -> INTRA_MODULE_ALLOWED.keySet().forEach(l -> knownLayerPatterns.add(layer(module, l))));

    classes()
        .that(resideInAnyPackage(MAIN_PACKAGE + ".."))
        .and(not(resideInAnyPackage("ch.blw.agate.common..", module(TESTSUPPORT), GENERATED_PACKAGES)))
        .and().doNotHaveSimpleName("package-info")
        .should().resideInAnyPackage(knownLayerPatterns.toArray(String[]::new))
        .because("all classes (except common, testsupport and generated code) must reside in a known layer: "
            + INTRA_MODULE_ALLOWED.keySet())
        .check(CLASSES);
  }

  private DescribedPredicate<JavaClass> allowedDependenciesFor(String module, String layer) {
    var allowedPatterns = new ArrayList<String>();

    // common module: only whitelisted packages
    ALLOWED_COMMON_PACKAGES.forEach(p -> allowedPatterns.add(p + ".."));

    // Build-time generated code is always allowed to be referenced
    allowedPatterns.add(GENERATED_PACKAGES);

    // Own layer
    allowedPatterns.add(layer(module, layer));

    // Intra-module: explicitly allowed layers within the same module
    INTRA_MODULE_ALLOWED.get(layer).forEach(l -> allowedPatterns.add(layer(module, l)));

    // Cross-module: allowed provider layers for this layer type, across all other modules
    CROSS_MODULE_ALLOWED.getOrDefault(layer, List.of()).forEach(providerLayer ->
        MODULES.stream()
            .filter(m -> !m.equals(module) && !m.equals("common") && !m.equals(TESTSUPPORT))
            .forEach(otherModule -> allowedPatterns.add(layer(otherModule, providerLayer))));

    return not(resideInAnyPackage(MAIN_PACKAGE + ".."))
        .or(resideInAnyPackage(allowedPatterns.toArray(String[]::new)));
  }

  private String moduleOf(String pkg) {
    var rest = pkg.substring(MAIN_PACKAGE.length() + 1);
    var dot = rest.indexOf('.');
    return dot >= 0 ? rest.substring(0, dot) : rest;
  }

  private String layerOf(String pkg) {
    var rest = pkg.substring(MAIN_PACKAGE.length() + 1);
    var dot = rest.indexOf('.');
    if (dot < 0) {
      return null;
    }
    var afterModule = rest.substring(dot + 1);
    var dot2 = afterModule.indexOf('.');
    return dot2 >= 0 ? afterModule.substring(0, dot2) : afterModule;
  }

  private String layer(String module, String layer) {
    return String.format("%s.%s.%s..", MAIN_PACKAGE, module, layer);
  }

  private static String module(String module) {
    return String.format("%s.%s..", MAIN_PACKAGE, module);
  }

  private record ModuleLayer(String module, String layer) {
  }
}
