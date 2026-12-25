package io.github.aplite36.tactile.fabric.gui;

/** A Tactile screen where X puts the selected setting back to its default. */
public interface ResetAction {
    /** Returns true if X was used, so it isn't also a right click. */
    boolean resetSelected();
}
