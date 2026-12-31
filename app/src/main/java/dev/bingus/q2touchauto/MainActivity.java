package dev.bingus.q2touchauto;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Build;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;

public class MainActivity extends Activity {
    private TextView output;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894 | 1024 | 512);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 36, 28, 28);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(0xFF101010);

        TextView title = new TextView(this);
        title.setText("Q2Touch Auto");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(30);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Quest readiness and recovery");
        subtitle.setTextColor(0xFFAAAAAA);
        subtitle.setTextSize(15);
        subtitle.setPadding(0, 8, 0, 24);
        root.addView(subtitle);

        Button check = new Button(this);
        check.setText("CHECK HEADSET");
        root.addView(check);

        Button restore = new Button(this);
        restore.setText("RESTORE STOCK LIBRARY");
        LinearLayout.LayoutParams restoreParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        restoreParams.topMargin = 12;
        root.addView(restore, restoreParams);

        output = new TextView(this);
        output.setTextColor(0xFFE0E0E0);
        output.setTextSize(14);
        output.setPadding(0, 24, 0, 0);
        root.addView(output);

        TextView warning = new TextView(this);
        warning.setText("\nRestore removes the bind-mounted patched library and reloads the stock file. It does not erase the original library. Pairing properties set by an earlier script run are not changed because their previous values were not saved.");
        warning.setTextColor(0xFFFFCC80);
        warning.setTextSize(13);
        warning.setPadding(0, 18, 0, 0);
        root.addView(warning);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        check.setOnClickListener(v -> runChecks());
        restore.setOnClickListener(v -> confirmRestore());
    }

    private String command(String cmd) {
        try {
            Process p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder b = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) b.append(line).append('\n');
            int code = p.waitFor();
            return "exit=" + code + "\n" + b;
        } catch (Exception e) {
            return "Unavailable: " + e.getMessage();
        }
    }

    private void runChecks() {
        output.setText("Checking…");
        new Thread(() -> {
            String root = command("id");
            String sensors = command("ps -A | grep -i '[s]ensors-hal'");
            String mount = command("mount | grep -F ' on /odm/lib64/libtrackingengines.so '");
            String info = "Android: " + Build.VERSION.RELEASE +
                    "\nDevice: " + Build.DEVICE +
                    "\nABI: " + Build.SUPPORTED_ABIS[0] +
                    "\n\nRoot shell check:\n" + root +
                    "\nSensors process search:\n" + sensors +
                    "\nTracking library overlay:\n" + mount;
            runOnUiThread(() -> output.setText(info));
        }).start();
    }

    private void confirmRestore() {
        new AlertDialog.Builder(this)
                .setTitle("Restore stock library?")
                .setMessage("This will unmount the patched tracking library, if present, and restart the Quest tracking services. Continue only on your own headset.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("RESTORE", (dialog, which) -> runRestore())
                .show();
    }

    private void runRestore() {
        output.setText("Restoring…");
        String script =
                "TARGET=/odm/lib64/libtrackingengines.so; " +
                "SENSORS=vendor.oculus.sensors-hal-1-0; TRACK=trackingservice; " +
                "[ \"$(id -u)\" = \"0\" ] || { echo 'Root access denied'; exit 10; }; " +
                "if mount | grep -F \" on $TARGET \" >/dev/null 2>&1; then " +
                "umount \"$TARGET\" || { echo 'Unmount failed; stock library not confirmed'; exit 11; }; " +
                "echo 'Patched overlay unmounted'; " +
                "setprop ctl.restart \"$SENSORS\"; sleep 2; " +
                "setprop ctl.restart \"$TRACK\"; sleep 3; " +
                "else echo 'No bind-mounted overlay found; stock library is already visible'; fi; " +
                "if mount | grep -F \" on $TARGET \" >/dev/null 2>&1; then echo 'ERROR: overlay still mounted'; exit 12; fi; " +
                "echo 'Verified: no patched overlay remains'; " +
                "echo 'Note: persistent pairing properties were left unchanged.'";
        new Thread(() -> {
            String result = command(script);
            runOnUiThread(() -> output.setText(result));
        }).start();
    }
}
