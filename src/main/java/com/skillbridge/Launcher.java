package com.skillbridge;

/**
 * Non-Application launcher wrapper for environments invoking main() without explicit module flags.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        SkillBridgeApp.main(args);
    }
}
