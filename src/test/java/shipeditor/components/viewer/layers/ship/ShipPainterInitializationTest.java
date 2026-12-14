package shipeditor.components.viewer.layers.ship;

import org.junit.jupiter.api.Test;
import shipeditor.communication.EventBus;
import shipeditor.components.viewer.painters.points.ship.CenterPointPainter;
import shipeditor.utility.graphics.Sprite;

import java.awt.geom.Point2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShipPainterInitializationTest {
    @Test
    void usesSpriteCenterUntilShipCenterIsInitialized() throws Exception {
        ShipPainter painter = new ShipPainter(null);
        CenterPointPainter centerPainter = new CenterPointPainter(painter);
        try {
            painter.setAnchor(new Point2D.Double(10, 20));
            painter.setSprite(new Sprite(new BufferedImage(100, 60, BufferedImage.TYPE_INT_ARGB), null, "test.png"));
            assertEquals(new Point2D.Double(60, 50), painter.getRotationAnchor());

            Field field = ShipPainter.class.getDeclaredField("centerPointPainter");
            field.setAccessible(true);
            field.set(painter, centerPainter);
            centerPainter.setModuleAnchorOffset(new Point2D.Double(4, 5));
            assertEquals(new Point2D.Double(60, 50), painter.getEntityCenter());
            assertEquals(new Point2D.Double(60, 50), painter.getRotationAnchor());
            painter.getWithRotationInverse(new AffineTransform());
        } finally {
            centerPainter.cleanupListeners();
            EventBus.unsubscribeByParent(painter);
        }
    }
}
