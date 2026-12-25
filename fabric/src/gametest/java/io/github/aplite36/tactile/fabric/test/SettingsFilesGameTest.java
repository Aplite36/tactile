package io.github.aplite36.tactile.fabric.test;

import com.google.gson.Gson;
import io.github.aplite36.tactile.core.config.ProfileCode;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import io.github.aplite36.tactile.fabric.ConfigStore;
import io.github.aplite36.tactile.fabric.ProfileStore;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.toasts.SystemToast;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.stream.Stream;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.check;

/** The settings and profile files: broken ones, ones from other versions, and two games sharing them. */
public final class SettingsFilesGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try {
            brokenFiles();
            restoredNotice(ctx);
            changesWhilePlaying();
            profileNames();
            hostileCodes();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** A folder like config/, with its settings file and profiles. */
    private record Config(Path dir, Path file, ConfigStore store, ProfileStore profiles) {
        static Config make() throws IOException {
            Path dir = Files.createTempDirectory("tactile-files");
            Path file = dir.resolve("tactile_controller.json");
            return new Config(dir, file, new ConfigStore(file), new ProfileStore(dir.resolve("tactile_controller").resolve("profiles")));
        }

        /** Whether any file here still says exactly this. */
        boolean kept(String text) throws IOException {
            try (Stream<Path> all = Files.walk(dir)) {
                for (Path p : all.filter(Files::isRegularFile).toList()) if (Files.readString(p).equals(text)) return true;
            }
            return false;
        }
    }

    private static TactileConfig withSpeed(float yawSpeed) {
        TactileConfig c = new TactileConfig();
        c.camera.yawSpeed = yawSpeed;
        return c;
    }

    /** A file that can't be read is kept, and the profile's own copy is used in its place. */
    private static void brokenFiles() throws IOException {
        String whole = new Gson().toJson(withSpeed(200));
        for (String text : List.of("", "{", "[]", "5", "null", whole.substring(0, whole.length() / 2), "{\"camera\":5}",
                "{\"camera\":{\"yawSpeed\":\"fast\"}}", "{\"camera\":" + "[".repeat(100_000) + "]".repeat(100_000) + "}")) {
            String name = "settings file '" + text.substring(0, Math.min(30, text.length())) + "'";
            Config c = Config.make();
            c.profiles.saveCurrent(withSpeed(200));
            Files.writeString(c.file, text);
            TactileConfig loaded = c.store.load(c.profiles);
            c.profiles.saveCurrent(loaded);
            check(loaded.camera.yawSpeed == 200, name + ": the settings come back from the profile");
            check(text.isEmpty() || c.kept(text), name + ": the broken file is kept");
        }

        Config two = Config.make();
        TactileConfig used = withSpeed(200);
        used.profile = "Used";
        two.profiles.saveCurrent(used);
        two.dir.resolve("tactile_controller/profiles/Used.json").toFile().setLastModified(1_000_000_000_000L);
        two.profiles.saveCurrent(withSpeed(300));
        two.dir.resolve("tactile_controller/profiles/Default.json").toFile().setLastModified(1_100_000_000_000L);
        two.profiles.saveCurrent(used);
        Files.writeString(two.file, "{");
        check(two.store.load(two.profiles).profile.equals("Used"), "with two profiles, the one last in use comes back, even unchanged");

        Config c = Config.make();
        for (String text : List.of("first{", "second{")) {
            Files.writeString(c.file, text);
            c.store.load(c.profiles);
        }
        check(c.kept("first{") && c.kept("second{"), "a second broken file doesn't replace the backup of the first");

        c = Config.make();
        String newer = "{\"version\":99,\"camera\":{\"yawSpeed\":200},\"later\":{\"a\":1}}";
        Files.writeString(c.file, newer);
        check(c.store.load(c.profiles).camera.yawSpeed == 200, "a file from a newer version is read");
        check(c.kept(newer), "a file from a newer version is kept, with the settings this one doesn't know");

        // Settings that were taken out, even with values nobody could read, take nothing else with them.
        c = Config.make();
        Files.writeString(c.file, "{\"version\":5,\"profile\":\"Mine\",\"movement\":{\"deadZone\":0.2,\"outerZone\":0.8},"
                + "\"camera\":{\"yawSpeed\":200,\"outerZone\":\"far\",\"accelerationMs\":900,\"acceleration\":true,\"accelerationMax\":3}}");
        TactileConfig old = c.store.load(c.profiles);
        check(old.profile.equals("Mine") && old.movement.deadZone == 0.2f && old.camera.yawSpeed == 200
                && old.camera.acceleration && old.camera.accelerationMax == 3, "settings that were taken out are skipped and the rest is kept");
        try (Stream<Path> all = Files.list(c.dir)) {
            check(all.toList().equals(List.of(c.file)), "with no backup: the file was fine");
        }

        c = Config.make();
        Files.createDirectories(c.file.resolve("inside"));
        c.store.load(c.profiles);
        check(Files.isRegularFile(c.file), "a folder in the way is moved aside and settings are saved");
        System.out.println("[tactile-gametest] ok: broken settings files");
    }

    /** Settings brought back from a broken file are mentioned, but not a missing file or a good one. */
    private static void restoredNotice(ClientGameTestContext ctx) throws IOException {
        for (String text : new String[]{null, new Gson().toJson(withSpeed(200)), "{"}) {
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> mc.gui.toastManager().clear());
            Config c = Config.make();
            c.profiles.saveCurrent(withSpeed(200));
            if (text != null) Files.writeString(c.file, text);
            ctx.runOnClient(mc -> c.store.load(c.profiles));
            ctx.waitTicks(2);
            boolean told = ctx.computeOnClient(mc -> mc.gui.toastManager().getToast(SystemToast.class, restoredToast()) != null);
            check(told == "{".equals(text), "told about restored settings only when the file was broken: " + text);
        }
        ctx.waitTicks(20);
        ctx.takeScreenshot("settings-restored");
        System.out.println("[tactile-gametest] ok: restored settings are mentioned");
    }

    private static SystemToast.SystemToastId restoredToast() {
        try {
            var f = TactileClient.class.getDeclaredField("RESTORED_TOAST");
            f.setAccessible(true);
            return (SystemToast.SystemToastId) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    /** The file is read again when something else changes it, and only then. */
    private static void changesWhilePlaying() throws IOException {
        Config c = Config.make();
        TactileConfig mine = c.store.load(c.profiles);
        ConfigStore other = new ConfigStore(c.file);
        other.load(c.profiles);
        for (int i = 0; i < 3; i++) {
            check(c.store.reloadIfChanged() == null && other.reloadIfChanged() == null, "two games don't keep setting each other off");
        }

        other.save(withSpeed(300));
        touch(c.file, 10);
        TactileConfig theirs = c.store.reloadIfChanged();
        check(theirs != null && theirs.camera.yawSpeed == 300, "a change made by another game is picked up");

        String typo = new Gson().toJson(withSpeed(250)) + "}}";
        Files.writeString(c.file, typo);
        touch(c.file, 20);
        check(c.store.reloadIfChanged() == null, "a typo made while playing leaves the settings in use alone");
        check(Files.readString(c.file).equals(typo), "and leaves the file as it is, to be put right");
        c.store.save(mine);
        check(c.kept(typo), "until settings are saved over it, when it's kept beside them");
        System.out.println("[tactile-gametest] ok: settings files changed while playing");
    }

    /** Names that are hard on the file system each keep a file of their own. */
    private static void profileNames() throws IOException {
        Config c = Config.make();
        TactileConfig pvp = withSpeed(200);
        pvp.profile = "PvP";
        TactileConfig other = c.profiles.create(pvp);
        check(!c.profiles.rename(other, "PvP!"), "PvP! is turned down: it would share a file with PvP");
        check(c.profiles.names(other).equals(List.of("Profile", "PvP")), "both are still listed");
        check(c.profiles.load(other, "PvP").camera.yawSpeed == 200, "and PvP keeps its settings");

        for (String name : List.of("\u041f\u0440\u043e\u0444\u0438\u043b\u044c", "\u65e5\u672c\u8a9e", "../../up", "Bow \ud83d\ude00", "x".repeat(40))) {
            TactileConfig odd = c.profiles.create(pvp);
            odd.camera.yawSpeed = 123;
            check(c.profiles.rename(odd, name), "a profile can be called " + name);
            check(c.profiles.load(pvp, name).camera.yawSpeed == 123, "and is found again");
        }

        TactileConfig friend = withSpeed(300);
        friend.profile = "Friend";
        Files.writeString(c.dir.resolve("tactile_controller/profiles/download 1.json"), new Gson().toJson(friend));
        check(c.profiles.load(pvp, "download 1").camera.yawSpeed == 300, "a profile file copied in goes by its file name");

        Path broken = c.dir.resolve("tactile_controller/profiles/Profile.json");
        Files.writeString(broken, "mine{");
        c.profiles.create(pvp);
        check(c.kept("mine{"), "a new profile doesn't replace a broken file with its name");
        System.out.println("[tactile-gametest] ok: profile names");
    }

    /** A pasted profile code can hold anything: it's added as a usable profile or turned down. */
    private static void hostileCodes() throws IOException {
        Config c = Config.make();
        TactileConfig current = withSpeed(200);
        String good = c.profiles.export(current);
        String deep = "[".repeat(30_000) + "]".repeat(30_000);
        for (String code : List.of("", "hello", "TACTILE1:", "TACTILE1:!!!!", "TACTILE1:AAAA", good.substring(0, good.length() / 2),
                "TACTILE1:" + "A".repeat(5_000_000), "x".repeat(5_000_000), ProfileCode.encode("{\"a\":\"" + "a".repeat(50_000_000) + "\"}"),
                ProfileCode.encode(deep), ProfileCode.encode("{\"camera\":" + deep + "}"), ProfileCode.encode(""), ProfileCode.encode("null"),
                ProfileCode.encode("[]"), ProfileCode.encode("{"), ProfileCode.encode("{\"camera\":7}"))) {
            check(c.profiles.importCode(current, code) == null, "turned down: " + code.substring(0, Math.min(40, code.length())));
        }
        check(c.profiles.names(current).equals(List.of("Default")), "codes that were turned down leave nothing behind");

        for (String json : List.of("{\"menus\":{\"stickPointerSpeed\":NaN},\"camera\":{\"yawSpeed\":1e999}}",
                "{\"profile\":\"../../../x\"}", "{\"profile\":\"" + "\\u00a7k".repeat(3000) + "\"}", "{\"bindings\":[]}", "{\"bindings\":3}",
                "{\"trackpads\":{\"radial\":[]},\"haptics\":{\"groups\":{\"x\":null}}}")) {
            TactileConfig added = c.profiles.importCode(current, ProfileCode.encode(json));
            check(added != null && c.profiles.load(current, added.profile) != null, "made usable: " + json.substring(0, Math.min(60, json.length())));
            check(added.action(Control.A).equals(Action.JUMP.id()), "with its buttons working");
        }
        try (Stream<Path> all = Files.walk(c.dir)) {
            check(all.filter(Files::isRegularFile).allMatch(p -> p.getParent().endsWith("profiles")), "and every file stays in the profiles folder");
        }

        // From a game with other mods and a later Tactile.
        TactileConfig modded = c.profiles.importCode(current, "Try this: " + ProfileCode.encode(
                "{\"version\":4,\"profile\":\"Default\",\"bindings\":{\"A\":\"key:key.othermod.dash\",\"L4\":\"FLY\",\"L9\":\"JUMP\",\"B\":\"JUMP\"}}")
                .replaceAll("(.{40})", "$1\n"));
        check(modded.profile.startsWith("Default "), "a code never replaces a profile with its name");
        check(modded.action(Control.A).equals("key:key.othermod.dash"), "a key from a mod that isn't here is remembered");
        check(modded.action(Control.L4).equals(Action.NONE.id()) && modded.action(Control.B).equals(Action.JUMP.id()), "and an unknown action is left out");
        System.out.println("[tactile-gametest] ok: profile codes");
    }

    private static void touch(Path file, int secondsAhead) throws IOException {
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + secondsAhead * 1000L));
    }
}
