package com.miniverse.mk1300rgb;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String ACTION_USB_PERMISSION = "com.miniverse.mk1300rgb.USB_PERMISSION";
    private static final int TARGET_VID = 0x36AE;
    private static final int HID_USAGE_PAGE = 0xFF00;
    private static final int HID_USAGE = 0x02;

    private UsbManager usbManager;
    private UsbDevice selectedDevice;
    private UsbDeviceConnection connection;
    private UsbInterface rgbInterface;
    private UsbEndpoint interruptOut;
    private TextView status;
    private TextView chosenColorLabel;
    private EditText customHex;
    private int selectedColor = Color.rgb(0, 170, 255);
    private boolean receiverRegistered;

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (ACTION_USB_PERMISSION.equals(action)) {
                UsbDevice device = getUsbDeviceExtra(intent);
                boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                if (granted && device != null) {
                    selectedDevice = device;
                    connectGrantedDevice(device);
                } else {
                    setStatus("USB permission was not granted. No commands were sent.");
                }
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                UsbDevice device = getUsbDeviceExtra(intent);
                if (device != null && selectedDevice != null && device.getDeviceId() == selectedDevice.getDeviceId()) {
                    closeConnection();
                    selectedDevice = null;
                    setStatus("Keyboard disconnected.");
                }
            }
        }
    };

    private UsbDevice getUsbDeviceExtra(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class);
        }
        //noinspection deprecation
        return intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);
        buildUi();
        registerUsbReceiver();
        setStatus("Connect the keyboard using a data-capable USB-OTG adapter, then tap Scan.");
    }

    private void registerUsbReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_USB_PERMISSION);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(usbReceiver, filter);
        }
        receiverRegistered = true;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("MK1300 V2 RGB Controller");
        title.setTextSize(23);
        title.setTextColor(Color.BLACK);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("RGB-only prototype • USB OTG required\nThis build does not change keys, record macros, flash firmware or factory-reset the keyboard.");
        note.setTextSize(13);
        note.setTextColor(Color.DKGRAY);
        note.setPadding(0, dp(8), 0, dp(12));
        root.addView(note);

        Button scan = button("1. Scan for MK1300 V2");
        scan.setOnClickListener(v -> scanUsbDevices());
        root.addView(scan);

        status = new TextView(this);
        status.setTextSize(13);
        status.setTextColor(Color.rgb(30, 80, 110));
        status.setPadding(0, dp(10), 0, dp(14));
        root.addView(status);

        TextView paletteTitle = sectionTitle("2. Choose a colour");
        root.addView(paletteTitle);
        LinearLayout palette1 = new LinearLayout(this);
        palette1.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(palette1);
        addColorButton(palette1, "Red", 0xFFFF3030);
        addColorButton(palette1, "Green", 0xFF22CC66);
        addColorButton(palette1, "Blue", 0xFF168BFF);
        addColorButton(palette1, "Purple", 0xFFAA55FF);

        LinearLayout palette2 = new LinearLayout(this);
        palette2.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(palette2);
        addColorButton(palette2, "Cyan", 0xFF00D8D8);
        addColorButton(palette2, "White", 0xFFFFFFFF);
        addColorButton(palette2, "Amber", 0xFFFFA51F);
        addColorButton(palette2, "Pink", 0xFFFF5FA2);

        chosenColorLabel = new TextView(this);
        chosenColorLabel.setTextSize(14);
        chosenColorLabel.setPadding(0, dp(8), 0, dp(6));
        root.addView(chosenColorLabel);
        updateColorLabel();

        LinearLayout customRow = new LinearLayout(this);
        customRow.setOrientation(LinearLayout.HORIZONTAL);
        customHex = new EditText(this);
        customHex.setSingleLine(true);
        customHex.setHint("Custom hex, e.g. #12A4FF");
        customRow.addView(customHex, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button setHex = button("Use");
        setHex.setOnClickListener(v -> useCustomColor());
        customRow.addView(setHex, new LinearLayout.LayoutParams(dp(76), dp(48)));
        root.addView(customRow);

        TextView keyboardTitle = sectionTitle("3. Tap a key to colour it");
        root.addView(keyboardTitle);
        addKeyboardRows(root);

        Button all = button("Apply selected colour to all keys");
        all.setOnClickListener(v -> applyToAllKeys());
        root.addView(all);

        Button disconnect = button("Disconnect");
        disconnect.setOnClickListener(v -> {
            closeConnection();
            selectedDevice = null;
            setStatus("Disconnected.");
        });
        root.addView(disconnect);

        setContentView(scroll);
    }

    private void addKeyboardRows(LinearLayout root) {
        String[][] names = {
            {"Esc","1","2","3","4","5","6","7","8","9","0","-","=","⌫"},
            {"Tab","Q","W","E","R","T","Y","U","I","O","P","[","]","\\"},
            {"Caps","A","S","D","F","G","H","J","K","L",";","'","Enter"},
            {"Shift","Z","X","C","V","B","N","M",",",".","/","Shift"},
            {"Ctrl","Win","Alt","Space","Alt","Menu","Ctrl","Fn"}
        };
        int[][] indices = {
            {21,22,23,24,25,26,27,28,29,30,31,32,33,34},
            {42,43,44,45,46,47,48,49,50,51,52,53,54,55},
            {63,64,65,66,67,68,69,70,71,72,73,74,76},
            {84,86,87,88,89,90,91,92,93,94,95,97},
            {105,106,107,111,115,116,117,118}
        };
        float[][] widths = {
            {1,1,1,1,1,1,1,1,1,1,1,1,1,2},
            {1.5f,1,1,1,1,1,1,1,1,1,1,1,1,1.5f},
            {1.75f,1,1,1,1,1,1,1,1,1,1,1,2.25f},
            {2.25f,1,1,1,1,1,1,1,1,1,1,2.75f},
            {1.25f,1.25f,1.25f,6.25f,1.25f,1,1.25f,1.5f}
        };

        for (int r = 0; r < names.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(48));
            rowLp.topMargin = dp(3);
            root.addView(row, rowLp);
            for (int c = 0; c < names[r].length; c++) {
                final int keyIndex = indices[r][c];
                Button key = new Button(this);
                key.setText(names[r][c]);
                key.setTextSize(9);
                key.setMinWidth(0);
                key.setMinimumWidth(0);
                key.setPadding(0, 0, 0, 0);
                key.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(224, 228, 234)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(43), widths[r][c]);
                lp.setMargins(dp(1), 0, dp(1), 0);
                row.addView(key, lp);
                key.setOnClickListener(v -> applyToOneKey(keyIndex, key));
            }
        }
    }

    private void addColorButton(LinearLayout row, String label, int color) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(11);
        b.setPadding(0, 0, 0, 0);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        b.setTextColor((Color.red(color) + Color.green(color) + Color.blue(color)) > 500 ? Color.BLACK : Color.WHITE);
        row.addView(b, new LinearLayout.LayoutParams(0, dp(46), 1));
        b.setOnClickListener(v -> {
            selectedColor = color;
            updateColorLabel();
        });
    }

    private TextView sectionTitle(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setTypeface(null, 1);
        t.setTextColor(Color.BLACK);
        t.setPadding(0, dp(16), 0, dp(6));
        return t;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private void updateColorLabel() {
        if (chosenColorLabel != null) {
            chosenColorLabel.setText(String.format(Locale.US, "Selected: #%06X", selectedColor & 0xFFFFFF));
        }
    }

    private void useCustomColor() {
        String value = customHex.getText().toString().trim();
        if (!value.startsWith("#")) value = "#" + value;
        try {
            selectedColor = Color.parseColor(value);
            updateColorLabel();
        } catch (IllegalArgumentException e) {
            Toast.makeText(this, "Enter a valid colour such as #12A4FF", Toast.LENGTH_SHORT).show();
        }
    }

    private void scanUsbDevices() {
        if (usbManager == null) {
            setStatus("USB host service is not available on this phone.");
            return;
        }
        List<UsbDevice> candidates = new ArrayList<>();
        for (UsbDevice d : usbManager.getDeviceList().values()) {
            if (d.getVendorId() == TARGET_VID) candidates.add(d);
        }
        if (candidates.isEmpty()) {
            setStatus("No device with the expected VID 0x36AE found. Check OTG, cable and keyboard power. No command was sent.");
            return;
        }
        String[] labels = new String[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            UsbDevice d = candidates.get(i);
            labels[i] = String.format(Locale.US, "%s  VID:%04X  PID:%04X  interfaces:%d",
                    safeName(d), d.getVendorId(), d.getProductId(), d.getInterfaceCount());
        }
        new AlertDialog.Builder(this)
                .setTitle("Select detected keyboard")
                .setItems(labels, (dialog, which) -> requestDevicePermission(candidates.get(which)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String safeName(UsbDevice d) {
        String name = d.getProductName();
        return (name == null || name.trim().isEmpty()) ? "USB device" : name;
    }

    private void requestDevicePermission(UsbDevice device) {
        selectedDevice = device;
        if (usbManager.hasPermission(device)) {
            connectGrantedDevice(device);
            return;
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(this, 0, new Intent(ACTION_USB_PERMISSION).setPackage(getPackageName()), flags);
        usbManager.requestPermission(device, pi);
        setStatus("Waiting for Android USB permission…");
    }

    private void connectGrantedDevice(UsbDevice device) {
        closeConnection();
        UsbDeviceConnection candidate = usbManager.openDevice(device);
        if (candidate == null) {
            setStatus("Android could not open this USB device. Reconnect the OTG adapter and try again.");
            return;
        }

        UsbInterface match = null;
        UsbEndpoint out = null;
        StringBuilder details = new StringBuilder();
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            UsbInterface intf = device.getInterface(i);
            details.append("\nInterface ").append(intf.getId())
                    .append(" class=").append(intf.getInterfaceClass())
                    .append(" endpoints=").append(intf.getEndpointCount());
            if (intf.getInterfaceClass() != UsbConstants.USB_CLASS_HID) continue;
            if (!candidate.claimInterface(intf, true)) continue;
            byte[] descriptor = new byte[512];
            int got = candidate.controlTransfer(
                    0x81, // device-to-host | standard request | interface recipient
                    0x06, (0x22 << 8), intf.getId(), descriptor, descriptor.length, 1000);
            boolean usageMatches = got > 0 && hasVendorUsage(descriptor, got, HID_USAGE_PAGE, HID_USAGE);
            details.append(" reportDescriptor=").append(got).append(" vendorUsage=").append(usageMatches);
            if (usageMatches) {
                match = intf;
                for (int e = 0; e < intf.getEndpointCount(); e++) {
                    UsbEndpoint endpoint = intf.getEndpoint(e);
                    if (endpoint.getDirection() == UsbConstants.USB_DIR_OUT
                            && endpoint.getType() == UsbConstants.USB_ENDPOINT_XFER_INT) {
                        out = endpoint;
                        break;
                    }
                }
                break;
            }
            candidate.releaseInterface(intf);
        }

        if (match == null) {
            candidate.close();
            setStatus("Device VID/PID found, but the app could not verify its vendor HID collection (usage page FF00 / usage 02). No RGB data was sent." + details);
            return;
        }

        connection = candidate;
        rgbInterface = match;
        interruptOut = out;
        setStatus(String.format(Locale.US,
                "Connected: %s  VID:%04X PID:%04X\nVerified vendor HID interface %d. RGB controls are enabled.",
                safeName(device), device.getVendorId(), device.getProductId(), match.getId()));
    }

    private boolean hasVendorUsage(byte[] bytes, int length, int usagePage, int usage) {
        // HID descriptors are item streams; Usage Page and Usage need not be adjacent.
        // Parse short and long items and recognise both 1/2-byte Usage and 4-byte
        // extended Usage (which embeds its own Usage Page in the upper 16 bits).
        int currentPage = -1;
        int pendingUsage = -1;
        int limit = Math.min(length, bytes.length);

        for (int i = 0; i < limit;) {
            int prefix = bytes[i++] & 0xFF;

            if (prefix == 0xFE) { // Long item: size, tag, payload
                if (i + 2 > limit) return false;
                int dataSize = bytes[i++] & 0xFF;
                i++; // long-item tag
                if (i + dataSize > limit) return false;
                i += dataSize;
                continue;
            }

            int sizeCode = prefix & 0x03;
            int dataSize = sizeCode == 3 ? 4 : sizeCode;
            int itemType = (prefix >>> 2) & 0x03;
            int itemTag = (prefix >>> 4) & 0x0F;
            if (i + dataSize > limit) return false;

            long value = 0;
            for (int b = 0; b < dataSize; b++) {
                value |= ((long) bytes[i + b] & 0xFFL) << (8 * b);
            }
            i += dataSize;

            if (itemType == 1 && itemTag == 0) { // Global: Usage Page
                currentPage = (int) value;
            } else if (itemType == 2 && itemTag == 0) { // Local: Usage
                if (dataSize == 4) {
                    int extendedPage = (int) ((value >>> 16) & 0xFFFF);
                    int extendedUsage = (int) (value & 0xFFFF);
                    if (extendedPage == usagePage && extendedUsage == usage) return true;
                } else if (currentPage == usagePage && (int) value == usage) {
                    pendingUsage = (int) value;
                }
            } else if (itemType == 0) { // Main item consumes local state
                if (itemTag == 10 && currentPage == usagePage && pendingUsage == usage) {
                    return true; // Collection belongs to the requested vendor usage
                }
                pendingUsage = -1;
            }
        }
        return false;
    }

    private void applyToOneKey(int keyIndex, Button keyButton) {
        if (!isConnected()) return;
        int result = sendRgbReport(RgbProtocol.singleKeyColorReport(keyIndex,
                Color.red(selectedColor), Color.green(selectedColor), Color.blue(selectedColor)));
        if (result >= 0) {
            keyButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(selectedColor));
            keyButton.setTextColor((Color.red(selectedColor) + Color.green(selectedColor) + Color.blue(selectedColor)) > 500 ? Color.BLACK : Color.WHITE);
            setStatus("Applied selected colour to key index " + keyIndex + ".");
        } else {
            setStatus("USB write failed for key index " + keyIndex + ". Try reconnecting.");
        }
    }

    private void applyToAllKeys() {
        if (!isConnected()) return;
        int sent = 0;
        for (int keyIndex : RgbProtocol.PHYSICAL_KEY_INDICES) {
            int result = sendRgbReport(RgbProtocol.singleKeyColorReport(keyIndex,
                    Color.red(selectedColor), Color.green(selectedColor), Color.blue(selectedColor)));
            if (result < 0) {
                setStatus("Stopped after " + sent + " keys: USB write failed. Reconnect and retry.");
                return;
            }
            sent++;
            try { Thread.sleep(4); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                setStatus("Colour update interrupted.");
                return;
            }
        }
        setStatus("Colour sent to " + sent + " physical keys. Check the keyboard to confirm it accepted the update.");
    }

    private boolean isConnected() {
        if (connection == null || selectedDevice == null || rgbInterface == null) {
            Toast.makeText(this, "Scan and connect the keyboard first.", Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    /** Sends only the fixed RGB output-report format. No arbitrary command input exists in the UI. */
    private int sendRgbReport(byte[] report) {
        if (report == null || report.length != RgbProtocol.REPORT_SIZE || (report[0] & 0xFF) != RgbProtocol.DEVICE_COMMAND) return -1;
        if (connection == null || rgbInterface == null) return -1;

        if (interruptOut != null) {
            int wrote = connection.bulkTransfer(interruptOut, report, report.length, 1000);
            if (wrote == report.length) return wrote;
        }

        // HID SET_REPORT(Output, report ID 0), the control-transfer fallback for HID devices.
        return connection.controlTransfer(
                0x21, // Host-to-device | Class | Interface
                0x09, // SET_REPORT
                0x0200, // Output report, report ID 0
                rgbInterface.getId(), report, report.length, 1000);
    }

    private void closeConnection() {
        if (connection != null) {
            try { if (rgbInterface != null) connection.releaseInterface(rgbInterface); } catch (Exception ignored) {}
            try { connection.close(); } catch (Exception ignored) {}
        }
        connection = null;
        rgbInterface = null;
        interruptOut = null;
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }

    @Override protected void onDestroy() {
        closeConnection();
        if (receiverRegistered) {
            try { unregisterReceiver(usbReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        super.onDestroy();
    }
}
