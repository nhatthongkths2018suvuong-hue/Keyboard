package com.lite.banphim;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Màn hình hướng dẫn bật bàn phím + vài tùy chọn. */
public class SettingsActivity extends Activity {
    public static final String PREFS = "banphim";
    public static final String KEY_TELEX = "telex";
    public static final String KEY_DPAD = "dpad";

    private TextView status;
    private SharedPreferences prefs;

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("Bàn phím Việt");
        title.setTextSize(24);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, dp(8), 0, dp(12));
        root.addView(status);

        Button b1 = new Button(this);
        b1.setText("1. Bật \"Bàn phím Việt\" trong cài đặt");
        b1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
            }
        });
        root.addView(b1);

        Button b2 = new Button(this);
        b2.setText("2. Chọn làm bàn phím đang dùng");
        b2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showInputMethodPicker();
            }
        });
        root.addView(b2);

        CheckBox telex = new CheckBox(this);
        telex.setText("Gõ tiếng Việt kiểu Telex");
        telex.setChecked(prefs.getBoolean(KEY_TELEX, true));
        telex.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton c, boolean on) {
                prefs.edit().putBoolean(KEY_TELEX, on).commit();
            }
        });
        root.addView(telex);

        CheckBox dpad = new CheckBox(this);
        dpad.setText("Điều khiển bằng phím mũi tên / OK (cho remote, TV box). Bình thường để tắt.");
        dpad.setChecked(prefs.getBoolean(KEY_DPAD, false));
        dpad.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton c, boolean on) {
                prefs.edit().putBoolean(KEY_DPAD, on).commit();
            }
        });
        root.addView(dpad);

        TextView hint = new TextView(this);
        hint.setText("\nGõ thử ở đây (sau khi đã chọn bàn phím):\nTelex: aa=â, ee=ê, oo=ô, dd=đ, aw=ă, ow=ơ, uw=ư; dấu: s=sắc, f=huyền, r=hỏi, x=ngã, j=nặng, z=xóa dấu.");
        hint.setTextSize(14);
        root.addView(hint);

        EditText test = new EditText(this);
        test.setHint("Gõ thử tại đây");
        test.setSingleLine(false);
        test.setMinLines(3);
        root.addView(test);

        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean enabled = false;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            for (InputMethodInfo i : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(i.getPackageName())) enabled = true;
            }
        }
        String def = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean selected = def != null && def.startsWith(getPackageName() + "/");
        if (selected) {
            status.setText("✔ Đang dùng Bàn phím Việt làm bàn phím mặc định.");
            status.setTextColor(Color.rgb(46, 125, 50));
        } else if (enabled) {
            status.setText("Đã bật, nhưng chưa được chọn. Bấm nút 2 để chọn.");
            status.setTextColor(Color.rgb(230, 120, 0));
        } else {
            status.setText("Chưa bật. Bấm nút 1, gạt công tắc \"Bàn phím Việt\", rồi quay lại bấm nút 2.");
            status.setTextColor(Color.rgb(198, 40, 40));
        }
    }
}
