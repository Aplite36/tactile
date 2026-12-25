package io.github.aplite36.tactile.core.diagram;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.diagram.ControllerDiagram.View;
import io.github.aplite36.tactile.core.input.Control;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ControllerDiagramTest {
    @Test
    void everyControlHasExactlyOnePart() {
        Set<Control> seen = new HashSet<>();
        for (ControllerDiagram.Part p : ControllerDiagram.PARTS) {
            if (p.control() != null) assertTrue(seen.add(p.control()), "duplicate " + p.control());
        }
        Set<Control> expected = new HashSet<>();
        expected.addAll(java.util.List.of(Control.values()));
        assertEquals(expected, seen);
    }

    @Test
    void partsFitTheirViewAndEveryOneCanBeClicked() {
        for (var p : ControllerDiagram.PARTS) {
            var b = p.bounds();
            assertTrue(b.x() >= 0 && b.y() >= 0 && b.right() <= ControllerDiagram.width(p.view())
                    && b.bottom() <= ControllerDiagram.height(p.view()), p.id() + " out of bounds");
            if (p.control() == null) continue;
            int hits = 0;
            for (double y = b.y() + 0.25; y < b.bottom(); y += 0.5)
                for (double x = b.x() + 0.25; x < b.right(); x += 0.5)
                    if (ControllerDiagram.partAt(p.view(), x, y) == p) hits++;
            assertTrue(hits >= 4, p.id() + " can barely be clicked (" + hits + " cells)");
        }
    }

    @Test
    void clickingFindsTheRightPartInItsOwnViewOnly() {
        for (var p : ControllerDiagram.PARTS) {
            if (p.control() == null) continue;
            double[] pt = pointOn(p);
            assertEquals(p, ControllerDiagram.partAt(p.view(), pt[0], pt[1]), p.id());
            View other = p.view() == View.FRONT ? View.BACK : View.FRONT;
            assertNotEquals(p, ControllerDiagram.partAt(other, pt[0], pt[1]), p.id() + " is clickable in the wrong view");
        }
        assertNull(ControllerDiagram.partAt(View.FRONT, 1, 1), "empty corner");
    }

    @Test
    void clickAreasDontOverlap() {
        for (View v : View.values()) {
            for (double y = 0.25; y < ControllerDiagram.height(v); y += 0.5) {
                for (double x = 0.25; x < ControllerDiagram.width(v); x += 0.5) {
                    int n = 0;
                    for (var p : ControllerDiagram.PARTS) if (p.view() == v && p.control() != null && p.contains(x, y)) n++;
                    assertTrue(n <= 1, "overlap at " + x + "," + y + " in " + v);
                }
            }
        }
    }

    /** The middle of the part's area if that's on it, else the first cell on it. */
    private static double[] pointOn(ControllerDiagram.Part p) {
        var b = p.bounds();
        if (p.contains(b.centerX(), b.centerY())) return new double[]{b.centerX(), b.centerY()};
        for (double y = b.y() + 0.25; y < b.bottom(); y += 0.5)
            for (double x = b.x() + 0.25; x < b.right(); x += 0.5)
                if (p.contains(x, y)) return new double[]{x, y};
        throw new AssertionError(p.id() + " has an empty click area");
    }

    @Test
    void sticksHaveACentreInsideTheirWell() {
        for (String id : new String[]{"lstick", "rstick"}) {
            var s = ControllerDiagram.stick(id);
            assertNotNull(s, id);
            var b = ControllerDiagram.byId(id).bounds();
            assertTrue(b.contains(s.cx(), s.cy()), id + " cap centre is outside its well");
        }
        assertTrue(ControllerDiagram.CAP_SIZE > 0 && ControllerDiagram.STICK_TRAVEL > 0);
    }

    @Test
    void lightsFollowState() {
        ControllerState s = new ControllerState(0, Button.A.bit | Button.L_PAD_TOUCH.bit, 16384, 0, 32767, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
        assertEquals(1f, ControllerDiagram.activity(ControllerDiagram.byControl(Control.A), s));
        assertEquals(0f, ControllerDiagram.activity(ControllerDiagram.byControl(Control.B), s));
        assertEquals(0.5f, ControllerDiagram.activity(ControllerDiagram.byControl(Control.LT), s), 0.01);
        assertEquals(0.5f, ControllerDiagram.activity(ControllerDiagram.byControl(Control.L_PAD_CLICK), s));
    }
}
