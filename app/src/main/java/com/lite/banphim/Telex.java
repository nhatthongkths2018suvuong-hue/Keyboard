package com.lite.banphim;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Bộ gõ Telex (port từ inject.js của app YouTube, bổ sung chữ HOA).
 * Chỉ làm việc trên MỘT TỪ (chuỗi chữ cái liền nhau ngay trước con trỏ).
 */
public final class Telex {
    private static final char CIRC = '\u0302', BREVE = '\u0306', HORN = '\u031B', STROKE = '-';
    private static final String VOW = "aeiouy";

    private static final class U {
        char c;      // chữ cái gốc, viết thường
        char m;      // dấu mũ/móc/trăng, STROKE = gạch ngang chữ đ, 0 = không
        boolean up;  // viết hoa
        U(char c, char m, boolean up) { this.c = c; this.m = m; this.up = up; }
    }

    private static final class P {
        final ArrayList<U> u = new ArrayList<U>();
        char tone;
    }

    private Telex() {}

    private static char toneOf(char ch) {
        switch (ch) {
            case 's': return '\u0301';
            case 'f': return '\u0300';
            case 'r': return '\u0309';
            case 'x': return '\u0303';
            case 'j': return '\u0323';
            default: return 0;
        }
    }

    private static boolean isV(U x) { return VOW.indexOf(x.c) >= 0; }

    private static P parse(String w) {
        String d = Normalizer.normalize(w, Normalizer.Form.NFD);
        P p = new P();
        for (int i = 0; i < d.length(); i++) {
            char ch = d.charAt(i);
            if ((ch >= 0x300 && ch <= 0x36F) || ch == 0x31B) {
                if (ch == CIRC || ch == BREVE || ch == HORN) {
                    if (!p.u.isEmpty()) p.u.get(p.u.size() - 1).m = ch;
                } else {
                    p.tone = ch;
                }
            } else if (ch == '\u0111') {
                p.u.add(new U('d', STROKE, false));
            } else if (ch == '\u0110') {
                p.u.add(new U('d', STROKE, true));
            } else {
                char lo = Character.toLowerCase(ch);
                p.u.add(new U(lo, (char) 0, lo != ch));
            }
        }
        return p;
    }

    /** Vị trí đặt dấu thanh (kiểu mới: hoà, thuý). */
    private static int placeTone(P p) {
        ArrayList<U> u = p.u;
        int n = u.size();
        int[] idx = new int[n];
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (!isV(u.get(i))) continue;
            if (u.get(i).c == 'u' && i > 0 && u.get(i - 1).c == 'q') continue;
            if (u.get(i).c == 'i' && i > 0 && u.get(i - 1).c == 'g' && i + 1 < n && isV(u.get(i + 1))) continue;
            idx[k++] = i;
        }
        if (k == 0) return -1;
        int last = -1;
        for (int j = 0; j < k; j++) {
            U x = u.get(idx[j]);
            if (x.m != 0 && x.m != STROKE) last = idx[j];
        }
        if (last >= 0) return last;
        if (k == 1) return idx[0];
        if (k == 2) {
            boolean trailing = idx[1] < n - 1;
            String pair = "" + u.get(idx[0]).c + u.get(idx[1]).c;
            return (trailing || pair.equals("oa") || pair.equals("oe") || pair.equals("uy")) ? idx[1] : idx[0];
        }
        return idx[1];
    }

    private static String render(P p) {
        int ti = p.tone != 0 ? placeTone(p) : -1;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < p.u.size(); i++) {
            U x = p.u.get(i);
            if (x.c == 'd' && x.m == STROKE) { out.append(x.up ? '\u0110' : '\u0111'); continue; }
            String s = "" + x.c + ((x.m != 0 && x.m != STROKE) ? String.valueOf(x.m) : "");
            if (i == ti) s += p.tone;
            s = Normalizer.normalize(s, Normalizer.Form.NFC);
            if (x.up) s = s.toUpperCase(Locale.ENGLISH);
            out.append(s);
        }
        return out.toString();
    }

    /** Từ vừa được tạo bởi một phím "w" đứng riêng (w -> ư). Dùng để bấm w lần nữa ra lại chữ "w". */
    private static String standalone = null;

    public static void reset() { standalone = null; }

    /**
     * Thêm chữ cái chIn vào cuối từ word (chỉ gồm chữ cái, có thể rỗng) theo quy tắc Telex.
     * Hỗ trợ bỏ dấu tự do: "tan" + "a" -> "tân", "tan" + "w" -> "tăn", "dan" + "d" -> "đan".
     * Trả về từ mới thay thế hoàn toàn từ cũ.
     */
    public static String add(String word, char chIn) {
        String sw = standalone;
        standalone = null;
        char ch = Character.toLowerCase(chIn);
        boolean up = ch != chIn;
        P p = parse(word);
        ArrayList<U> u = p.u;
        int n = u.size();
        U last = n > 0 ? u.get(n - 1) : null;

        // dấu thanh: s f r x j (z: xóa dấu)
        char tn = toneOf(ch);
        if (tn != 0 || ch == 'z') {
            boolean hasV = false;
            for (int i = 0; i < n; i++) if (isV(u.get(i))) hasV = true;
            if (!hasV) return word + chIn;
            if (ch == 'z') {
                if (p.tone != 0) { p.tone = 0; return render(p); }
                return word + chIn;
            }
            if (p.tone == tn) { p.tone = 0; return render(p) + chIn; } // bấm lần nữa: hủy dấu
            p.tone = tn;
            return render(p);
        }
        // aa -> â, ee -> ê, oo -> ô (và bỏ dấu tự do: tan + a -> tân)
        if (ch == 'a' || ch == 'e' || ch == 'o') {
            if (last != null && last.c == ch) {
                if (last.m == 0) { last.m = CIRC; return render(p); }
                if (last.m == CIRC) { last.m = 0; return render(p) + chIn; }
            }
            for (int j = n - 1; j >= 0; j--) {
                U x = u.get(j);
                if (!isV(x)) continue;          // bỏ qua phụ âm đuôi
                if (x.c == ch && x.m == 0) { x.m = CIRC; return render(p); }
                break;                          // chỉ xét nguyên âm cuối cùng của từ
            }
        }
        // dd -> đ (và dan + d -> đan)
        if (ch == 'd') {
            if (last != null && last.c == 'd') {
                if (last.m == 0) { last.m = STROKE; return render(p); }
                if (last.m == STROKE) { last.m = 0; return render(p) + chIn; }
            }
            if (n >= 2 && u.get(0).c == 'd' && u.get(0).m == 0) { u.get(0).m = STROKE; return render(p); }
        }
        // w: aw -> ă, ow -> ơ, uw -> ư, uow -> ươ; w đứng riêng -> ư; ww -> w
        if (ch == 'w') {
            if (sw != null && sw.equals(word) && word.length() > 0) {
                return word.substring(0, word.length() - 1) + chIn;
            }
            int j = -1;
            for (int i = n - 1; i >= 0; i--) if (isV(u.get(i))) { j = i; break; }
            if (j >= 0) {
                U x = u.get(j);
                U prev = j > 0 ? u.get(j - 1) : null;
                if (x.m == 0) {
                    if (x.c == 'o') {
                        if (prev != null && prev.c == 'u' && prev.m == 0) prev.m = HORN;
                        x.m = HORN;
                        return render(p);
                    }
                    if (x.c == 'a') { x.m = BREVE; return render(p); }
                    if (x.c == 'u') { x.m = HORN; return render(p); }
                } else if (x.m == HORN || x.m == BREVE) {
                    x.m = 0;
                    if (x.c == 'o' && prev != null && prev.c == 'u' && prev.m == HORN) prev.m = 0;
                    return render(p) + chIn;
                }
            }
            u.add(new U('u', HORN, up));
            String r = render(p);
            standalone = r;
            return r;
        }
        u.add(new U(ch, (char) 0, up));
        return render(p);
    }
}
