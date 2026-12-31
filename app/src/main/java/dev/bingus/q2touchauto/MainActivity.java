package dev.bingus.q2touchauto;

import android.app.Activity;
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
        subtitle.setText("Quest readiness diagnostics");
        subtitle.setTextColor(0xFFAAAAAA);
        subtitle.setTextSize(15);
        subtitle.setPadding(0, 8, 0, 24);
        root.addView(subtitle);

        Button check = new Button(this);
        check.setText("CHECK HEADSET");
        root.addView(check);

        output = new TextView(this);
        output.setTextColor(0xFFE0E0E0);
        output.setTextSize(14);
        output.setPadding(0, 24, 0, 0);
        root.addView(output);

        TextView warning = new TextView(this);
        warning.setText("\nRead-only prototype. It will not modify system libraries or services.");
        warning.setTextColor(0xFFFFCC80);
        warning.setTextSize(13);
        root.addView(warning);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        check.setOnClickListener(v -> runChecks());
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
            String info = "Android: " + Build.VERSION.RELEASE +
                    "\nDevice: " + Build.DEVICE +
                    "\nABI: " + Build.SUPPORTED_ABIS[0] +
                    "\n\nRoot shell check:\n" + root +
                    "\nSensors process search:\n" + sensors;
            runOnUiThread(() -> output.setText(info));
        }).start();
    }
}
