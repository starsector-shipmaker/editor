package shipeditor.representation;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;
import java.nio.file.Path;
import shipeditor.parsing.loading.IndexScannerTask.IndexOutcome;

/** Tracks unsaved documents by their session owner and identity. */
public final class DocumentChangeManager {
    public enum DocumentType {
        HULL, SKIN, VARIANT, WEAPON, PROJECTILE, CSV, STYLE
    }

    public record FailedIndex(Object owner, DocumentType type, Object document, Path path) { }

    private static final class DocumentState {
        private final UUID id = UUID.randomUUID();
        private long revision;
        private long savedRevision;
        private Path path;
        private IndexOutcome indexOutcome;
    }

    private final Map<Object, Map<DocumentType, Map<Object, DocumentState>>> documentsByOwner = new IdentityHashMap<>();

    public void markDirty(Object owner, DocumentType type, Object document) {
        if (owner == null || type == null || document == null) return;
        DocumentState state = documentsByOwner.computeIfAbsent(owner, ignored -> new EnumMap<>(DocumentType.class))
                .computeIfAbsent(type, ignored -> new IdentityHashMap<>())
                .computeIfAbsent(document, ignored -> new DocumentState());
        state.revision++;
    }

    public void markSaved(Object owner, DocumentType type, Object document) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        if (documents == null) return;
        Map<Object, DocumentState> states = documents.get(type);
        DocumentState state = states != null ? states.get(document) : null;
        if (state != null) state.savedRevision = state.revision;
    }

    public void clearType(Object owner, DocumentType type) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        if (documents == null) return;
        Map<Object, DocumentState> states = documents.get(type);
        if (states != null) {
            for (DocumentState state : states.values()) state.savedRevision = state.revision;
        }
    }

    public void clearOwner(Object owner) {
        documentsByOwner.remove(owner);
    }

    public boolean isDirty(Object owner, DocumentType type, Object document) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        Map<Object, DocumentState> states = documents != null ? documents.get(type) : null;
        DocumentState state = states != null ? states.get(document) : null;
        return state != null && state.revision != state.savedRevision;
    }

    public boolean isTypeDirty(Object owner, DocumentType type) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        Map<Object, DocumentState> states = documents != null ? documents.get(type) : null;
        if (states != null) {
            for (DocumentState state : states.values()) {
                if (state.revision != state.savedRevision) return true;
            }
        }
        return false;
    }

    public <T> List<T> getDirtyDocuments(Object owner, DocumentType type, Class<T> documentClass) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        Map<Object, DocumentState> states = documents != null ? documents.get(type) : null;
        List<T> result = new ArrayList<>();
        if (states != null) {
            for (Map.Entry<Object, DocumentState> entry : states.entrySet()) {
                DocumentState state = entry.getValue();
                if (state.revision != state.savedRevision && documentClass.isInstance(entry.getKey())) {
                    result.add(documentClass.cast(entry.getKey()));
                }
            }
        }
        return result;
    }

    public UUID getDocumentId(Object owner, DocumentType type, Object document) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        Map<Object, DocumentState> states = documents != null ? documents.get(type) : null;
        DocumentState state = states != null ? states.get(document) : null;
        return state != null ? state.id : null;
    }

    public void recordIndexOutcome(Object owner, DocumentType type, Object document, Path path, IndexOutcome outcome) {
        if (owner == null || type == null || document == null) return;
        DocumentState state = documentsByOwner.computeIfAbsent(owner, ignored -> new EnumMap<>(DocumentType.class))
                .computeIfAbsent(type, ignored -> new IdentityHashMap<>())
                .computeIfAbsent(document, ignored -> new DocumentState());
        state.path = path;
        state.indexOutcome = outcome;
    }

    public IndexOutcome getIndexOutcome(Object owner, DocumentType type, Object document) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        Map<Object, DocumentState> states = documents != null ? documents.get(type) : null;
        DocumentState state = states != null ? states.get(document) : null;
        return state != null ? state.indexOutcome : null;
    }

    public Path getDocumentPath(Object owner, DocumentType type, Object document) {
        Map<DocumentType, Map<Object, DocumentState>> documents = documentsByOwner.get(owner);
        Map<Object, DocumentState> states = documents != null ? documents.get(type) : null;
        DocumentState state = states != null ? states.get(document) : null;
        return state != null ? state.path : null;
    }

    public boolean isOwnerDirty(Object owner) {
        for (DocumentType type : DocumentType.values()) {
            if (isTypeDirty(owner, type)) return true;
        }
        return false;
    }

    public <T> List<T> getDirtyOwners(Class<T> ownerClass) {
        List<T> result = new ArrayList<>();
        for (Object owner : documentsByOwner.keySet()) {
            if (ownerClass.isInstance(owner) && isOwnerDirty(owner)) result.add(ownerClass.cast(owner));
        }
        return result;
    }

    public List<FailedIndex> getFailedIndexes() {
        List<FailedIndex> result = new ArrayList<>();
        for (var owner : documentsByOwner.entrySet()) {
            for (var type : owner.getValue().entrySet()) {
                for (var document : type.getValue().entrySet()) {
                    DocumentState state = document.getValue();
                    if (state.indexOutcome == IndexOutcome.FAILED && state.path != null) {
                        result.add(new FailedIndex(owner.getKey(), type.getKey(), document.getKey(), state.path));
                    }
                }
            }
        }
        return result;
    }
}
