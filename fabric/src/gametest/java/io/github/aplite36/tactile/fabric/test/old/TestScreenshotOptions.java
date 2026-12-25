//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import java.nio.file.Path;

public final class TestScreenshotOptions {
    final String name;
    boolean counter = true;
    int width, height;
    Path dir;

    private TestScreenshotOptions(String name) {
        this.name = name;
    }

    public static TestScreenshotOptions of(String name) {
        return new TestScreenshotOptions(name);
    }

    public TestScreenshotOptions disableCounterPrefix() {
        counter = false;
        return this;
    }

    public TestScreenshotOptions withSize(int width, int height) {
        this.width = width;
        this.height = height;
        return this;
    }

    public TestScreenshotOptions withDestinationDir(Path dir) {
        this.dir = dir;
        return this;
    }
}
*///?}
