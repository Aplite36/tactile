package io.github.aplite36.tactile.core.device;

/**
 * A report to send to the controller. {@code body} excludes the report ID.
 *
 * @param feature true for a feature report (settings), false for an output report (haptics)
 */
public record OutputReport(int id, byte[] body, boolean feature) {
}
