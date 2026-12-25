package com.lite.banphim;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Bàn phím vẽ bằng Canvas, điều khiển bằng CẢM ỨNG (nhiều ngón cùng lúc).
 * Phím được bấm chỉ sáng vàng trong lúc đang chạm. Con trỏ vàng kiểu điều khiển
 * từ xa CHỈ hiện khi người dùng thật sự bấm phím mũi tên (và đã bật trong cài đặt);
 * chạm vào màn hình là con trỏ biến mất ngay.
 */
public class KeyboardView extends View {

    public interface Listener {
        void onChar(char c);
        void onBackspace();
        void onEnter();
        void onSpace();
        void onToggleTelex();
    }

    static final int CHAR = 0, BS = 1, SHIFT = 2, SPACE = 3, ENTER = 4, TELEX = 5, SYM = 6;
    private static final int MAX_PTR = 10;

    static final class Key {
        final int type;
        final char ch;
        final float w;
        String label;
        float l, t, r, b;

        Key(int type, char ch, float w, String label) {
            this.type = type; this.ch = ch; this.w = w; this.label = label;
        }
    }

    // ---------- dữ liệu bố cục ----------
    private static Key c(char ch) { return new Key(CHAR, ch, 1f, String.valueOf(ch)); }
    private static Key f(int type, float w, String label) { return new Key(type, (char) 0, w, label); }
    private static Key[] chars(String s) {
        Key[] k = new Key[s.length()];
        for (int i = 0; i < k.length; i++) k[i] = c(s.charAt(i));
        return k;
    }
    private static Key[] join(Key[]... parts) {
        int n = 0;
        for (Key[] p : parts) n += p.length;
        Key[] out = new Key[n];
        int i = 0;
        for (Key[] p : parts) for (Key k : p) out[i++] = k;
        return out;
    }

    private final Key[][] letters = new Key[][]{
            chars("1234567890"),
            chars("qwertyuiop"),
            join(chars("asdfghjkl"), new Key[]{f(BS, 1f, "")}),
            join(new Key[]{f(SHIFT, 1f, "")}, chars("zxcvbnm,.")),
            new Key[]{f(SYM, 1.5f, "?123"), f(TELEX, 2f, "Telex"), f(SPACE, 4.5f, "Dấu cách"), f(ENTER, 2f, "Enter")}
    };
    private final Key[][] symbols = new Key[][]{
            chars("1234567890"),
            chars("@#$%&-+()/"),
            join(chars("*\"':;!?_^"), new Key[]{f(BS, 1f, "")}),
            chars("<>[]{}|\\=."),
            new Key[]{f(SYM, 1.5f, "=\\<"), c(','), f(SPACE, 5.5f, "Dấu cách"), f(ENTER, 2f, "Enter")}
    };
    private final Key[][] symbols2 = new Key[][]{
            chars("1234567890"),
            chars("~`|\\^{}[]<"),
            join(chars(">=°•€£¥©®"), new Key[]{f(BS, 1f, "")}),
            chars("×÷±§…«»“”."),
            new Key[]{f(SYM, 1.5f, "ABC"), c(','), f(SPACE, 5.5f, "Dấu cách"), f(ENTER, 2f, "Enter")}
    };

    // ---------- trạng thái ----------
    private Listener listener;
    private int pageIdx = 0;          // 0 chữ, 1 ký tự đặc biệt 1, 2 ký tự đặc biệt 2
    private int shift = 0;            // 0 tắt, 1 một lần, 2 khóa Caps
    private long lastShiftTap = 0;
    private Key[][] page = letters;
    private final ArrayList<Key> flat = new ArrayList<Key>();
    private final int[] ptrKey = new int[MAX_PTR];
    private final boolean[] firedOnDown = new boolean[MAX_PTR];
    private int repeatPtr = -1;
    private int focus = -1;           // phím đang có con trỏ vàng (chỉ khi dpadActive)
    private boolean dpadActive = false;
    private boolean laidOut = false;
    private int lastW = -1;

    private final Handler handler = new Handler();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();
    private final float density;
    private final boolean tablet;

    private static final int COL_BG = 0xFF222222;
    private static final int COL_KEY = 0xFF3A3A3A;
    private static final int COL_FUNC = 0xFF2E2E2E;
    private static final int COL_ENTER = 0xFF455A64;
    private static final int COL_EDGE = 0xFF555555;
    private static final int COL_HI = 0xFFFFD400;

    public KeyboardView(Context ctx) {
        super(ctx);
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        density = dm.density;
        tablet = Math.min(dm.widthPixels, dm.heightPixels) / dm.density >= 600f;
        for (int i = 0; i < MAX_PTR; i++) ptrKey[i] = -1;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, density));
        stroke.setColor(COL_EDGE);
        text.setTextAlign(Paint.Align.CENTER);
        icon.setStyle(Paint.Style.STROKE);
        icon.setStrokeWidth(2f * density);
        icon.setStrokeJoin(Paint.Join.ROUND);
        icon.setStrokeCap(Paint.Cap.ROUND);
        setFocusable(false);
        rebuildFlat();
    }

    public void setListener(Listener l) { listener = l; }

    // ---------- API cho service ----------
    public void setSymbols(boolean on) { setPage(on ? 1 : 0); }

    private void setPage(int idx) {
        if (pageIdx == idx) return;
        pageIdx = idx;
        page = idx == 0 ? letters : (idx == 1 ? symbols : symbols2);
        focus = -1;
        rebuildFlat();
        laidOut = false;
        requestLayout();
        invalidate();
    }

    public void setShift(int s) { if (shift != s) { shift = s; invalidate(); } }
    public int getShift() { return shift; }

    public void setTelexLabel(boolean on) {
        letters[4][1].label = on ? "Telex: Bật" : "Telex: Tắt";
        invalidate();
    }

    public void setEnterLabel(String s) {
        letters[4][3].label = s;
        symbols[4][3].label = s;
        symbols2[4][3].label = s;
        invalidate();
    }

    private void rebuildFlat() {
        flat.clear();
        for (Key[] row : page) for (Key k : row) flat.add(k);
    }

    // ---------- đo và bố trí ----------
    private float rowHeightPx() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean land = dm.widthPixels > dm.heightPixels;
        float dp = tablet ? (land ? 48f : 56f) : (land ? 40f : 50f);
        return dp * density;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = (int) (rowHeightPx() * page.length + 8f * density);
        setMeasuredDimension(w, h);
    }

    private void layoutKeys(int w, int h) {
        float padX = 3f * density, padY = 4f * density;
        float rowH = (h - 2 * padY) / page.length;
        for (int r = 0; r < page.length; r++) {
            float sum = 0;
            for (Key k : page[r]) sum += k.w;
            float unit = (w - 2 * padX) / sum;
            float x = padX, y = padY + r * rowH;
            for (Key k : page[r]) {
                k.l = x; k.t = y; k.r = x + k.w * unit; k.b = y + rowH;
                x = k.r;
            }
        }
        laidOut = true;
        lastW = w;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) { laidOut = false; }

    // ---------- vẽ ----------
    @Override
    protected void onDraw(Canvas cv) {
        if (!laidOut || lastW != getWidth()) layoutKeys(getWidth(), getHeight());
        cv.drawColor(COL_BG);
        float gap = 3f * density, rad = 6f * density;
        float rowH = (getHeight() - 8f * density) / page.length;
        for (int i = 0; i < flat.size(); i++) {
            Key k = flat.get(i);
            boolean pressed = isPressed(i);
            boolean hi = pressed || (dpadActive && i == focus);
            rf.set(k.l + gap / 2, k.t + gap / 2, k.r - gap / 2, k.b - gap / 2);
            int bg = k.type == CHAR || k.type == SPACE ? COL_KEY : (k.type == ENTER ? COL_ENTER : COL_FUNC);
            fill.setColor(hi ? COL_HI : bg);
            cv.drawRoundRect(rf, rad, rad, fill);
            if (!hi) cv.drawRoundRect(rf, rad, rad, stroke);
            int fg = hi ? 0xFF000000 : 0xFFFFFFFF;
            float cx = (rf.left + rf.right) / 2, cy = (rf.top + rf.bottom) / 2;
            switch (k.type) {
                case BS: drawBackspace(cv, cx, cy, rowH * 0.2f, fg); break;
                case SHIFT: drawShift(cv, cx, cy, rowH * 0.2f, fg); break;
                default: drawLabel(cv, k, cx, cy, rowH, fg);
            }
        }
    }

    private void drawLabel(Canvas cv, Key k, float cx, float cy, float rowH, int fg) {
        String s = k.label;
        if (k.type == CHAR && shift != 0 && Character.isLetter(k.ch)) s = s.toUpperCase(Locale.ENGLISH);
        boolean special = k.type != CHAR;
        text.setColor(fg);
        text.setTextSize(rowH * (special ? 0.30f : 0.44f));
        Paint.FontMetrics fm = text.getFontMetrics();
        cv.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, text);
    }

    private void drawShift(Canvas cv, float cx, float cy, float s, int fg) {
        icon.setColor(fg);
        icon.setStyle(shift != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        path.reset();
        float oy = shift == 2 ? -s * 0.15f : 0f;
        path.moveTo(cx, cy - s + oy);
        path.lineTo(cx + s, cy + oy);
        path.lineTo(cx + s * 0.45f, cy + oy);
        path.lineTo(cx + s * 0.45f, cy + s * 0.9f + oy);
        path.lineTo(cx - s * 0.45f, cy + s * 0.9f + oy);
        path.lineTo(cx - s * 0.45f, cy + oy);
        path.lineTo(cx - s, cy + oy);
        path.close();
        cv.drawPath(path, icon);
        if (shift == 2) {
            icon.setStyle(Paint.Style.STROKE);
            cv.drawLine(cx - s * 0.45f, cy + s * 1.3f, cx + s * 0.45f, cy + s * 1.3f, icon);
        }
        icon.setStyle(Paint.Style.STROKE);
    }

    private void drawBackspace(Canvas cv, float cx, float cy, float s, int fg) {
        icon.setColor(fg);
        icon.setStyle(Paint.Style.STROKE);
        path.reset();
        path.moveTo(cx - s * 1.3f, cy);
        path.lineTo(cx - s * 0.5f, cy - s * 0.85f);
        path.lineTo(cx + s * 1.2f, cy - s * 0.85f);
        path.lineTo(cx + s * 1.2f, cy + s * 0.85f);
        path.lineTo(cx - s * 0.5f, cy + s * 0.85f);
        path.close();
        cv.drawPath(path, icon);
        cv.drawLine(cx - s * 0.05f, cy - s * 0.35f, cx + s * 0.7f, cy + s * 0.35f, icon);
        cv.drawLine(cx + s * 0.7f, cy - s * 0.35f, cx - s * 0.05f, cy + s * 0.35f, icon);
    }

    private boolean isPressed(int idx) {
        for (int i = 0; i < MAX_PTR; i++) if (ptrKey[i] == idx) return true;
        return false;
    }

    // ---------- cảm ứng ----------
    private int findKey(float x, float y) {
        if (!laidOut) return -1;
        float gap = 1.5f * density;
        for (int i = 0; i < flat.size(); i++) {
            Key k = flat.get(i);
            if (x >= k.l - gap && x < k.r + gap && y >= k.t - gap && y < k.b + gap) return i;
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int pi = e.getActionIndex();
                int id = e.getPointerId(pi);
                if (id >= MAX_PTR) return true;
                // Chạm vào màn hình => thoát chế độ con trỏ điều khiển từ xa
                if (dpadActive) { dpadActive = false; focus = -1; }
                int idx = findKey(e.getX(pi), e.getY(pi));
                ptrKey[id] = idx;
                firedOnDown[id] = false;
                if (idx >= 0) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    if (flat.get(idx).type == BS) {
                        firedOnDown[id] = true;
                        fire(flat.get(idx));
                        startRepeat(id);
                    }
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int pi = 0; pi < e.getPointerCount(); pi++) {
                    int id = e.getPointerId(pi);
                    if (id >= MAX_PTR) continue;
                    int idx = findKey(e.getX(pi), e.getY(pi));
                    if (idx != ptrKey[id]) {
                        if (repeatPtr == id) stopRepeat();
                        firedOnDown[id] = false;
                        ptrKey[id] = idx;
                        invalidate();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int pi = e.getActionIndex();
                int id = e.getPointerId(pi);
                if (id >= MAX_PTR) return true;
                int idx = findKey(e.getX(pi), e.getY(pi));
                if (repeatPtr == id) stopRepeat();
                int was = ptrKey[id];
                ptrKey[id] = -1;
                if (idx >= 0 && idx == was && !firedOnDown[id]) fire(flat.get(idx));
                firedOnDown[id] = false;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                stopRepeat();
                for (int i = 0; i < MAX_PTR; i++) { ptrKey[i] = -1; firedOnDown[i] = false; }
                invalidate();
                return true;
            }
        }
        return true;
    }

    private final Runnable repeater = new Runnable() {
        @Override public void run() {
            if (repeatPtr < 0) return;
            if (listener != null) listener.onBackspace();
            handler.postDelayed(this, 50);
        }
    };
    private void startRepeat(int id) {
        repeatPtr = id;
        handler.removeCallbacks(repeater);
        handler.postDelayed(repeater, 400);
    }
    private void stopRepeat() {
        repeatPtr = -1;
        handler.removeCallbacks(repeater);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopRepeat();
        super.onDetachedFromWindow();
    }

    // ---------- thực thi phím ----------
    private void fire(Key k) {
        if (listener == null) return;
        switch (k.type) {
            case CHAR: {
                char ch = k.ch;
                boolean letter = Character.isLetter(ch);
                if (letter && shift != 0) ch = Character.toUpperCase(ch);
                listener.onChar(ch);
                if (letter && shift == 1) { shift = 0; invalidate(); }
                break;
            }
            case BS: listener.onBackspace(); break;
            case SPACE: listener.onSpace(); break;
            case ENTER: listener.onEnter(); break;
            case TELEX: listener.onToggleTelex(); break;
            case SHIFT: {
                long now = SystemClock.uptimeMillis();
                if (shift == 2) shift = 0;
                else if (shift == 1 && now - lastShiftTap < 350) shift = 2;
                else shift = shift == 0 ? 1 : 0;
                lastShiftTap = now;
                invalidate();
                break;
            }
            case SYM: setPage((pageIdx + 1) % 3); break;
        }
    }

    // ---------- điều khiển bằng phím mũi tên (tùy chọn) ----------
    /** Trả về true nếu phím đã được xử lý. */
    public boolean dpadKey(int keyCode, boolean down) {
        boolean mine = keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER;
        if (!mine) return false;
        if (!down) return true;
        if (!laidOut) return true;
        if (!dpadActive || focus < 0 || focus >= flat.size()) {
            dpadActive = true;
            focus = defaultFocus();
            invalidate();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            fire(flat.get(focus));
            invalidate();
            return true;
        }
        int nf = neighbour(keyCode);
        if (nf >= 0) focus = nf;
        invalidate();
        return true;
    }

    private int defaultFocus() {
        for (int i = 0; i < flat.size(); i++) if (flat.get(i).type == CHAR && flat.get(i).ch == 'g') return i;
        for (int i = 0; i < flat.size(); i++) if (flat.get(i).type == CHAR) return i;
        return 0;
    }

    private int neighbour(int keyCode) {
        Key cur = flat.get(focus);
        float cx = (cur.l + cur.r) / 2, cy = (cur.t + cur.b) / 2;
        float rowH = cur.b - cur.t;
        int best = -1;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < flat.size(); i++) {
            if (i == focus) continue;
            Key k = flat.get(i);
            float kx = (k.l + k.r) / 2, ky = (k.t + k.b) / 2;
            float dx = kx - cx, dy = ky - cy, score;
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (Math.abs(dy) > rowH / 2 || dx >= 0) continue;
                    score = -dx; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (Math.abs(dy) > rowH / 2 || dx <= 0) continue;
                    score = dx; break;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (dy > -rowH / 2) continue;
                    score = -dy * 4 + Math.abs(dx); break;
                default:
                    if (dy < rowH / 2) continue;
                    score = dy * 4 + Math.abs(dx);
            }
            if (score < bestScore) { bestScore = score; best = i; }
        }
        return best;
    }
}
