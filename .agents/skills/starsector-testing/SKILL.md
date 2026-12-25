---
name: starsector-testing
description: Guidelines for JUnit, jqwik property-based testing, SpotBugs static analysis, and verification rules.
---

# Starsector Ship Editor — Testing, Verification & Validation

## Skill Directory Structure

This skill is organized as follows:
- **`SKILL.md`**: Main instructions (this file).
- **`resources/`**: Configurations and templates.
  - [spotbugs-exclude-template.xml](file:///run/media/banglc/work/starsector/starsector-shipmaker/.agents/skills/starsector-testing/resources/spotbugs-exclude-template.xml): Template for SpotBugs bug suppressions.
- **`examples/`**: Code references.
  - [SampleJqwikTest.java.txt](file:///run/media/banglc/work/starsector/starsector-shipmaker/.agents/skills/starsector-testing/examples/SampleJqwikTest.java.txt): Reference implementation of jqwik property-based tests.
- **`scripts/`**: Automation.
  - [run_checks.sh](file:///run/media/banglc/work/starsector/starsector-shipmaker/.agents/skills/starsector-testing/scripts/run_checks.sh): Helper script to build, test, and perform static analysis.

## 1. Test Frameworks

| Framework | Version | Scope | Purpose |
|---|---|---|---|
| **JUnit Jupiter** | 5.14.4 | `test` | Standard unit/integration test runner and assertions |
| **jqwik** | 1.10.1 | `test` | Property-based testing with random input generation |
| **PIT (pitest-maven)** | 1.25.9 | `test` | Mutation testing (`pitest-junit5-plugin` 1.2.3) |

Executed via `maven-surefire-plugin` (3.5.6).

---

## 2. Existing Test Suite

The test suite comprises **67 automated JUnit 5 and jqwik test classes** across **24** packages (currently running **306** test cases with zero Checkstyle/SpotBugs violations):

### Data Parsing, Loading & Serialization (`shipeditor.parsing.*`)
- [`JsonProcessorPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/JsonProcessorPropertiesTest.java) — Property-based tests for `JsonProcessor.straightenMalformed()` (comments, escaped quotes, semicolons, unquoted tokens).
- [`SpecFileSerializationTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/SpecFileSerializationTest.java) — Unit tests covering `.ship`, `.variant`, `.skin`, `.wpn`, and `.proj` serialization round-trips and `@JsonAnyGetter`/`@JsonAnySetter` custom property preservation.
- [`CustomSerializersPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/serialize/CustomSerializersPropertiesTest.java), [`FileUtilitiesPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/FileUtilitiesPropertiesTest.java), [`CsvLoaderPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/loading/CsvLoaderPropertiesTest.java), [`DataLoadingPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/loading/DataLoadingPropertiesTest.java), [`IndexChangesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/loading/IndexChangesTest.java), [`LibModFilterTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/loading/LibModFilterTest.java), [`SavedFileIndexTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/loading/SavedFileIndexTest.java), [`WeaponSpecMalformedInputTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/loading/WeaponSpecMalformedInputTest.java).
- [`SaveCoordinatorTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/saving/SaveCoordinatorTest.java), [`SaveValidationAndOverridesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/saving/SaveValidationAndOverridesTest.java), [`SaveCSVValidationTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/saving/SaveCSVValidationTest.java), [`SaveHullEngineSerializationTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/saving/SaveHullEngineSerializationTest.java), [`SaveSkinActionTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/saving/SaveSkinActionTest.java).
- [`GameDataParsingIntegrationTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/GameDataParsingIntegrationTest.java) & [`DatabaseLoadingIntegrationTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/parsing/DatabaseLoadingIntegrationTest.java) — End-to-end integration tests for game data loading and indexing.

### Persistence & SQLite Database (`shipeditor.persistence.*`)
- [`DatabaseQueryServiceTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/persistence/database/DatabaseQueryServiceTest.java), [`DataReferenceQueriesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/persistence/database/DataReferenceQueriesTest.java), [`JsonDatabaseIntegrationTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/persistence/database/JsonDatabaseIntegrationTest.java), [`GameFolderDetectionTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/persistence/GameFolderDetectionTest.java).

### Communication, Representation & Undo/Redo (`shipeditor.communication`, `shipeditor.representation`, `shipeditor.undo`)
- [`EventBusTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/communication/EventBusTest.java) & [`EventBusWeakLifecycleTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/communication/EventBusWeakLifecycleTest.java) — Lifecycle subscriptions, weak-parent `BiConsumer` garbage collection, `unsubscribeByParent`, and nested EDT dispatch.
- [`DocumentChangeManagerTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/representation/DocumentChangeManagerTest.java) & [`GameDataRepositoryPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/representation/GameDataRepositoryPropertiesTest.java).
- [`CompoundUndoHelperTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/undo/CompoundUndoHelperTest.java), [`InheritedLayerEditTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/undo/InheritedLayerEditTest.java), [`UndoOverseerPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/undo/UndoOverseerPropertiesTest.java).

### UI Components, Themes, Containers & Layer Controls (`shipeditor.components.*`, `shipeditor.utility.*`)
- [`ThemesContrastTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/themes/ThemesContrastTest.java) — Verifies WCAG AA readability across `FlatDarkLaf`/`FlatLightLaf` and non-compounding `Themes.setupColors()`.
- [`TextScrollPanelTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/containers/TextScrollPanelTest.java), [`SortableContainersTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/containers/SortableContainersTest.java), [`SortableTreeTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/containers/trees/SortableTreeTest.java).
- [`LayerPainterTransformTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/viewer/layers/LayerPainterTransformTest.java), [`ShipPainterInitializationTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/viewer/layers/ship/ShipPainterInitializationTest.java), [`SkinDirtyTrackingTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/viewer/layers/SkinDirtyTrackingTest.java), [`ViewerKeyShortcutHandlerTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/viewer/control/ViewerKeyShortcutHandlerTest.java), [`BoundsPlacementTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/viewer/control/BoundsPlacementTest.java), [`AlternativeModifierMouseHandlerTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/viewer/control/AlternativeModifierMouseHandlerTest.java), [`WeaponFirePanelUtilitiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/instrument/weapon/WeaponFirePanelUtilitiesTest.java).
- [`DataTreePanelTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/datafiles/trees/DataTreePanelTest.java), [`DataTreeSearchControllerTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/datafiles/trees/DataTreeSearchControllerTest.java), [`ModSelectionDialogTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/dialogs/ModSelectionDialogTest.java), [`ModSelectionDialogPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/components/dialogs/ModSelectionDialogPropertiesTest.java), [`DialogHelperTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/dialog/DialogHelperTest.java), [`DialogSearchFieldTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/dialog/DialogSearchFieldTest.java), [`DialogUtilitiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/dialog/DialogUtilitiesTest.java), [`WeaponPickerCatalogTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/dialog/WeaponPickerCatalogTest.java), [`SpinnersPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/components/widgets/SpinnersPropertiesTest.java), [`StaticControllerEditableVariantTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/overseers/StaticControllerEditableVariantTest.java).

### Graphics & Geometry (`shipeditor.utility.graphics`)
- [`PolygonSimplifierTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/PolygonSimplifierTest.java), [`CollisionHullGeneratorTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/CollisionHullGeneratorTest.java), [`SpriteOutlineTracerTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/SpriteOutlineTracerTest.java), [`SocketContourDetectorTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/SocketContourDetectorTest.java), [`RealSpriteRegressionTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/RealSpriteRegressionTest.java), [`ColorSpaceTransformTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/ColorSpaceTransformTest.java), [`ColorUtilitiesPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/ColorUtilitiesPropertiesTest.java), [`DeltaEMathTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/DeltaEMathTest.java), [`GraphicsLibMapGeneratorTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/GraphicsLibMapGeneratorTest.java), [`ImageProcessingTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/ImageProcessingTest.java), [`PaletteAnalyzerTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/PaletteAnalyzerTest.java), [`ShapeUtilitiesPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/ShapeUtilitiesPropertiesTest.java), [`SpriterMaskExporterTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/SpriterMaskExporterTest.java), [`StencilExtractorTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/graphics/StencilExtractorTest.java).

### Core Mathematical & Localization Utilities (`shipeditor.utility`, `shipeditor.utility.text`)
- [`UtilityPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/UtilityPropertiesTest.java) — Property-based tests for `Utility` parsing, angle clamping, flipping, rounding, and coordinate angle transforms.
- [`CoordinatesFormatterPropertiesTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/text/CoordinatesFormatterPropertiesTest.java) — Property-based tests for coordinate rounding and overflow guards.
- [`StringManagerTest`](file:///run/media/banglc/work/starsector/starsector-shipmaker/src/test/java/shipeditor/utility/text/StringManagerTest.java) — Verifies localization resource JSON bundles and key resolution.

---

## 3. What Requires Live GPU Verification

### Live OpenGL Canvas (`AWTGLCanvas`) Rendering
While Swing dialogs, trees, spinners, LookAndFeel contrast, scrolling/DnD contracts, and `LayerPainter` coordinate transforms are covered by automated unit and property-based tests, `PrimaryViewer`, `PaintOrderController`, `DraggedObjectsPainter` overlay previews, `HotkeyHelpPainter`, and GL shader execution require a live OpenGL 3.3 context and display server for visual verification.

---

## 4. Static Analysis: Checkstyle & SpotBugs

### Checkstyle
- **Plugin**: `maven-checkstyle-plugin` 3.5.0 (`checkstyle.xml`)
- Bound to the `validate` phase with `<includeTestSourceDirectory>true</includeTestSourceDirectory>` (validates BOTH `src/main/java` and `src/test/java`); enforces `PascalCase` types, `camelCase` methods/fields/parameters/local variables, and `UPPER_SNAKE_CASE` `static final` constants (except `log`).

### SpotBugs
- **Plugin**: `spotbugs-maven-plugin` 4.10.3.0 (`spotbugs-annotations` 4.10.3, filter `spotbugs-exclude.xml`)
- **Configuration**: `effort=Max`, `threshold=Low`, `xmlOutput=true`

It catches:
- Null pointer dereferences (`NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE` — cache nullable return values like `Path.getFileName()` in a local variable before checking and dereferencing)
- Exposed synchronization lock objects in Lombok `@Getter` classes (`USO_UNSAFE_ACCESSIBLE_OBJECT_SYNCHRONIZATION` — annotate internal locks/lists with `@Getter(AccessLevel.NONE)`)
- Inconsistent synchronization (`IS2_INCONSISTENT_SYNC` — synchronize on a dedicated `@Getter(AccessLevel.NONE) private final Object lock = new Object();` and snapshot unlocked IDs before entering `synchronized`)
- Unwritten fields (`UWF_UNWRITTEN_FIELD`), unconfirmed casts (`BC_UNCONFIRMED_CAST`), unclosed resources, and mutable object exposure (`@SuppressFBWarnings` where mutable state is intentionally exposed for rendering performance)

---

## 5. Build Pipeline as Validation Gate

- `mvn package -DskipTests` — Runs `enforcer:enforce`, `checkstyle:check`, `compile`, `jar`, `shade`, and `.mvn/PublishJar.java` (atomically publishing `ship_editor.jar`).
- `mvn test -DskipTests=false` — Executes the full JUnit Jupiter and jqwik test suite (since `<skipTests>true</skipTests>` is set by default in `pom.xml` for fast packaging).
- `mvn spotbugs:check` — Runs SpotBugs static analysis verification.

### Shade Plugin Validation (Quirk)
If the `Log4j2PluginCacheFileTransformer` is missing or misconfigured, the shaded JAR will start but Log4j2 will silently fall back to `NullAppender`, producing zero log output. This is a **silent failure** — the application appears to work but cannot be debugged. The transformer merges `Log4j2Plugins.dat` cache files from all dependencies.

Similarly, if `ServicesResourceTransformer` is missing, JDBC driver auto-discovery fails and `DatabaseManager.getConnection()` throws `ClassNotFoundException` for `org.sqlite.JDBC` (which is why the explicit `Class.forName()` fallback exists).

---

## 6. Runtime Verification

### Manual Launch Test
The editor is launched via:
```bash
mvn exec:exec
```
or directly:
```bash
java -Xmx4g -XX:+UseG1GC -XX:+UseStringDeduplication \
     -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=20 \
     -Dsun.java2d.opengl=false -Dsun.java2d.d3d=false \
     -Dsun.java2d.noddraw=true -Dsun.awt.noerasebackground=true \
     -jar ./ship_editor.jar
```

Verification checklist:
- [ ] Window opens without exceptions
- [ ] OpenGL context initializes (checkerboard background visible)
- [ ] Sprite loading and rendering works
- [ ] Coordinate display updates on mouse movement
- [ ] Undo/redo functions correctly
- [ ] Database indexing completes without errors
- [ ] Uber-JAR launches identically to classpath launch

### GPU-Specific Quirk
On Linux with multiple GPUs (e.g., integrated + discrete), the editor must use the correct GPU. The `DRI_PRIME=1` environment variable or explicit `/dev/dri/card0` mapping may be needed to target the discrete GPU for adequate OpenGL 3.3 support.

---

## 7. `.jqwik-database`

A `.jqwik-database` file exists in the project root. This is jqwik's internal database for tracking which random seeds have been tested and which have found failures. It enables **shrinking** (finding minimal failing inputs) and **replay** (re-running previously failing seeds). The file is currently 4 bytes, indicating minimal or no persisted failure history.

---

## 8. Compiler and IDE Warning Resolutions

When writing and refactoring Java code, adhere to these conventions to keep the build completely warning-free:

### Null pointer warnings on conditional check variables (false-positives)
Avoid saving state to a boolean variable before performing null checks. Static analyzers (like Eclipse/ECJ) fail to link the boolean state to the null state of the original object.
- **Bad**:
  ```java
  boolean present = selected != null && selected.getPainter() != null;
  if (!present) return;
  selected.getPainter().doSomething(); // Compiler warning: potential null pointer access
  ```
- **Good**:
  ```java
  if (selected == null || selected.getPainter() == null) return;
  selected.getPainter().doSomething(); // Safe
  ```

### Autoboxing/Unboxing type safety in generic Consumers
When passing method references to generic containers/spinners that expect wrapper types (e.g. `Consumer<Integer>` or `Consumer<Boolean>`), do not use method references targeting primitives (e.g. `void setFluxVents(int)`). This triggers "Null type safety" warnings under strict ECJ compilation. Use lambdas with explicit null-safe defaults instead.
- **Bad**:
  ```java
  ventsSpinner.enableSpinner(layer, variant.getFluxVents(), maxVents, variant::setFluxVents);
  ```
- **Good**:
  ```java
  ventsSpinner.enableSpinner(layer, variant.getFluxVents(), maxVents, val -> variant.setFluxVents(val != null ? val : 0));
  ```

### Redundant Suppressions
Avoid leaving `@SuppressWarnings("unused")` or similar compiler overrides on classes/methods unless there is a specific, active reason to silence a compiler error. Redundant suppressions cause ECJ warnings about unused annotations.

### Headless Swing, EDT & LookAndFeel Test Hygiene
- Dispatch Swing LookAndFeel, `EventBus.publish()`, and component tree assertions on the EDT via `SwingUtilities.invokeAndWait(...)`; snapshot `UIManager.getLookAndFeel()` in `@BeforeEach` and restore it plus `Themes.setupColors()`, `EventBus.reset()`, and `UndoOverseer` stacks in `@AfterEach`.
- Because `DefaultListCellRenderer` reuses a flyweight `this` component instance across `getListCellRendererComponent(...)` calls, read properties (`getBackground()`, `getForeground()`) before rendering subsequent rows in assertions.
