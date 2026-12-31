package com.miniverse.mk1300rgb;

import java.util.ArrayList;
import java.util.List;

/**
 * Conservative MK1300 V2 RGB protocol builder.
 *
 * Packet framing and offsets are based on the public community
 * reverse-engineered HID driver by Yash (@kickTROLL), Apache-2.0:
 * https://github.com/kicktroll/mk1300v2_RGB
 *
 * Only RGB lighting and read-only information commands are exposed here.
 * Firmware, reset, macro and key-remapping commands are intentionally absent.
 */
public final class RgbProtocol {
    private RgbProtocol() {}

    public static final int REPORT_SIZE = 64;
    public static final int DEVICE_COMMAND = 0x06;
    public static final int MATRIX_KEY_COUNT = 119;
    public static final int MATRIX_CHUNK_BYTES = 56;

    public static final int[] PHYSICAL_KEY_INDICES = {
        21,22,23,24,25,26,27,28,29,30,31,32,33,34,
        42,43,44,45,46,47,48,49,50,51,52,53,54,55,
        63,64,65,66,67,68,69,70,71,72,73,74,76,
        84,86,87,88,89,90,91,92,93,94,95,97,
        105,106,107,111,115,116,117,118
    };

    /** Single-key RGB command (device command 6, subcommand 20). */
    public static byte[] singleKeyColorReport(int keyIndex, int red, int green, int blue) {
        if (!isPhysicalKeyIndex(keyIndex)) {
            throw new IllegalArgumentException("Key index is not a physical MK1300 V2 key");
        }
        byte[] report = new byte[REPORT_SIZE];
        report[0] = (byte) DEVICE_COMMAND;
        report[1] = 20;
        report[2] = 3;
        int offset = 3 * keyIndex;
        report[3] = (byte) (offset & 0xFF);
        report[4] = (byte) ((offset >>> 8) & 0xFF);
        report[8] = (byte) clamp(red);
        report[9] = (byte) clamp(green);
        report[10] = (byte) clamp(blue);
        return report;
    }

    /** Builds a firmware matrix and leaves unused matrix slots black. */
    public static byte[] solidColorMatrix(int red, int green, int blue) {
        byte[] matrix = new byte[MATRIX_KEY_COUNT * 3];
        byte r = (byte) clamp(red);
        byte g = (byte) clamp(green);
        byte b = (byte) clamp(blue);
        for (int keyIndex : PHYSICAL_KEY_INDICES) {
            int offset = keyIndex * 3;
            matrix[offset] = r;
            matrix[offset + 1] = g;
            matrix[offset + 2] = b;
        }
        return matrix;
    }

    /** Builds command-18 bulk matrix reports, split into documented 56-byte chunks. */
    public static List<byte[]> bulkMatrixColorReports(byte[] matrix) {
        if (matrix == null || matrix.length == 0 || matrix.length % 3 != 0
                || matrix.length > MATRIX_KEY_COUNT * 3) {
            throw new IllegalArgumentException("Invalid RGB matrix length");
        }
        List<byte[]> reports = new ArrayList<>();
        int offset = 0;
        while (offset < matrix.length) {
            int chunkLength = Math.min(MATRIX_CHUNK_BYTES, matrix.length - offset);
            byte[] report = new byte[REPORT_SIZE];
            report[0] = (byte) DEVICE_COMMAND;
            report[1] = 18;
            report[2] = (byte) (chunkLength + 3);
            report[3] = (byte) (offset & 0xFF);
            report[4] = (byte) ((offset >>> 8) & 0xFF);
            System.arraycopy(matrix, offset, report, 8, chunkLength);
            reports.add(report);
            offset += chunkLength;
        }
        return reports;
    }

    /** Generic frame for documented device-data subcommands. */
    public static byte[] deviceDataCommand(int... payload) {
        if (payload == null || payload.length > REPORT_SIZE - 1) {
            throw new IllegalArgumentException("Device-data payload is too large");
        }
        byte[] report = new byte[REPORT_SIZE];
        report[0] = (byte) DEVICE_COMMAND;
        for (int i = 0; i < payload.length; i++) report[i + 1] = (byte) (payload[i] & 0xFF);
        return report;
    }

    /** Read the hardware animation template for a given documented effect mode. */
    public static byte[] hardwareTemplateReadReport(int mode) {
        if (mode < 0 || mode > 20) throw new IllegalArgumentException("Unsupported RGB mode");
        return deviceDataCommand(22, 0, 0, 0, 1, 0, mode);
    }

    /** Write one 11-byte lighting configuration record using documented subcommand 11. */
    public static byte[] writeHardwareConfigReport(byte[] config) {
        if (config == null || config.length != 11) {
            throw new IllegalArgumentException("Lighting configuration must contain 11 bytes");
        }
        int[] payload = new int[4 + config.length];
        payload[0] = 11;
        payload[1] = config.length;
        payload[2] = 0;
        payload[3] = 0;
        for (int i = 0; i < config.length; i++) payload[4 + i] = config[i] & 0xFF;
        return deviceDataCommand(payload);
    }

    private static boolean isPhysicalKeyIndex(int index) {
        for (int physical : PHYSICAL_KEY_INDICES) if (physical == index) return true;
        return false;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
