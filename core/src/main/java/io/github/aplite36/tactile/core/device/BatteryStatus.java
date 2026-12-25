package io.github.aplite36.tactile.core.device;

/**
 * From report 0x43.
 *
 * @param chargeState raw charge-state byte (meaning of each value not yet mapped)
 * @param percent     0..100
 */
public record BatteryStatus(int chargeState, int percent) {
}
