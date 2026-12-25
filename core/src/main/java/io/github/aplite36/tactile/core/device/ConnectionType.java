package io.github.aplite36.tactile.core.device;

/** How the controller reaches the computer. Affects the report rate (BLE ~72 Hz, puck ~263 Hz). */
public enum ConnectionType {
    BLUETOOTH("Bluetooth"),
    PUCK("puck"),
    USB("USB cable");

    public final String label;

    ConnectionType(String label) {
        this.label = label;
    }

}
