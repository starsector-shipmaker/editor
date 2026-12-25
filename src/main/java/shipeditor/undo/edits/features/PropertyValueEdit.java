package shipeditor.undo.edits.features;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.undo.AbstractEdit;
import shipeditor.utility.UtilityEnums.EditCategory;

import java.util.function.Consumer;

/**
 * Reusable undo/redo edit for single-value property updates (spec fields, style colors, etc.).
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
public class PropertyValueEdit<T> extends AbstractEdit {

    private final String name;
    private final EditCategory category;
    private final LayerPainter layerPainter;
    private final T oldValue;
    private final T newValue;
    private final Consumer<T> setter;
    private final Runnable afterChange;

    public PropertyValueEdit(String name,
                             EditCategory category,
                             Object targetEntity,
                             LayerPainter layerPainter,
                             T oldValue,
                             T newValue,
                             Consumer<T> setter,
                             Runnable afterChange) {
        this.name = name;
        this.category = category != null ? category : EditCategory.NONE;
        this.layerPainter = layerPainter;
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.setter = setter;
        this.afterChange = afterChange;
        setTargetEntity(targetEntity);
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public EditCategory getCategory() {
        return category;
    }

    @Override
    public LayerPainter getLayerPainter() {
        return layerPainter;
    }

    @Override
    public void undo() {
        setter.accept(oldValue);
        if (afterChange != null) {
            afterChange.run();
        }
    }

    @Override
    public void redo() {
        setter.accept(newValue);
        if (afterChange != null) {
            afterChange.run();
        }
    }

    @Override
    public void cleanupReferences() {
        // Property values are lightweight specs/immutable scalars; no sub-edit cleanup needed.
    }
}
