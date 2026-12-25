package io.github.aplite36.tactile.core.config;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * A profile as one line of text to paste into chat or a message: {@code TACTILE1:} then the
 * profile's JSON, compressed and base64url-encoded. Spaces and line breaks added by chat apps
 * are ignored when reading it back.
 */
public final class ProfileCode {
    /** Longest profile name, in characters. */
    public static final int MAX_NAME = 40;
    public static final String PREFIX = "TACTILE1:";
    /** A pasted code that unpacks to more than this is refused. */
    static final int MAX_JSON = 64 * 1024;

    private ProfileCode() {
    }

    public static String encode(String json) {
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
        d.setInput(json.getBytes(StandardCharsets.UTF_8));
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    /** The JSON inside a code, or null if the text isn't a Tactile profile code. */
    public static String decode(String text) {
        if (text == null) return null;
        String s = text.replaceAll("\\s+", "");
        int at = s.indexOf(PREFIX);
        if (at < 0) return null;
        try {
            // Words after the code have lost their spaces, so they run straight on from it. Up to the
            // first character a code can't have, they read as extra bytes, which the inflater ignores.
            String code = s.substring(at + PREFIX.length()).replaceFirst("[^A-Za-z0-9_-].*", "");
            if (code.length() % 4 == 1) code = code.substring(0, code.length() - 1);
            byte[] packed = Base64.getUrlDecoder().decode(code);
            Inflater inf = new Inflater();
            inf.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, n);
                if (out.size() > MAX_JSON) {
                    inf.end();
                    return null;
                }
            }
            boolean complete = inf.finished();
            inf.end();
            return complete ? out.toString(StandardCharsets.UTF_8) : null;
        } catch (IllegalArgumentException | DataFormatException e) {
            return null;
        }
    }

    /** A profile name that can be saved and shown: no line breaks, formatting codes or half emoji, 40 characters at most. */
    public static String cleanName(String name) {
        return cut(name.replaceAll("[\\p{Cc}\\p{Cs}\u00a7\\x{202A}-\\x{202E}\\x{2066}-\\x{2069}]", ""), MAX_NAME).strip();
    }

    /** The first {@code max} characters, or one fewer where that would split an emoji. */
    public static String cut(String s, int max) {
        if (s.length() <= max) return s;
        return s.substring(0, Character.isHighSurrogate(s.charAt(max - 1)) ? max - 1 : max);
    }

    /** Turns a profile name into a safe file name: letters, digits, spaces, dashes and underscores only. */
    public static String fileName(String name) {
        String clean = name.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        if (clean.isEmpty()) clean = "Profile";
        return cut(clean, MAX_NAME).trim();
    }
}
