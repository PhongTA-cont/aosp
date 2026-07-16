package com.navis.candemo;

import android.app.Activity;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import navis.can.ICan;

public class MainActivity extends Activity {
    private static final String TAG = "NavisCanDemo";
    private static final String SERVICE_NAME = "navis.can.ICan/default";
    private static final String CAN_INTERFACE = "can0";
    private static final int DEFAULT_CAN_BITRATE = 500000;
    private static final int MAX_CLASSIC_CAN_BYTES = 8;
    private static final int STANDARD_CAN_ID_MAX = 0x7FF;
    private static final int EXTENDED_CAN_ID_MAX = 0x1FFFFFFF;

    private final ExecutorService binderExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService receiveExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean receiving = new AtomicBoolean(false);

    private TextView serviceStatusText;
    private TextView bitrateStatusText;
    private TextView canStatusText;
    private TextView logTextView;
    private ScrollView logScrollView;
    private EditText canIdEditText;
    private EditText dataEditText;
    private RadioButton extendedRadio;
    private Spinner bitrateSpinner;
    private Button startReceiveButton;
    private Button stopReceiveButton;

    private volatile ICan canService;
    private volatile boolean canOpened;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        serviceStatusText = findViewById(R.id.serviceStatusText);
        bitrateStatusText = findViewById(R.id.bitrateStatusText);
        canStatusText = findViewById(R.id.canStatusText);
        logTextView = findViewById(R.id.logTextView);
        logScrollView = findViewById(R.id.logScrollView);
        canIdEditText = findViewById(R.id.canIdEditText);
        dataEditText = findViewById(R.id.dataEditText);
        extendedRadio = findViewById(R.id.extendedRadio);
        bitrateSpinner = findViewById(R.id.bitrateSpinner);
        startReceiveButton = findViewById(R.id.startReceiveButton);
        stopReceiveButton = findViewById(R.id.stopReceiveButton);

        selectDefaultBitrate();
        updateBitrateStatus();

        findViewById(R.id.connectButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                connectService();
            }
        });
        findViewById(R.id.openButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openCan();
            }
        });
        findViewById(R.id.applyBitrateButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                applyBitrate();
            }
        });
        findViewById(R.id.sendButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendFrame();
            }
        });
        findViewById(R.id.startReceiveButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startReceive();
            }
        });
        findViewById(R.id.stopReceiveButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                stopReceive();
            }
        });
        findViewById(R.id.clearLogButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                logTextView.setText("");
            }
        });
        findViewById(R.id.closeButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                closeCan("CAN closed");
            }
        });

        updateReceiveButtons();
        appendLog("SERVICE ready to connect: " + SERVICE_NAME);
    }

    private void connectService() {
        appendLog("SERVICE connecting: " + SERVICE_NAME);
        binderExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    IBinder binder = NativeServiceManager.waitForService(SERVICE_NAME);
                    if (binder == null) {
                        postServiceError("SERVICE binder is null");
                        return;
                    }

                    ICan service = ICan.Stub.asInterface(binder);
                    if (service == null) {
                        postServiceError("SERVICE interface is null");
                        return;
                    }

                    canService = service;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            serviceStatusText.setText(R.string.service_connected);
                        }
                    });
                    appendLog("SERVICE connected");
                } catch (RuntimeException | UnsatisfiedLinkError e) {
                    postServiceError("SERVICE connect failed: " + e.getMessage());
                }
            }
        });
    }

    private void openCan() {
        final ICan service = canService;
        if (service == null) {
            showInputError("Connect service first");
            appendLog("ERROR connect service before opening CAN");
            return;
        }
        if (receiving.get()) {
            showInputError("Stop receive before changing bitrate");
            appendLog("ERROR stop receive before opening CAN with a new bitrate");
            return;
        }

        final int bitrate;
        try {
            bitrate = getSelectedBitrate();
        } catch (IllegalArgumentException e) {
            showInputError(e.getMessage());
            appendLog("ERROR " + e.getMessage());
            return;
        }

        updateBitrateStatus(bitrate);
        appendLog("CAN opening: " + CAN_INTERFACE + " @ " + bitrate);
        binderExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final boolean opened = service.canOpen(CAN_INTERFACE, bitrate);
                    canOpened = opened;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            canStatusText.setText(opened ? R.string.can_opened : R.string.can_error);
                        }
                    });
                    if (opened) {
                        appendLog("CAN opened: " + CAN_INTERFACE + " @ " + bitrate + " requested");
                    } else {
                        appendLog("ERROR CAN open failed: " + CAN_INTERFACE + " @ " + bitrate);
                    }
                } catch (RemoteException | RuntimeException e) {
                    canOpened = false;
                    postCanError("CAN open failed: " + e.getMessage());
                }
            }
        });
    }

    private void applyBitrate() {
        final int bitrate;
        try {
            bitrate = getSelectedBitrate();
        } catch (IllegalArgumentException e) {
            showInputError(e.getMessage());
            appendLog("ERROR " + e.getMessage());
            return;
        }
        updateBitrateStatus(bitrate);
        appendLog("BITRATE selected: " + bitrate);
        openCan();
    }

    private void sendFrame() {
        final ICan service = canService;
        if (service == null) {
            showInputError("Connect service first");
            appendLog("ERROR connect service before sending");
            return;
        }
        if (!canOpened) {
            showInputError("Open CAN first");
            appendLog("ERROR open CAN before sending");
            return;
        }

        final boolean extended = extendedRadio.isChecked();
        final int canId;
        final byte[] payload;
        try {
            canId = parseCanId(canIdEditText.getText().toString(), extended);
            payload = parseHexData(dataEditText.getText().toString());
        } catch (IllegalArgumentException e) {
            showInputError(e.getMessage());
            appendLog("ERROR " + e.getMessage());
            return;
        }

        binderExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    boolean sent = service.canWrite(canId, payload, extended);
                    if (sent) {
                        appendLog("TX ID=" + formatCanId(canId)
                                + " DLC=" + payload.length
                                + " DATA=" + bytesToHex(payload, payload.length)
                                + (extended ? " EXT" : " STD"));
                    } else {
                        appendLog("ERROR TX failed: canWrite returned false");
                    }
                } catch (RemoteException | RuntimeException e) {
                    appendLog("ERROR TX failed: " + e.getMessage());
                }
            }
        });
    }

    private void startReceive() {
        final ICan service = canService;
        if (service == null) {
            showInputError("Connect service first");
            appendLog("ERROR connect service before receiving");
            return;
        }
        if (!canOpened) {
            showInputError("Open CAN first");
            appendLog("ERROR open CAN before receiving");
            return;
        }
        if (!receiving.compareAndSet(false, true)) {
            appendLog("RX already running");
            return;
        }

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                canStatusText.setText(R.string.can_receiving);
                updateReceiveButtons();
            }
        });
        appendLog("RX started");

        receiveExecutor.execute(new Runnable() {
            @Override
            public void run() {
                receiveLoop(service);
            }
        });
    }

    private void receiveLoop(ICan service) {
        while (receiving.get()) {
            byte[] data = new byte[MAX_CLASSIC_CAN_BYTES];
            try {
                int readResult = service.canRead(data);
                if (!receiving.get()) {
                    break;
                }
                if (readResult < 0) {
                    appendLog("ERROR RX failed: canRead returned " + readResult);
                    sleepQuietly(200);
                    continue;
                }

                int dlc = inferDlc(readResult, data);
                appendLog("RX ID=N/A DLC=" + dlc
                        + " DATA=" + bytesToHex(data, dlc)
                        + " NOTE=service does not expose CAN ID");
            } catch (RemoteException e) {
                if (receiving.get()) {
                    appendLog("ERROR RX RemoteException: " + e.getMessage());
                }
                break;
            } catch (RuntimeException e) {
                if (receiving.get()) {
                    appendLog("ERROR RX failed: " + e.getMessage());
                }
                break;
            }
        }

        receiving.set(false);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                canStatusText.setText(canOpened ? R.string.can_opened : R.string.can_closed);
                updateReceiveButtons();
            }
        });
        appendLog("RX stopped");
    }

    private void stopReceive() {
        if (!receiving.compareAndSet(true, false)) {
            appendLog("RX not running");
            return;
        }

        updateReceiveButtons();
        appendLog("RX stop requested; closing CAN to unblock blocking canRead");
        closeCan("CAN closed to stop receive");
    }

    private void closeCan(final String reason) {
        final ICan service = canService;
        receiving.set(false);
        if (service == null) {
            canOpened = false;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    canStatusText.setText(R.string.can_closed);
                    updateReceiveButtons();
                }
            });
            appendLog(reason);
            return;
        }

        binderExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    service.canClose();
                    appendLog(reason);
                } catch (RemoteException | RuntimeException e) {
                    appendLog("ERROR CAN close failed: " + e.getMessage());
                } finally {
                    canOpened = false;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            canStatusText.setText(R.string.can_closed);
                            updateReceiveButtons();
                        }
                    });
                }
            }
        });
    }

    private int parseCanId(String input, boolean extended) {
        String value = input.trim().toLowerCase(Locale.US);
        if (value.isEmpty()) {
            throw new IllegalArgumentException("CAN ID is empty");
        }
        if (value.startsWith("0x")) {
            value = value.substring(2);
        }
        if (value.isEmpty()) {
            throw new IllegalArgumentException("CAN ID is empty");
        }

        long id;
        try {
            id = Long.parseLong(value, 16);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("CAN ID must be HEX, e.g. 300 or 0x300");
        }

        int max = extended ? EXTENDED_CAN_ID_MAX : STANDARD_CAN_ID_MAX;
        if (id < 0 || id > max) {
            throw new IllegalArgumentException("CAN ID exceeds "
                    + (extended ? "extended" : "standard") + " range");
        }
        return (int) id;
    }

    private byte[] parseHexData(String input) {
        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return new byte[0];
        }

        String[] tokens;
        if (trimmed.matches(".*\\s+.*")) {
            tokens = trimmed.split("\\s+");
        } else {
            if ((trimmed.length() % 2) != 0) {
                throw new IllegalArgumentException("HEX data must contain full bytes");
            }
            tokens = new String[trimmed.length() / 2];
            for (int i = 0; i < tokens.length; i++) {
                tokens[i] = trimmed.substring(i * 2, (i * 2) + 2);
            }
        }

        if (tokens.length > MAX_CLASSIC_CAN_BYTES) {
            throw new IllegalArgumentException("Classic CAN data is limited to 8 bytes");
        }

        byte[] data = new byte[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            if (token.startsWith("0x") || token.startsWith("0X")) {
                token = token.substring(2);
            }
            if (token.length() != 2) {
                throw new IllegalArgumentException("HEX byte must have 2 digits: " + tokens[i]);
            }
            try {
                data[i] = (byte) Integer.parseInt(token, 16);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid HEX byte: " + tokens[i]);
            }
        }
        return data;
    }

    private String bytesToHex(byte[] data, int len) {
        int safeLen = Math.max(0, Math.min(len, data.length));
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < safeLen; i++) {
            if (i > 0) {
                builder.append(' ');
            }
            builder.append(String.format(Locale.US, "%02X", data[i] & 0xFF));
        }
        return builder.toString();
    }

    private int inferDlc(int readResult, byte[] data) {
        if (readResult >= 0 && readResult <= MAX_CLASSIC_CAN_BYTES) {
            return readResult;
        }
        return Math.min(data.length, MAX_CLASSIC_CAN_BYTES);
    }

    private String formatCanId(int canId) {
        return String.format(Locale.US, "0x%X", canId);
    }

    private int getSelectedBitrate() {
        Object selected = bitrateSpinner.getSelectedItem();
        if (selected == null) {
            throw new IllegalArgumentException("Bitrate is not selected");
        }
        try {
            int bitrate = Integer.parseInt(selected.toString().trim());
            if (bitrate <= 0) {
                throw new IllegalArgumentException("Bitrate must be positive");
            }
            return bitrate;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid bitrate: " + selected);
        }
    }

    private void selectDefaultBitrate() {
        for (int i = 0; i < bitrateSpinner.getCount(); i++) {
            Object item = bitrateSpinner.getItemAtPosition(i);
            if (item != null && String.valueOf(DEFAULT_CAN_BITRATE).equals(item.toString())) {
                bitrateSpinner.setSelection(i);
                return;
            }
        }
    }

    private void updateBitrateStatus() {
        updateBitrateStatus(getSelectedBitrate());
    }

    private void updateBitrateStatus(int bitrate) {
        bitrateStatusText.setText("Bitrate: " + bitrate);
    }

    private void postServiceError(String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                serviceStatusText.setText(R.string.service_not_connected);
                canStatusText.setText(R.string.can_error);
            }
        });
        appendLog("ERROR " + message);
    }

    private void postCanError(String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                canStatusText.setText(R.string.can_error);
                updateReceiveButtons();
            }
        });
        appendLog("ERROR " + message);
    }

    private void appendLog(final String message) {
        Log.i(TAG, message);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                String timestamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
                        .format(new Date());
                logTextView.append("[" + timestamp + "] " + message + "\n");
                logScrollView.post(new Runnable() {
                    @Override
                    public void run() {
                        logScrollView.fullScroll(View.FOCUS_DOWN);
                    }
                });
            }
        });
    }

    private void updateReceiveButtons() {
        boolean isReceiving = receiving.get();
        startReceiveButton.setEnabled(!isReceiving);
        stopReceiveButton.setEnabled(isReceiving);
    }

    private void showInputError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    protected void onDestroy() {
        receiving.set(false);
        final ICan service = canService;
        if (service != null) {
            binderExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        service.canClose();
                    } catch (RemoteException | RuntimeException e) {
                        Log.w(TAG, "CAN close during destroy failed", e);
                    }
                }
            });
        }
        binderExecutor.shutdownNow();
        receiveExecutor.shutdownNow();
        super.onDestroy();
    }
}
