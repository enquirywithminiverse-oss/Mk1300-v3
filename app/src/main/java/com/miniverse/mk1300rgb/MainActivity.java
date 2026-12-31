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
import android.hardware.usb.UsbRequest;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    private UsbEndpoint interruptIn;
    private final Object usbIoLock = new Object();
    private final ExecutorService usbExecutor = Executors.newSingleThreadExecutor();
    private TextView status;
    private TextView chosenColorLabel;
    private EditText customHex;
    private int selectedColor = Color.rgb(0, 170, 255);
    private boolean receiverRegistered;
    private Spinner hardwareMode;
    private SeekBar hardwareSpeed;
    private SeekBar hardwareBrightness;
    private CheckBox hardwareRainbow;
    private EditText hardwareHex;
    private TextView hardwareSpeedValue;
    private TextView hardwareBrightnessValue;
    private final int[] hardwareModeValues = {0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,20};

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
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                setStatus("USB device attached. Tap Scan to verify the MK1300 V2 vendor interface.");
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
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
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
        note.setText("Advanced RGB controls • USB OTG required\nIncludes per-key lighting, hardware RGB effects and read-only diagnostics. Key remapping, macros, firmware flashing and factory reset are not enabled.");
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
        addAdvancedLightingControls(root);

        Button disconnect = button("Disconnect");
        disconnect.setOnClickListener(v -> {
            closeConnection();
            selectedDevice = null;
            setStatus("Disconnected.");
        });
        root.addView(disconnect);

        setContentView(scroll);
    }


    private void addAdvancedLightingControls(LinearLayout root) {
        root.addView(sectionTitle("4. Hardware lighting effects"));

        TextView help = new TextView(this);
        help.setText("Uses the community-documented MK1300 V2 RGB configuration flow. Reading and writing these settings requires a verified input-report endpoint.");
        help.setTextSize(12);
        help.setTextColor(Color.DKGRAY);
        root.addView(help);

        String[] modeLabels = {
            "0 • Light Off", "1 • Static", "2 • Breath", "3 • Swing",
            "4 • Spin", "5 • Stream", "6 • Bloom", "7 • UDWave",
            "8 • Cross", "9 • Rain", "10 • Meteor", "11 • Trigger Spread",
            "12 • Trigger Spread Reverse", "13 • Trigger Single",
            "14 • Sudoku", "15 • Tide", "16 • UserLight (revision 1)",
            "20 • UserLight (revision 2)"
        };
        hardwareMode = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, modeLabels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        hardwareMode.setAdapter(adapter);
        hardwareMode.setSelection(1);
        root.addView(hardwareMode);

        hardwareSpeedValue = new TextView(this);
        hardwareSpeedValue.setText("Effect speed: 2 / 4");
        hardwareSpeedValue.setTextSize(13);
        root.addView(hardwareSpeedValue);
        hardwareSpeed = new SeekBar(this);
        hardwareSpeed.setMax(4);
        hardwareSpeed.setProgress(2);
        hardwareSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                hardwareSpeedValue.setText("Effect speed: " + progress + " / 4");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(hardwareSpeed);

        hardwareBrightnessValue = new TextView(this);
        hardwareBrightnessValue.setText("Effect brightness: 4 / 4");
        hardwareBrightnessValue.setTextSize(13);
        root.addView(hardwareBrightnessValue);
        hardwareBrightness = new SeekBar(this);
        hardwareBrightness.setMax(4);
        hardwareBrightness.setProgress(4);
        hardwareBrightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                hardwareBrightnessValue.setText("Effect brightness: " + progress + " / 4");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(hardwareBrightness);

        hardwareRainbow = new CheckBox(this);
        hardwareRainbow.setText("Rainbow / multi-colour mode");
        hardwareRainbow.setChecked(true);
        root.addView(hardwareRainbow);

        hardwareHex = new EditText(this);
        hardwareHex.setSingleLine(true);
        hardwareHex.setHint("Single colour HEX, e.g. #FF2D78");
        hardwareHex.setText("#FF2D78");
        root.addView(hardwareHex);

        Button applyEffect = button("Apply hardware lighting effect");
        applyEffect.setOnClickListener(v -> applyHardwareEffect());
        root.addView(applyEffect);

        Button readInfo = button("Read keyboard + lighting diagnostics");
        readInfo.setOnClickListener(v -> readKeyboardDiagnostics());
        root.addView(readInfo);
    }

    private void readKeyboardDiagnostics() {
        if (!isConnected()) return;
        if (interruptIn == null) {
            setStatus("This USB interface has no verified input endpoint. Read-only diagnostics and hardware effect settings are unavailable on this connection.");
            return;
        }
        setStatus("Reading keyboard information and current lighting configuration…");
        usbExecutor.execute(() -> {
            byte[] deviceInfo = sendCommandAndRead(RgbProtocol.deviceDataCommand(5));
            byte[] lightInfo = sendCommandAndRead(RgbProtocol.deviceDataCommand(10));
            String message;
            if (deviceInfo == null || lightInfo == null) {
                message = "Read failed or timed out. No settings were changed. Check the USB connection and try again.";
            } else {
                message = "Keyboard config: " + previewBytes(deviceInfo)
                        + "\nLighting config: " + previewBytes(lightInfo)
                        + "\nRead-only check completed; no settings were changed.";
            }
            final String result = message;
            runOnUiThread(() -> setStatus(result));
        });
    }

    private void applyHardwareEffect() {
        if (!isConnected()) return;
        if (interruptIn == null) {
            setStatus("Hardware effect settings require a verified input-report endpoint. No command was sent.");
            return;
        }

        int position = hardwareMode.getSelectedItemPosition();
        final int mode = hardwareModeValues[Math.max(0, Math.min(position, hardwareModeValues.length - 1))];
        final int speed = hardwareSpeed.getProgress();
        final int brightness = hardwareBrightness.getProgress();
        final boolean multiColour = hardwareRainbow.isChecked();
        final int[] hsv = new int[3];
        if (!multiColour) {
            try {
                int color = Color.parseColor(hardwareHex.getText().toString().trim());
                float[] values = new float[3];
                Color.colorToHSV(color, values);
                hsv[0] = Math.round((values[0] / 360f) * 255f);
                hsv[1] = Math.round(values[1] * 255f);
                hsv[2] = Math.round(values[2] * 255f);
            } catch (IllegalArgumentException ex) {
                Toast.makeText(this, "Enter a valid HEX colour, such as #FF2D78.", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        setStatus("Reading existing RGB configuration before applying the selected hardware effect…");
        usbExecutor.execute(() -> {
            byte[] globalResponse = sendCommandAndRead(RgbProtocol.deviceDataCommand(10));
            byte[] templateResponse = sendCommandAndRead(RgbProtocol.hardwareTemplateReadReport(mode));
            String result;

            if (globalResponse == null || globalResponse.length < 16
                    || templateResponse == null || templateResponse.length < 16) {
                result = "Could not read both RGB configuration records. No settings were written.";
            } else {
                byte[] globalConfig = Arrays.copyOfRange(globalResponse, 5, 16);
                byte[] templateConfig = Arrays.copyOfRange(templateResponse, 5, 16);
                configureLightingRecord(globalConfig, mode, brightness, speed, multiColour, hsv);
                configureLightingRecord(templateConfig, mode, brightness, speed, multiColour, hsv);

                byte[] globalWriteResponse = sendCommandAndRead(RgbProtocol.writeHardwareConfigReport(globalConfig));
                byte[] templateWriteResponse = globalWriteResponse == null ? null
                        : sendCommandAndRead(RgbProtocol.writeHardwareConfigReport(templateConfig));

                if (globalWriteResponse != null && templateWriteResponse != null) {
                    result = "Hardware lighting configuration sent. Check the keyboard to confirm the selected effect is active.";
                } else {
                    result = "The keyboard did not acknowledge both configuration writes. Re-read diagnostics before retrying.";
                }
            }
            final String finalResult = result;
            runOnUiThread(() -> setStatus(finalResult));
        });
    }

    private void configureLightingRecord(byte[] config, int mode, int brightness, int speed,
                                         boolean multiColour, int[] hsv) {
        int[] brightnessValues = {30, 80, 140, 200, 236};
        config[2] = (byte) mode;
        config[3] = (byte) brightness;
        config[4] = (byte) speed;
        config[10] = (byte) brightnessValues[Math.max(0, Math.min(brightness, 4))];

        if (multiColour) {
            config[5] = 0;
            config[6] = 0;
            config[7] = 8;
            config[8] = (byte) 255;
            config[9] = (byte) 255;
        } else {
            config[5] = 1;
            config[6] = 1;
            config[7] = 0;
            config[8] = (byte) hsv[0];
            config[9] = (byte) hsv[1];
        }
    }

    private String previewBytes(byte[] data) {
        StringBuilder out = new StringBuilder();
        int count = Math.min(20, data.length);
        for (int i = 0; i < count; i++) {
            if (i > 0) out.append(' ');
            out.append(String.format(Locale.US, "%02X", data[i] & 0xFF));
        }
        return out.toString();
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
        UsbEndpoint in = null;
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
                    if (endpoint.getType() != UsbConstants.USB_ENDPOINT_XFER_INT
                            && endpoint.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        continue;
                    }
                    if (endpoint.getDirection() == UsbConstants.USB_DIR_OUT) {
                        if (out == null || endpoint.getType() == UsbConstants.USB_ENDPOINT_XFER_INT) out = endpoint;
                    } else if (endpoint.getDirection() == UsbConstants.USB_DIR_IN) {
                        if (in == null || endpoint.getType() == UsbConstants.USB_ENDPOINT_XFER_INT) in = endpoint;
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
        interruptIn = in;
        String outKind = out == null ? "control SET_REPORT fallback" :
                (out.getType() == UsbConstants.USB_ENDPOINT_XFER_INT ? "interrupt OUT" : "bulk OUT");
        setStatus(String.format(Locale.US,
                "Connected: %s  VID:%04X PID:%04X\nVerified vendor HID interface %d. Output: %s. Input reports: %s.",
                safeName(device), device.getVendorId(), device.getProductId(), match.getId(),
                outKind, in == null ? "not available" : "available"));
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
        final int color = selectedColor;
        final byte[] report = RgbProtocol.singleKeyColorReport(keyIndex,
                Color.red(color), Color.green(color), Color.blue(color));
        keyButton.setEnabled(false);
        usbExecutor.execute(() -> {
            boolean ok = sendRgbReport(report) >= 0;
            runOnUiThread(() -> {
                keyButton.setEnabled(true);
                if (ok) {
                    keyButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
                    keyButton.setTextColor((Color.red(color) + Color.green(color) + Color.blue(color)) > 500 ? Color.BLACK : Color.WHITE);
                    setStatus("RGB report sent for key matrix index " + keyIndex + ". Confirm the physical LED.");
                } else {
                    setStatus("USB write failed for key index " + keyIndex + ". Try reconnecting.");
                }
            });
        });
    }

    private void applyToAllKeys() {
        if (!isConnected()) return;
        final int color = selectedColor;
        final byte[] matrix = RgbProtocol.solidColorMatrix(
                Color.red(color), Color.green(color), Color.blue(color));
        final List<byte[]> reports = RgbProtocol.bulkMatrixColorReports(matrix);
        setStatus("Sending the 61-key colour map in documented 56-byte RGB chunks…");
        usbExecutor.execute(() -> {
            int sent = 0;
            for (byte[] report : reports) {
                if (sendRgbReport(report) < 0) break;
                sent++;
            }
            final int reportsSent = sent;
            runOnUiThread(() -> {
                if (reportsSent == reports.size()) {
                    setStatus("All " + RgbProtocol.PHYSICAL_KEY_INDICES.length
                            + " key positions were sent in " + reportsSent
                            + " report chunks. Check the keyboard to confirm the LEDs changed.");
                } else {
                    setStatus("USB write stopped after " + reportsSent + " of "
                            + reports.size() + " report chunks. Reconnect and retry.");
                }
            });
        });
    }

    private boolean isConnected() {
        if (connection == null || selectedDevice == null || rgbInterface == null) {
            Toast.makeText(this, "Scan and connect the keyboard first.", Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    private static final class UsbTransferResult {
        final boolean outputSucceeded;
        final byte[] response;
        UsbTransferResult(boolean outputSucceeded, byte[] response) {
            this.outputSucceeded = outputSucceeded;
            this.response = response;
        }
    }

    /** Sends a fixed HID report; Android requires UsbRequest for interrupt endpoints. */
    private int sendRgbReport(byte[] report) {
        UsbTransferResult result = transferReport(report, false);
        return result.outputSucceeded ? report.length : -1;
    }

    /** Sends a documented device-data command and waits for its input report. */
    private byte[] sendCommandAndRead(byte[] report) {
        UsbTransferResult result = transferReport(report, true);
        return result.outputSucceeded ? result.response : null;
    }

    private UsbTransferResult transferReport(byte[] report, boolean expectResponse) {
        synchronized (usbIoLock) {
            if (report == null || report.length != RgbProtocol.REPORT_SIZE
                    || (report[0] & 0xFF) != RgbProtocol.DEVICE_COMMAND
                    || connection == null || rgbInterface == null) {
                return new UsbTransferResult(false, null);
            }
            if (expectResponse && interruptIn == null) {
                return new UsbTransferResult(false, null);
            }

            UsbRequest readRequest = null;
            UsbRequest writeRequest = null;
            ByteBuffer readBuffer = null;
            boolean readCompleted = !expectResponse;
            boolean writeCompleted = false;
            byte[] response = null;

            try {
                if (expectResponse) {
                    readRequest = new UsbRequest();
                    readBuffer = ByteBuffer.allocateDirect(Math.max(64, interruptIn.getMaxPacketSize()));
                    if (!readRequest.initialize(connection, interruptIn)
                            || !readRequest.queue(readBuffer, readBuffer.capacity())) {
                        return new UsbTransferResult(false, null);
                    }
                }

                if (interruptOut != null
                        && interruptOut.getType() == UsbConstants.USB_ENDPOINT_XFER_INT) {
                    writeRequest = new UsbRequest();
                    ByteBuffer writeBuffer = ByteBuffer.allocateDirect(report.length);
                    writeBuffer.put(report);
                    writeBuffer.flip();
                    if (!writeRequest.initialize(connection, interruptOut)
                            || !writeRequest.queue(writeBuffer, report.length)) {
                        return new UsbTransferResult(false, null);
                    }
                } else if (interruptOut != null
                        && interruptOut.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    int written = connection.bulkTransfer(interruptOut, report, report.length, 1500);
                    writeCompleted = written == report.length;
                } else {
                    int written = connection.controlTransfer(
                            0x21, 0x09, 0x0200, rgbInterface.getId(),
                            report, report.length, 1500);
                    writeCompleted = written == report.length;
                }

                long deadline = System.currentTimeMillis() + 2000;
                while (!writeCompleted || (expectResponse && !readCompleted)) {
                    long remaining = deadline - System.currentTimeMillis();
                    if (remaining <= 0) break;
                    UsbRequest completed = connection.requestWait(remaining);
                    if (completed == null) break;
                    if (completed == writeRequest) {
                        writeCompleted = true;
                    } else if (completed == readRequest) {
                        int count = readBuffer.position();
                        if (count > 0) {
                            ByteBuffer copy = readBuffer.duplicate();
                            copy.flip();
                            response = new byte[count];
                            copy.get(response);
                        }
                        readCompleted = true;
                    }
                }
                boolean ok = writeCompleted && (!expectResponse
                        || (readCompleted && response != null && response.length > 0));
                return new UsbTransferResult(ok, response);
            } catch (Exception ex) {
                return new UsbTransferResult(false, null);
            } finally {
                if (readRequest != null) {
                    if (!readCompleted) {
                        try { readRequest.cancel(); } catch (Exception ignored) {}
                    }
                    try { readRequest.close(); } catch (Exception ignored) {}
                }
                if (writeRequest != null) {
                    if (!writeCompleted) {
                        try { writeRequest.cancel(); } catch (Exception ignored) {}
                    }
                    try { writeRequest.close(); } catch (Exception ignored) {}
                }
            }
        }
    }

    private void closeConnection() {
        synchronized (usbIoLock) {
            if (connection != null) {
                try { if (rgbInterface != null) connection.releaseInterface(rgbInterface); } catch (Exception ignored) {}
                try { connection.close(); } catch (Exception ignored) {}
            }
            connection = null;
            rgbInterface = null;
            interruptOut = null;
            interruptIn = null;
        }
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }

    @Override protected void onDestroy() {
        usbExecutor.shutdownNow();
        closeConnection();
        if (receiverRegistered) {
            try { unregisterReceiver(usbReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        super.onDestroy();
    }
}
