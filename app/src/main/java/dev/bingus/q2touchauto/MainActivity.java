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
import java.io.InputStream;
import java.io.File;
import java.io.FileOutputStream;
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
        subtitle.setText("Quest 3S (panther) — no OverlayFS");
        subtitle.setTextColor(0xFFAAAAAA);
        subtitle.setTextSize(15);
        subtitle.setPadding(0, 8, 0, 24);
        root.addView(subtitle);

        Button check = new Button(this);
        check.setText("CHECK HEADSET");
        root.addView(check);

        Button apply = new Button(this);
        apply.setText("APPLY PATCH + ENABLE PAIRING");
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = 12;
        root.addView(apply, ap);

        Button restore = new Button(this);
        restore.setText("RESTORE STOCK LIBRARY");
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = 12;
        root.addView(restore, rp);

        output = new TextView(this);
        output.setTextColor(0xFFE0E0E0);
        output.setTextSize(14);
        output.setPadding(0, 24, 0, 0);
        root.addView(output);

        TextView warning = new TextView(this);
        warning.setText("\nRequires working root access. Magisk OverlayFS is NOT required. APPLY creates and verifies the patched library, then temporarily bind-mounts it over the tracking library and enables pairing. The original system file is not overwritten. The mount is temporary and is lost on reboot. Restore from this app before rebooting.");
        warning.setTextColor(0xFFFFCC80);
        warning.setTextSize(13);
        warning.setPadding(0, 18, 0, 0);
        root.addView(warning);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        check.setOnClickListener(v -> runChecks());
        apply.setOnClickListener(v -> confirmApply());
        restore.setOnClickListener(v -> confirmRestore());
    }

    private String command(String cmd, boolean mountMaster) {
        try {
            Process p = mountMaster
                    ? new ProcessBuilder("su", "-mm", "-c", cmd).redirectErrorStream(true).start()
                    : new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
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
        output.setText("Checking root compatibility...");
        new Thread(() -> {
            String diagnostics =
                    "echo '--- identity ---'; id; " +
                    "echo '--- SELinux context ---'; cat /proc/self/attr/current; " +
                    "echo '--- root executable ---'; command -v su; ls -lZ /system/bin/su 2>/dev/null; " +
                    "echo '--- property tools ---'; " +
                    "for x in resetprop magisk ksud; do command -v $x 2>/dev/null || echo $x': unavailable'; done; " +
                    "echo '--- setprop ---'; command -v setprop; " +
                    "echo '--- mount-master support ---'; " +
                    "su -mm -c 'id' 2>&1; " +
                    "echo '--- existing patch mount ---'; " +
                    "mount | grep -F ' on /odm/lib64/libtrackingengines.so ' || echo 'none'; " +
                    "echo '--- device ---'; getprop ro.product.device";
            String report = command(diagnostics, false);
            String context = command("cat /proc/self/attr/current", false);
            String tools = command("command -v resetprop; command -v magisk; command -v ksud", false);
            boolean shellContext = context.contains("u:r:shell:s0");
            boolean hasPropertyTool = tools.contains("/resetprop") || tools.contains("/magisk") || tools.contains("/ksud");
            String status = shellContext && !hasPropertyTool
                    ? "\n\nRESULT: UAR-style root detected, but no supported resetprop provider is available. APPLY is not compatible with this root setup and will stop before modifying the tracking library."
                    : "\n\nRESULT: Diagnostics complete. Review the output before applying anything.";
            String info = "Android: " + Build.VERSION.RELEASE +
                    "\nDevice: " + Build.DEVICE +
                    "\nABI: " + Build.SUPPORTED_ABIS[0] +
                    "\n\nRoot compatibility diagnostics:\n" + report + status +
                    "\n\nMagisk OverlayFS is not checked or required.";
            runOnUiThread(() -> output.setText(info));
        }).start();
    }

    private void confirmApply() {
        new AlertDialog.Builder(this)
                .setTitle("Apply Quest 3S patch?")
                .setMessage("Requires root access. This patches and verifies the stock library, then temporarily bind-mounts the patched copy in the root mount namespace, restarts tracking services, and enables controller pairing. Magisk OverlayFS is not used. The original system file is not overwritten. Continue only if you can restore using this app.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("APPLY", (dialog, which) -> runApply())
                .show();
    }

    private void runApply() {
        output.setText("Patching and applying...");
        new Thread(() -> {
            try {
                File patcher = new File(getFilesDir(), "ledpatch");
                try (InputStream in = getAssets().open("ledpatch");
                     FileOutputStream out = new FileOutputStream(patcher)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                String pp = patcher.getAbsolutePath();
                String script =
                        "set -e; TARGET=/odm/lib64/libtrackingengines.so; PATCHED=/data/local/tmp/libtrackingengines_patched.so; STOCK=/data/local/tmp/libtrackingengines.stock.so; " +
                        "[ \"$(id -u)\" = \"0\" ] || { echo 'ERROR: root access denied'; exit 10; }; " +
                        "CTX=$(cat /proc/self/attr/current 2>/dev/null); " +
                        "if { [ \"$CTX\" = \"u:r:shell:s0\" ] || [ \"$CTX\" = \"u:r:untrusted_app:s0\" ]; } && ! command -v resetprop >/dev/null 2>&1 && ! command -v magisk >/dev/null 2>&1 && ! command -v ksud >/dev/null 2>&1; then echo \"ERROR: unsupported root environment: UID 0 is running in $CTX and no resetprop provider exists. No tracking files were changed. This root setup needs a documented property-management interface.\"; exit 16; fi; " +
                        "DEV=$(getprop ro.product.device); [ \"$DEV\" = panther ] || { echo \"ERROR: expected Quest 3S (panther), found $DEV\"; exit 11; }; " +
                        "[ -f \"$TARGET\" ] || { echo 'ERROR: tracking library not found'; exit 12; }; " +
                        "if mount | grep -F \" on $TARGET \" >/dev/null 2>&1; then echo 'ERROR: library already has a mount; use RESTORE first'; exit 13; fi; " +
                        "cp \"$TARGET\" \"$STOCK\"; chmod 0755 " + pp + "; " +
                        pp + " \"$STOCK\" \"$PATCHED\"; " +
                        "A=$(wc -c < \"$STOCK\"); B=$(wc -c < \"$PATCHED\"); [ \"$A\" = \"$B\" ] || { echo 'ERROR: patched size differs'; exit 14; }; " +
                        "N=$(cmp -l \"$STOCK\" \"$PATCHED\" 2>/dev/null | wc -l); [ \"$N\" = 4 ] || { echo \"ERROR: expected four changed bytes, got $N\"; exit 15; }; " +
                        "CTX=$(ls -Zd \"$TARGET\" 2>/dev/null | awk '{print $1}'); chown 0:0 \"$PATCHED\"; chmod 0644 \"$PATCHED\"; [ -z \"$CTX\" ] || chcon \"$CTX\" \"$PATCHED\"; " +
                        "rp(){ if command -v resetprop >/dev/null 2>&1; then resetprop -n \"$1\" \"$2\"; elif command -v magisk >/dev/null 2>&1; then magisk resetprop -n \"$1\" \"$2\"; elif command -v ksud >/dev/null 2>&1; then ksud resetprop -n \"$1\" \"$2\"; else echo \"ERROR: no supported resetprop provider (resetprop, magisk, or ksud)\"; return 127; fi; }; " +
                        "OLD_SKIP=$(getprop persist.ovr.skipctrlfwupdate); OLD_SYNC=$(getprop persist.vendor.syncbosshal.disable_fw_version_check); OLD_PAIR=$(getprop persist.ovr.tracking.freepair); " +
                        "rp persist.ovr.skipctrlfwupdate 1 && rp persist.vendor.syncbosshal.disable_fw_version_check true || { rp persist.ovr.skipctrlfwupdate \"$OLD_SKIP\"; rp persist.vendor.syncbosshal.disable_fw_version_check \"$OLD_SYNC\"; echo 'ERROR: Relapse/root does not permit setting the required system properties; library was not mounted'; exit 16; }; " +
                        "mount --bind \"$PATCHED\" \"$TARGET\" || { rp persist.ovr.skipctrlfwupdate \"$OLD_SKIP\"; rp persist.vendor.syncbosshal.disable_fw_version_check \"$OLD_SYNC\"; echo 'ERROR: bind mount failed; this root manager may not support mount-master mode'; exit 17; }; " +
                        "mount | grep -F \" on $TARGET \" >/dev/null 2>&1 || { umount \"$TARGET\"; rp persist.ovr.skipctrlfwupdate \"$OLD_SKIP\"; rp persist.vendor.syncbosshal.disable_fw_version_check \"$OLD_SYNC\"; echo 'ERROR: mount verification failed'; exit 18; }; " +
                        "setprop ctl.restart vendor.oculus.sensors-hal-1-0; sleep 3; setprop ctl.restart trackingservice; " +
                        "I=0; while [ $I -lt 45 ]; do S=$(getprop init.svc.vendor.oculus.sensors-hal-1-0); T=$(getprop init.svc.trackingservice); [ \"$S\" = running ] && [ \"$T\" = running ] && break; I=$((I+1)); sleep 1; done; " +
                        "if [ \"$(getprop init.svc.vendor.oculus.sensors-hal-1-0)\" != running ] || [ \"$(getprop init.svc.trackingservice)\" != running ]; then umount \"$TARGET\"; setprop ctl.restart vendor.oculus.sensors-hal-1-0; setprop ctl.restart trackingservice; echo 'ERROR: tracking services did not recover; mount rolled back'; exit 20; fi; " +
                        "rp persist.ovr.tracking.freepair 1 || { umount \"$TARGET\"; rp persist.ovr.skipctrlfwupdate \"$OLD_SKIP\"; rp persist.vendor.syncbosshal.disable_fw_version_check \"$OLD_SYNC\"; setprop ctl.restart vendor.oculus.sensors-hal-1-0; setprop ctl.restart trackingservice; echo 'ERROR: pairing property failed; mount rolled back'; exit 21; }; " +
                        "echo 'SUCCESS: patch applied and pairing gate enabled'; echo \"Stock: $A bytes; patched: $B bytes; changed bytes: $N\"; " +
                        "echo 'Temporary bind mount active. Use RESTORE STOCK LIBRARY before rebooting.'";
                String result = command(script, true);
                runOnUiThread(() -> output.setText(result));
            } catch (Exception e) {
                runOnUiThread(() -> output.setText("Patcher setup failed: " + e.getMessage()));
            }
        }).start();
    }

    private void confirmRestore() {
        new AlertDialog.Builder(this)
                .setTitle("Restore stock library?")
                .setMessage("This removes the temporary patched-library bind mount, resets the pairing overrides for this boot, and restarts tracking services.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("RESTORE", (dialog, which) -> runRestore())
                .show();
    }

    private void runRestore() {
        output.setText("Restoring stock library...");
        String script =
                "TARGET=/odm/lib64/libtrackingengines.so; " +
                "[ \"$(id -u)\" = \"0\" ] || { echo 'Root access denied'; exit 10; }; " +
                "if mount | grep -F \" on $TARGET \" >/dev/null 2>&1; then umount \"$TARGET\" || { echo 'Unmount failed; patch remains active'; exit 11; }; echo 'Patched library mount removed'; else echo 'No patch mount found'; fi; " +
                "rp(){ if command -v resetprop >/dev/null 2>&1; then resetprop -n \"$1\" \"$2\"; elif command -v magisk >/dev/null 2>&1; then magisk resetprop -n \"$1\" \"$2\"; elif command -v ksud >/dev/null 2>&1; then ksud resetprop -n \"$1\" \"$2\"; else echo \"No supported resetprop provider found\"; return 127; fi; }; " +
                "rp persist.ovr.tracking.freepair 0; rp persist.ovr.skipctrlfwupdate 0; rp persist.vendor.syncbosshal.disable_fw_version_check false; " +
                "setprop ctl.restart vendor.oculus.sensors-hal-1-0; sleep 2; setprop ctl.restart trackingservice; sleep 3; " +
                "if mount | grep -F \" on $TARGET \" >/dev/null 2>&1; then echo 'ERROR: patch mount still active'; exit 12; fi; " +
                "echo 'RESTORED: stock library is visible; pairing overrides reset for this boot.'";
        new Thread(() -> {
            String result = command(script, true);
            runOnUiThread(() -> output.setText(result));
        }).start();
    }
}