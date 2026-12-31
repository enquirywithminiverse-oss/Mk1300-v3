package com.miniverse.mk1300rgb;

/**
 * Minimal RGB-only packet builder for the documented MK1300 V2 HID protocol.
 * This intentionally exposes no firmware, bootloader, reset, macro or remapping commands.
 */
public final class RgbProtocol {
    private RgbProtocol() {}

    public static final int REPORT_SIZE = 64;
    public static final int DEVICE_COMMAND = 0x06;

    // The public reverse-engineered 60% layout uses these matrix indices.
    public static final int[] PHYSICAL_KEY_INDICES = {
        21,22,23,24,25,26,27,28,29,30,31,32,33,34,
        42,43,44,45,46,47,48,49,50,51,52,53,54,55,
        63,64,65,66,67,68,69,70,71,72,73,74,76,
        84,86,87,88,89,90,91,92,93,94,95,97,
        105,106,107,111,115,116,117,118
    };

    /**
     * Makes one 64-byte HID output report for a single physical key.
     * Layout index is the firmware matrix index, not the ordinal key number.
     */
    public static byte[] singleKeyColorReport(int keyIndex, int red, int green, int blue) {
        if (keyIndex < 0 || keyIndex > 118) {
            throw new IllegalArgumentException("Key index out of supported matrix range");
        }
        byte[] report = new byte[REPORT_SIZE];
        int offset = 3 * keyIndex;
        report[0] = (byte) DEVICE_COMMAND;
        report[1] = 20; // per-key RGB subcommand
        report[2] = 3;  // RGB triplet length
        report[3] = (byte) (offset & 0xFF);
        report[4] = (byte) ((offset >>> 8) & 0xFF);
        report[8] = (byte) clamp(red);
        report[9] = (byte) clamp(green);
        report[10] = (byte) clamp(blue);
        return report;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
