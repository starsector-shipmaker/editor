package shipeditor.components.viewer.control;

import shipeditor.communication.EventBus;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawKeyPressed;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawKeyReleased;

import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;

/** Allows Q to stand in for Alt when a window manager intercepts Alt-drag. */
public final class AlternativeModifierMouseHandler extends MouseAdapter {
    private final ViewerControl delegate;
    private boolean alternativeDown;

    public AlternativeModifierMouseHandler(ViewerControl delegate) {
        this.delegate = delegate;
    }

    public void installOn(java.awt.Component canvas) {
        canvas.addMouseListener(this);
        canvas.addMouseMotionListener(this);
        canvas.addMouseWheelListener(this);
        canvas.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_Q && !alternativeDown) {
                    alternativeDown = true;
                    publishAltKey(event, true);
                }
            }

            @Override
            public void keyReleased(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_Q && alternativeDown) {
                    alternativeDown = false;
                    publishAltKey(event, false);
                }
            }
        });
        canvas.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent event) {
                if (alternativeDown) {
                    alternativeDown = false;
                    KeyEvent release = new KeyEvent(canvas, KeyEvent.KEY_RELEASED, System.currentTimeMillis(),
                            0, KeyEvent.VK_ALT, KeyEvent.CHAR_UNDEFINED);
                    EventBus.publish(new ViewerRawKeyReleased(release));
                }
            }
        });
    }

    private void publishAltKey(KeyEvent event, boolean pressed) {
        KeyEvent altEvent = new KeyEvent(event.getComponent(), pressed ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED,
                event.getWhen(), event.getModifiersEx(), KeyEvent.VK_ALT, KeyEvent.CHAR_UNDEFINED);
        if (pressed) {
            EventBus.publish(new ViewerRawKeyPressed(altEvent));
        } else {
            EventBus.publish(new ViewerRawKeyReleased(altEvent));
        }
    }

    static MouseEvent withAlternativeModifier(MouseEvent event, boolean alternativeDown) {
        if (!alternativeDown || event.isAltDown()) {
            return event;
        }
        return new MouseEvent(event.getComponent(), event.getID(), event.getWhen(),
                event.getModifiersEx() | InputEvent.ALT_DOWN_MASK, event.getX(), event.getY(),
                event.getXOnScreen(), event.getYOnScreen(), event.getClickCount(), event.isPopupTrigger(),
                event.getButton());
    }

    @Override public void mouseClicked(MouseEvent event) { delegate.mouseClicked(withAlternativeModifier(event, alternativeDown)); }
    @Override public void mousePressed(MouseEvent event) { delegate.mousePressed(withAlternativeModifier(event, alternativeDown)); }
    @Override public void mouseReleased(MouseEvent event) { delegate.mouseReleased(withAlternativeModifier(event, alternativeDown)); }
    @Override public void mouseEntered(MouseEvent event) { delegate.mouseEntered(withAlternativeModifier(event, alternativeDown)); }
    @Override public void mouseExited(MouseEvent event) { delegate.mouseExited(withAlternativeModifier(event, alternativeDown)); }
    @Override public void mouseDragged(MouseEvent event) { delegate.mouseDragged(withAlternativeModifier(event, alternativeDown)); }
    @Override public void mouseMoved(MouseEvent event) { delegate.mouseMoved(withAlternativeModifier(event, alternativeDown)); }
    @Override public void mouseWheelMoved(MouseWheelEvent event) { delegate.mouseWheelMoved(event); }
}
