package io.github.aplite36.tactile.core.device;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the packets the probe recorded during the guided walkthrough. */
final class Fixtures {
    record Packet(double t, String step, byte[] data) {
        int id() {
            return data[0] & 0xFF;
        }
    }

    private static final Pattern LINE = Pattern.compile(
            "\"t\":\\s*([0-9.]+),\\s*\"step\":\\s*(null|\"([^\"]*)\"),\\s*\"hex\":\\s*\"([0-9a-f]+)\"");

    static Path dir() {
        return Path.of(System.getProperty("tactile.fixtures", "../fixtures"));
    }

    static List<Packet> bleMap() throws IOException {
        List<Packet> out = new ArrayList<>();
        for (String line : Files.readAllLines(dir().resolve("ble-map-2026-12-12.jsonl"))) {
            Matcher m = LINE.matcher(line);
            if (!m.find()) throw new IllegalStateException("Unparsed fixture line: " + line);
            out.add(new Packet(Double.parseDouble(m.group(1)), m.group(3), HexFormat.of().parseHex(m.group(4))));
        }
        return out;
    }

    static String summary() throws IOException {
        return Files.readString(dir().resolve("ble-map-2026-12-12-summary.json"));
    }

    private Fixtures() {
    }
}
