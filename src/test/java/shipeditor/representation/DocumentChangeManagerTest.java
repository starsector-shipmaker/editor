package shipeditor.representation;

import org.junit.jupiter.api.Test;
import shipeditor.representation.DocumentChangeManager.DocumentType;

import static org.junit.jupiter.api.Assertions.*;

class DocumentChangeManagerTest {
    @Test
    void tracksDocumentsIndependentlyByOwnerAndIdentity() {
        DocumentChangeManager changes = new DocumentChangeManager();
        Object firstLayer = new Object();
        Object secondLayer = new Object();
        Object firstSkin = new String("same");
        Object secondSkin = new String("same");
        changes.markDirty(firstLayer, DocumentType.SKIN, firstSkin);
        changes.markDirty(firstLayer, DocumentType.SKIN, secondSkin);
        changes.markDirty(secondLayer, DocumentType.SKIN, firstSkin);
        var documentId = changes.getDocumentId(firstLayer, DocumentType.SKIN, firstSkin);

        changes.markSaved(firstLayer, DocumentType.SKIN, firstSkin);
        assertFalse(changes.isDirty(firstLayer, DocumentType.SKIN, firstSkin));
        assertTrue(changes.isDirty(firstLayer, DocumentType.SKIN, secondSkin));
        assertTrue(changes.isDirty(secondLayer, DocumentType.SKIN, firstSkin));
        changes.markDirty(firstLayer, DocumentType.SKIN, firstSkin);
        assertEquals(documentId, changes.getDocumentId(firstLayer, DocumentType.SKIN, firstSkin));
        changes.clearOwner(firstLayer);
        assertFalse(changes.isTypeDirty(firstLayer, DocumentType.SKIN));
        assertTrue(changes.isTypeDirty(secondLayer, DocumentType.SKIN));
    }

    @Test
    void savingOneCategoryDoesNotClearAnother() {
        DocumentChangeManager changes = new DocumentChangeManager();
        Object layer = new Object();
        changes.markDirty(layer, DocumentType.HULL, layer);
        changes.markDirty(layer, DocumentType.PROJECTILE, layer);
        changes.clearType(layer, DocumentType.HULL);
        assertFalse(changes.isTypeDirty(layer, DocumentType.HULL));
        assertTrue(changes.isTypeDirty(layer, DocumentType.PROJECTILE));
    }

    @Test
    void indexFailureIsRecordedSeparatelyFromFileSave() {
        DocumentChangeManager changes = new DocumentChangeManager();
        Object layer = new Object();
        var path = java.nio.file.Path.of("saved.proj");
        changes.markDirty(layer, DocumentType.PROJECTILE, layer);
        var id = changes.getDocumentId(layer, DocumentType.PROJECTILE, layer);
        changes.recordIndexOutcome(layer, DocumentType.PROJECTILE, layer, path,
                shipeditor.parsing.loading.IndexScannerTask.IndexOutcome.FAILED);
        changes.markSaved(layer, DocumentType.PROJECTILE, layer);
        assertFalse(changes.isDirty(layer, DocumentType.PROJECTILE, layer));
        assertEquals(path, changes.getDocumentPath(layer, DocumentType.PROJECTILE, layer));
        assertEquals(id, changes.getDocumentId(layer, DocumentType.PROJECTILE, layer));
        assertEquals(shipeditor.parsing.loading.IndexScannerTask.IndexOutcome.FAILED,
                changes.getIndexOutcome(layer, DocumentType.PROJECTILE, layer));
        assertEquals(1, changes.getFailedIndexes().size());
        changes.recordIndexOutcome(layer, DocumentType.PROJECTILE, layer, path,
                shipeditor.parsing.loading.IndexScannerTask.IndexOutcome.INDEXED);
        assertTrue(changes.getFailedIndexes().isEmpty());
    }
}
