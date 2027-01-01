package com.soundmimic.storage;

import java.util.regex.Pattern;

/** One dubbed sound file, e.g. {@code block:minecraft:sounds/step/grass1.ogg}. */
public final class SoundKey {
    private static final Pattern VALID = Pattern.compile("(block|entity|item):[a-z0-9_.-]+:sounds/[a-z0-9_./-]+\\.ogg");

    private SoundKey() {}

    public static boolean isValid(String key) {
        return key != null && key.length() <= 200 && VALID.matcher(key).matches();
    }

    public static boolean isBlock(String key) {
        return key.startsWith("block:");
    }

    /** The resource path of the replaced file, as {@code namespace:path}. */
    public static String file(String key) {
        return key.substring(key.indexOf(':') + 1);
    }

    /** Reversible, filesystem-safe name: ':' becomes '+', '/' becomes '~'. */
    public static String toFileName(String key) {
        return key.replace(':', '+').replace('/', '~');
    }

    public static String fromFileName(String name) {
        return name.replace('+', ':').replace('~', '/');
    }
}
