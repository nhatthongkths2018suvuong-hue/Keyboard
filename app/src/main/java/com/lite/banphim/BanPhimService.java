package com.lite.banphim;

import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/** Bàn phím thay thế bàn phím mặc định của máy (IME). */
public class BanPhimService extends InputMethodService implements KeyboardView.Listener {

    private KeyboardView view;
    private SharedPreferences prefs;
    private EditorInfo info;
    private boolean telexSuitable = true;
    private Boolean telexOverride = null; // người dùng tự bật/tắt riêng cho ô nhập hiện tại

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE);
    }

    @Override
    public View onCreateInputView() {
        view = new KeyboardView(this);
        view.setListener(this);
        return view;
    }

    /** Không dùng chế độ toàn màn hình (khi xoay ngang) để luôn thấy ô đang nhập. */
    @Override
    public boolean onEvaluateFullscreenMode() { return false; }

    @Override
    public void onStartInputView(EditorInfo attribute, boolean restarting) {
        super.onStartInputView(attribute, restarting);
        info = attribute;
        telexOverride = null;
        Telex.reset();
        int cls = attribute.inputType & InputType.TYPE_MASK_CLASS;
        int var = attribute.inputType & InputType.TYPE_MASK_VARIATION;

        telexSuitable = cls == InputType.TYPE_CLASS_TEXT
                && var != InputType.TYPE_TEXT_VARIATION_PASSWORD
                && var != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                && var != 0xe0 /* WEB_PASSWORD */
                && var != InputType.TYPE_TEXT_VARIATION_URI
                && var != InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                && var != 0xd0 /* WEB_EMAIL_ADDRESS */;

        if (view == null) return;
        // Ô số / điện thoại / ngày giờ: mở thẳng bảng số + ký hiệu
        view.setSymbols(cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                || cls == InputType.TYPE_CLASS_DATETIME);
        view.setShift(0);
        refreshLabels();
        autoCaps();
    }

    private boolean telexOn() {
        if (telexOverride != null) return telexOverride.booleanValue();
        return telexSuitable && prefs.getBoolean(SettingsActivity.KEY_TELEX, true);
    }

    private void refreshLabels() {
        if (view == null) return;
        view.setTelexLabel(telexOn());
        String s = "Enter";
        if (info != null && (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
            switch (info.imeOptions & EditorInfo.IME_MASK_ACTION) {
                case EditorInfo.IME_ACTION_SEARCH: s = "Tìm"; break;
                case EditorInfo.IME_ACTION_GO: s = "Đi"; break;
                case EditorInfo.IME_ACTION_SEND: s = "Gửi"; break;
                case EditorInfo.IME_ACTION_NEXT: s = "Tiếp"; break;
                case EditorInfo.IME_ACTION_DONE: s = "Xong"; break;
                default: break;
            }
        }
        view.setEnterLabel(s);
    }

    /** Tự viết hoa đầu câu nếu ô nhập yêu cầu. */
    private void autoCaps() {
        if (view == null || info == null || view.getShift() != 0) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if ((info.inputType & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return;
        if (ic.getCursorCapsMode(info.inputType) != 0) view.setShift(1);
    }

    // ---------- KeyboardView.Listener ----------
    @Override
    public void onChar(char c) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (Character.isLetter(c) && telexOn()) {
            telexType(ic, c);
        } else {
            ic.commitText(String.valueOf(c), 1);
        }
    }

    private void telexType(InputConnection ic, char c) {
        CharSequence sel = ic.getSelectedText(0);
        CharSequence before = ic.getTextBeforeCursor(24, 0);
        if ((sel != null && sel.length() > 0) || before == null) {
            ic.commitText(String.valueOf(c), 1);
            return;
        }
        int end = before.length(), start = end;
        while (start > 0 && Character.isLetter(before.charAt(start - 1))) start--;
        String word = before.subSequence(start, end).toString();
        String nw = Telex.add(word, c);
        if (nw.equals(word + c)) {
            ic.commitText(String.valueOf(c), 1);
        } else {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(word.length(), 0);
            ic.commitText(nw, 1);
            ic.endBatchEdit();
        }
    }

    @Override
    public void onSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.commitText(" ", 1);
        autoCaps();
    }

    @Override
    public void onBackspace() {
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
    }

    @Override
    public void onEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (info != null && (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
            int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
            if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action);
                return;
            }
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        autoCaps();
    }

    @Override
    public void onToggleTelex() {
        boolean target = !telexOn();
        if (telexSuitable) {
            prefs.edit().putBoolean(SettingsActivity.KEY_TELEX, target).commit();
            telexOverride = null;
        } else {
            telexOverride = Boolean.valueOf(target); // ô mật khẩu/email/URL...: chỉ áp dụng cho ô này
        }
        refreshLabels();
    }

    // ---------- phím mũi tên / OK (tùy chọn, dành cho điều khiển từ xa) ----------
    private boolean dpadEnabled() {
        return view != null && isInputViewShown() && prefs.getBoolean(SettingsActivity.KEY_DPAD, false);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (dpadEnabled() && event.getRepeatCount() == 0 && view.dpadKey(keyCode, true)) return true;
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (dpadEnabled() && view.dpadKey(keyCode, false)) return true;
        return super.onKeyUp(keyCode, event);
    }
}
