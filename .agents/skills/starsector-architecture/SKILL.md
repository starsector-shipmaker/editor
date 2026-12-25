---
name: starsector-architecture
description: Teaches agents the starsector-shipmaker editor's internal architecture
---

# Starsector Shipmaker Architecture

## Core Architecture
- **EventBus**: Decoupled pub/sub communication. Events are records in `communication/events/`, and `EventBus.publish()` auto-marshals off-EDT callers onto the Swing EDT. Subscribe via `EventBus.subscribe(lifecycleParent, listener)`, `EventBus.subscribe(lifecycleParent, EventClass.class, handler)`, or the preferred stateless overload `EventBus.subscribe(lifecycleParent, EventClass.class, ClassName::handler)` (`BiConsumer<P, T>` backed by `StatelessParentListener` + `WeakReference` so painters and overseers do not leak via lambda `this` captures). Clean up explicitly via `EventBus.unsubscribeByParent(this)` or `EventBus.unsubscribe(listener)` (clears `"EventBus.listeners"` client properties and weak component tracking).
- **Undo/Redo & Dirty State**: `EditDispatch` posts edits (`PointEdits` including `BoundsListEdit`, `SlotEdits`, `FeatureEdits`, `SkinOverrideEdits`, and generic `PropertyValueEdit<T>` for `EditCategory.PROJECTILE` / `EditCategory.STYLE`). `UndoOverseer.finishAllEdits()` calls `EditDispatch.finishActiveContinuousEdit()` to finalize active continuous drag edits before saves/reloads. `LayerManager` tracks dirty layers, variants, skins, CSV entries (`markCsvUnsaved`), standalone projectiles (`markStandaloneProjectileUnsaved`), and standalone hull/engine styles (`markStyleUnsaved`) for `PrimaryWindow.confirmExit()` and `SaveCoordinator.saveAllLayers()`.
- **Layer & Painter Lifecycle**: `ViewerLayer` → `ShipLayer` / `WeaponLayer` / `ProjectileLayer`. Each owns a `LayerPainter` for canvas rendering. `WeaponSlotContextMenu` and `LayerManager` support editing or forking fitted module variants directly in tabs. `ShipPainter.getAllLoadedInstallables()` collects an identity set across active/loaded variants, skins, `runtimeBuiltIns`, and `builtInModules` for teardown via `InstalledFeature.cleanupForRemoval()` (skipping `isContainedInBuiltIns()` shared features when replacing an active variant). `WeaponSlotOverlayRenderer.cleanup()`, `WeaponSlotPainter.cleanupListeners()`, `LayerPainter`, and `AbstractPointPainter` clean up overlays and listeners on teardown.
- **Painters**: `ShipPainter` owns sub-painters: `WeaponSlotPainter`, `LaunchBayPainter`, `EngineSlotPainter`, `BoundPointsPainter`, `CenterPointPainter`, `ShieldPointPainter`. Weapon slots inherit `renderOrderMod` across creation, defaulting, and mirroring.
- **Save Validation & Skin Overrides**: `SaveCoordinator` exposes `PENDING_COMMITTERS` (`registerPendingCommitter`), `SKIP_COMMIT_PROPERTY`, and `INVALID_FIELD_PROPERTY`, blocking saves when focused/pending editors or inline fields fail validation (`WeaponFirePanelUtilities` FlatLaf `"JComponent.outline" = "error"`). `AbstractSkinOverridesPanel` wires staged override committers with `*` dirty indicators; `SkinSlotOverridesPanel` preserves unoverridden base angles/arcs via `WeaponSlotPoint.getBaseAngle()` and `getBaseArc()`.
- **Theme Contrast & Off-EDT Tree/Icon Loading**: `Themes` provides WCAG AA contrast helpers (`ensureReadableForeground`, `contrastRatio`), theme-aware semantic colors (`getSuccessColor`, `getWarningColor`, `getErrorColor`, `getAccentTextColor`, `getPinnedPackageTextColor`, `getReddishFontColor`, `getAlternateRowBackgroundColor`), and non-compounding `setupColors()` across `FlatDarkLaf` and `FlatLightLaf`; `WeaponType.getUiTextColor(Color)` adjusts weapon type badge/text colors against the active background. `WeaponCSVEntry` (`volatile` + `specLoadLock`, `isSpecLoadAttempted()`, `getKnownType()`), `HullmodCSVEntry`, and `WingCSVEntry` (`getCachedIcon(int)`, `preloadIconAsync()`, `WingCSVEntry.preloadEntryNameAsync()`) avoid synchronous DB/disk I/O on the EDT; `WeaponsTreePanel`, `HullsTreePanel`, and `WingsTreePanel` precompute display metadata inside `buildTreeNodesBackground()`. `ComponentUtilities.createIconFromColor()` and `InstalledFeatureCellRenderer` cache scaled icons safely.
- **Scrolling, Input Focus & DnD Contracts**: `TextScrollPanel` provides positive `getScrollableUnitIncrement` (`16`) and viewport-aware `getScrollableBlockIncrement`. `SortableList` and `SortableTree` preserve custom cell renderers across `updateUI()`. `SortableList`, `SortableTabbedPane`, and `ViewerDropReceiver` enforce AWT `acceptDrop`/`rejectDrop`/`dropComplete` contracts, empty-flavor/bounds/cross-pane guards, and reject raw hull drops in `VARIANT_MODULES` mode cleanly (consistent with `DraggedObjectsPainter`). `ViewerKeyShortcutHandler` gates `VK_BACK_SPACE`, `Ctrl+C`, and `Ctrl+V` with `isCanvasFocused()`.
- **UI Strings / Localization**: Hardcoded UI strings are managed via `shipeditor.utility.text.StringManager`. Values are extracted to JSON resource files (e.g., `system_messages.json`, `ui_general.json`) and retrieved via `StringManager.getString(KEY)`.
- **Shared UI Base Classes & Dialog Helpers**:
  - `AbstractCenterPanel`: Base class for `CollisionPanel` and `ShieldPanel` (unifies auto-calculate radius, sprite center snapping, opacity slider, visibility dropdown, coordinates readout, and radius spinner).
  - `AbstractSkinOverridesPanel`: Base class for `SkinSlotOverridesPanel` and `SkinEngineOverridesPanel`.
  - `AbstractWingListPane`: Base class for `BaseWingListPane` and `SkinWingListPane`.
  - `AbstractHullmodsListPane`: Base class for `BaseHullmodsListPane`, `SkinHullmodsListPane`, and `VariantHullmodsListPane`.
  - `AbstractQAReportDialog`: Base class for `HullQAReportDialog` and `WeaponQAReportDialog`.
  - `DialogHelper`: Centralizes `resolvePackageName()` and `resolveModIdName()` for `PickHullmodDialog` and `PickWeaponDialog`.
- **Graphics & Geometric Algorithms**:
  - `PolygonSimplifier` (Douglas-Peucker polygon decimation) and `SpriteContourTracer` (Moore-Neighbor boundary tracing with Jacob's stopping criterion), delegated to by `CollisionHullGenerator` and `SpriteOutlineTracer`.

## Launch Bay Architecture
- `LaunchBay`: Data model (id, arc, angle, size, mount, renderOrderMod, portPoints list)
- `LaunchPortPoint`: Physical spawn coordinate. Extends `BaseWorldPoint`, implements `SlotPoint`. Delegates properties to parent `LaunchBay`.
- `LaunchBayPainter`: Manages both `baysList` (LaunchBay objects) and `portsIndex` (LaunchPortPoint objects). Hotkeys: Shift=add port to selected bay, Ctrl=create new bay.
- `BayDataControlPane`: UI panel for editing bay properties (angle, arc, size, mount, ID).
- `LaunchBaysTree`: Tree view where bays are parent nodes, ports are draggable children.

## Data Loading Pipeline
1. `JsonSpecLoader.loadHullFile()` → Jackson deserializes to `HullSpecFile` (retaining custom fields via `@JsonAnySetter`)
2. `ShipPainterInitialization.loadHullData()` → converts JSON data to canvas entities
3. `initSlots()` → iterates `weaponSlots[]`, creates `WeaponSlotPoint` or `LaunchBay`+`LaunchPortPoint`
4. `rotatePointByCenter()` → transforms JSON coords to canvas coords (90° CCW rotation)

## Data Saving Pipeline
1. `SaveHullAction.rebuildHullFile()` → collects all editor state
2. `rebuildWeaponSlots()` → merges weapon slots + launch bays
3. `transformSlotsFromBays()` → converts `LaunchPortPoint` canvas positions back to JSON coords via `SHIP_CENTER` mode
4. `SlotLocationsSerializer` → writes `Point2D.Double[]` as flat `[x1, y1, x2, y2]` array
5. Single-port bays auto-duplicate their coordinate
6. `SaveActionUtilities.mergeUnrecognizedProperties()` → preserves unrecognized third-party mod JSON fields across `SaveHullAction`, `SaveVariantAction`, `SaveWeaponAction`, and `SaveProjectileAction`
7. `SaveVariantAction.saveVariant()` → performs cascading save detection for dirty fitted module variants via `LayerManager.isVariantDirty()`
8. `SaveCSVAction` & `CSVIDSyncHandler` → perform UTF-8 BOM-aware row ID lookup (`findRowId`, `findRowIdKey`) and atomic CSV saving
9. `SaveStyleAction` & `SaveProjectileAction` → serialize dirty standalone `HullStyle`/`EngineStyle` color edits (`hull_styles.json`/`engine_styles.json`) and standalone `.proj` edits via `SaveCoordinator.saveAllLayers()` or tree panel save actions after `SaveCoordinator.commitFocusedEditor()` passes validation

## Coordinate Transforms
| Direction | Method | Formula |
|---|---|---|
| Load (JSON→Canvas) | `rotatePointByCenter(input, tc)` | `canvasX = -input.Y + tc.X`, `canvasY = -input.X + tc.Y` |
| Save (Canvas→JSON) | `SHIP_CENTER` mode | `jsonX = -(canvasY - centerY)`, `jsonY = -(canvasX - centerX)` |

These are exact mathematical inverses.

## Additional Resources
- [event_bus_template.md](file:///run/media/banglc/work/starsector/starsector-shipmaker/.agents/skills/starsector-architecture/resources/event_bus_template.md): Template for defining and subscribing to EventBus events.
- [EventSubscriptionExample.java.txt](file:///run/media/banglc/work/starsector/starsector-shipmaker/.agents/skills/starsector-architecture/examples/EventSubscriptionExample.java.txt): Reference implementation of lifecycle-bound EventBus subscriptions.
- [find_leaking_subscribers.sh](file:///run/media/banglc/work/starsector/starsector-shipmaker/.agents/skills/starsector-architecture/scripts/find_leaking_subscribers.sh): Script to detect classes subscribing to `EventBus` without corresponding unsubscription.
