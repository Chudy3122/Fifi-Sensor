package pl.fifisensor.dash;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * Caly wyglad na siatce 800x480, styl wyscigowy. Drogie rzeczy (karbon, gradienty, panele) ida
 * raz do bitmapy tla; na zywo rysujemy tylko gotowe sciezki i teksty. Wylacznie API 10.
 */
final class Renderer {
    static final int W = 800, H = 480;
    static final int S_DASH = 0, S_TIMES = 1, S_SET = 2, S_DYNO = 3, S_TRIP = 4;

    static final int BG = 0xFF07080A, TRACK = 0xFF23272E, LINE = 0xFF3B424D;
    static final int LABEL = 0xFF97A0AE, VALUE = 0xFFF6F8FA;
    static final int COLD = 0xFF3FA9FF, OK = 0xFF2BE38B, AMBER = 0xFFFFB020, RED = 0xFFFF2D3F;

    static final String[] THEME = {"CZERWONY", "NIEBIESKI", "FIOLETOWY", "ŻÓŁTY", "ZIELONY"};
    private static final int[] ACCENTS = {0xFFFF3347, 0xFF2F7BFF, 0xFFA855FF, 0xFFFFE81A, 0xFF4DFF5E};

    static final float RPM_MAX = 8000f;
    /** Dolna krawedz czesci odswiezanej szybko (obrotomierz). */
    static final int FAST_BOTTOM = 162;

    static final int HIT_NONE = 0, HIT_OIL = 1, HIT_STATUS = 2, HIT_RING = 3, HIT_TRIP = 4, HIT_TIMES = 5, HIT_DYNO = 6;

    private static final int SEG = 40, TILE_SEG = 18;
    private static final float BX0 = 208f, BX1 = 772f, BASE = 130f;
    private static final float GX = 100f, GY = 278f, GR = 72f;
    private static final float HX = 336f, HY = 252f, HR = 66f;

    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Typeface label, digits;
    /** Zebatka, logo, sam znak. */
    private final Bitmap[] icons;
    private final RectF box = new RectF();
    private final Path[] seg = new Path[SEG];
    final Path tmp = new Path();
    private Shader glow;
    private final int[] segColor = new int[SEG];
    int accent = ACCENTS[0];
    private int theme;
    int red = 7500;
    private String style;
    final PerfView perfView = new PerfView(this);
    private Config cfg = new Config();
    /** Kolor zimna na pasku i krzywej momentu; jasniejszy, gdy akcent tez jest niebieski. */
    int cold = COLD;

    Renderer(Typeface label, Typeface digits, Bitmap[] icons) {
        this.icons = icons;
        this.label = label;
        this.digits = digits;
        fill.setStyle(Paint.Style.FILL);
        shade.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        float step = (BX1 - BX0) / SEG;
        for (int i = 0; i < SEG; i++) {
            float x = BX0 + i * step, w = step - 3f;
            float h0 = bladeHeight(i), h1 = bladeHeight(i + 0.8f);
            seg[i] = poly(x, BASE, x + h0 * 0.22f, BASE - h0, x + w + h1 * 0.22f, BASE - h1, x + w, BASE);
        }
        setStyle(cfg);
    }

    /** true, gdy trzeba przerysowac tlo. */
    boolean setStyle(Config c) {
        String key = c.theme + "/" + c.redline + "/" + c.speedUnit + "/" + c.pressUnit;
        cfg = c;
        if (key.equals(style)) return false;
        style = key;
        theme = c.theme;
        red = c.redline;
        accent = ACCENTS[theme];
        cold = theme == 1 ? 0xFFA8F0FF : COLD;
        glow = new LinearGradient(0, 26, 0, BASE + 22, 0x00FFFFFF, 0x2CFFFFFF, Shader.TileMode.CLAMP);
        for (int i = 0; i < SEG; i++) segColor[i] = rpmColor(i * 200);
        return true;
    }

    /** Stala skala obrotow, niezalezna od motywu: bialy, zielony, zolty, pomaranczowy, czerwony. */
    int rpmColor(float rpm) {
        float[] at = {1000, 0.42f * red, 0.68f * red, 0.86f * red, red - 150};
        int[] c = {0xFFFFFFFF, 0xFF2EE86B, 0xFFFFE21F, 0xFFFF8A1C, 0xFFFF2233};
        if (rpm <= at[0]) return c[0];
        for (int i = 1; i < at.length; i++) {
            if (rpm < at[i]) return mix(c[i - 1], c[i], (rpm - at[i - 1]) / (at[i] - at[i - 1]));
        }
        return c[4];
    }

    private static float bladeHeight(float i) { return 28f + 74f * (float) Math.pow(i / SEG, 1.4); }

    static int hit(float x, float y) {
        if (x < 205 && y < 52) return HIT_STATUS;
        if (y < FAST_BOTTOM) return HIT_RING;
        if (x > 552 && y >= FAST_BOTTOM && y < 266) return HIT_OIL;
        if (x >= 254 && x < 546 && y >= 166 && y < 368) return HIT_TIMES;
        if (y >= 376 && x < 400) return HIT_DYNO;
        if (y >= 376 && x >= 598) return HIT_TRIP;
        return HIT_NONE;
    }

    static boolean hitGear(float x, float y) {
        return x >= 720 && y >= 430;
    }

    // --- ustawienia
    static final int SENSOR_ROWS = 14;

    /** 0.. dzialy, TABS.length = powrot, -1 nic. */
    static int hitTab(float y) {
        if (y >= 404) return Settings.TABS.length;
        int t = (int) ((y - 14) / 55);
        return y >= 14 && t < Settings.TABS.length ? t : -1;
    }

    static int hitRow(float y) {
        int r = (int) ((y - 46) / 53);
        return y >= 46 && y - 46 - r * 53 < 49 ? r : -1;
    }

    /** Ktora z n opcji lezy pod palcem albo -1. */
    static int hitOption(float x, int n) {
        int i = (int) ((x - OX) / (OW / n));
        return x >= OX && i < n ? i : -1;
    }

    private static final float OX = 486, OW = 290;

    /** -1 minus, 1 plus, 2 srodek, 0 poza. */
    static int hitSide(float x) { return x < 480 ? 0 : x < 558 ? -1 : x < 706 ? 2 : 1; }

    /** 0 wstecz, 1 dalej, 2 kasuj min/maks, -1 nic. */
    static int hitSensorButton(float x, float y) {
        if (y < 424) return -1;
        return x >= 210 && x < 300 ? 0 : x >= 310 && x < 400 ? 1 : x >= 580 ? 2 : -1;
    }

    // ================================================================ tlo (raz)

    void drawStatic(Canvas c, int screen) {
        carbon(c);
        if (screen == S_DASH) staticDash(c);
        else if (screen == S_TIMES) perfView.staticTimes(c);
        else if (screen == S_DYNO) perfView.staticDyno(c);
        else if (screen == S_TRIP) perfView.staticTrip(c);
        else staticSettings(c);
    }

    private void carbon(Canvas c) {
        c.drawColor(BG);
        int s = 5;
        for (int j = 0; j * s < H; j++) {
            for (int i = 0; i * s < W; i++) {
                int k = (i + j) & 3;
                if (k > 1) continue;
                fill.setColor(k == 0 ? 0xFF14171B : 0xFF0E1013);
                c.drawRect(i * s, j * s, i * s + s - 1, j * s + s, fill);
            }
        }
        shade.setShader(new LinearGradient(0, 0, W, H, new int[] {0x22FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x14FFFFFF},
                new float[] {0f, 0.32f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, shade);
        shade.setShader(new RadialGradient(400, 230, 520, new int[] {0x00000000, 0x33000000, 0xCC000000},
                new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, shade);
    }

    private void staticDash(Canvas c) {
        panel(c, 8, 8, 792, 158, 18);
        panel(c, 8, 166, 246, 368, 18);
        panel(c, 254, 166, 546, 368, 18);
        panel(c, 554, 166, 792, 264, 14);
        panel(c, 554, 270, 792, 368, 14);
        panel(c, 8, 376, 200, 472, 14);
        panel(c, 206, 376, 398, 472, 14);
        panel(c, 404, 376, 592, 472, 14);
        panel(c, 598, 376, 792, 472, 14);

        t(c, "OBR/MIN", 26, 148, 17, LABEL, Paint.Align.LEFT);
        t(c, "x1000", 194, 150, 14, LABEL, Paint.Align.RIGHT);
        for (int i = 0; i < SEG; i++) {
            fill.setColor(mix(segColor[i], 0xFF0C0E11, 0.84f));
            c.drawPath(seg[i], fill);
        }
        fill.setColor(LINE);
        c.drawRect(BX0, BASE + 2, BX1 + 4, BASE + 3.5f, fill);
        for (int k = 0; k <= 8; k++) {
            t(c, String.valueOf(k), bx(k * 1000), 151, 18, k * 1000 >= red ? RED : k * 1000 >= red - 1100 ? AMBER : VALUE, Paint.Align.CENTER);
        }

        // przeciazenia
        t(c, "PRZECIĄŻENIE", 26, 190, 17, LABEL, Paint.Align.LEFT);
        shade.setShader(new RadialGradient(GX, GY, GR + 8, new int[] {0xFF252B33, 0xFF0C0E11},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(GX, GY, GR + 6, shade);
        stroke.setColor(0xFF525B68);
        stroke.setStrokeWidth(2f);
        c.drawCircle(GX, GY, GR + 6, stroke);
        stroke.setStrokeWidth(1f);
        for (int i = 1; i <= 3; i++) {
            stroke.setColor(i == 2 ? 0xFF4A525E : LINE);
            c.drawCircle(GX, GY, GR * i / 3f, stroke);
        }
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * i / 12;
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a), in = i % 6 == 0 ? 0 : GR - 5;
            stroke.setColor(i % 6 == 0 ? LINE : 0xFF6A7482);
            c.drawLine(GX + cs * in, GY + sn * in, GX + cs * GR, GY + sn * GR, stroke);
        }
        t(c, "HAM", GX, GY - GR + 13, 13, LABEL, Paint.Align.CENTER);
        t(c, "GAZ", GX, GY + GR - 4, 13, LABEL, Paint.Align.CENTER);
        t(c, "MAKS", 234, 304, 15, LABEL, Paint.Align.RIGHT);

        // bieg w metalowej ramce
        shade.setShader(new RadialGradient(HX, HY, 130, (accent & 0x00FFFFFF) | 0x30000000,
                accent & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(256, 168, 470, 350, shade);
        hex(c, HR + 7, new LinearGradient(HX, HY - HR, HX, HY + HR, new int[] {0xFFB9C1CC, 0xFF3A414B, 0xFF878F9B},
                null, Shader.TileMode.CLAMP));
        hex(c, HR + 3, new LinearGradient(HX, HY - HR, HX, HY + HR, 0xFF0A0B0D, 0xFF20252C, Shader.TileMode.CLAMP));
        hex(c, HR - 3, new LinearGradient(HX, HY - HR, HX, HY + HR, 0xFF262C34, 0xFF090A0C, Shader.TileMode.CLAMP));
        stroke.setColor(accent);
        stroke.setStrokeWidth(2f);
        hexPath(HR - 3);
        c.drawPath(tmp, stroke);
        t(c, "BIEG", HX, HY + 51, 14, LABEL, Paint.Align.CENTER);
        t(c, cfg.speedName(), 532, 284, 20, LABEL, Paint.Align.RIGHT);
        t(c, "CZASY", 512, 192, 15, accent, Paint.Align.RIGHT);
        chevron(c, 517, 192, 15);

        // skret kierownicy
        t(c, "SKRĘT", 270, 355, 14, LABEL, Paint.Align.LEFT);
        for (int i = 0; i <= 26; i++) {
            float x = 322 + i * 6.2f;
            fill.setColor(i == 13 ? VALUE : TRACK);
            c.drawPath(poly(x + 2, 344, x + 6, 344, x + 4, 356, x, 356), fill);
        }

        t(c, "OLEJ", 598, 190, 18, LABEL, Paint.Align.LEFT);
        t(c, "PŁYN", 598, 294, 18, LABEL, Paint.Align.LEFT);
        tileTrack(c, 570, 248, 206);
        tileTrack(c, 570, 352, 206);
        go(c, "MOC ECU", 24, 398);
        go(c, "MOMENT ECU", 222, 398);
        tileTrack(c, 24, 456, 160);
        tileTrack(c, 222, 456, 160);

        t(c, "OPONY", 420, 398, 17, LABEL, Paint.Align.LEFT);
        t(c, cfg.pressName(), 576, 398, 15, LABEL, Paint.Align.RIGHT);
        car(c, 498, 428);
        go(c, "SPALANIE", 614, 398);
        gearIcon(c, 756, 451);
    }

    private void car(Canvas c, float x, float y) {
        Path p = new Path();
        p.moveTo(x - 11, y - 34);
        p.lineTo(x + 11, y - 34);
        p.lineTo(x + 18, y - 24);
        p.lineTo(x + 18, y + 26);
        p.lineTo(x + 13, y + 36);
        p.lineTo(x - 13, y + 36);
        p.lineTo(x - 18, y + 26);
        p.lineTo(x - 18, y - 24);
        p.close();
        shade.setShader(new LinearGradient(x - 18, 0, x + 18, 0, new int[] {0xFF1B1F25, 0xFF4B535F, 0xFF1B1F25},
                null, Shader.TileMode.CLAMP));
        c.drawPath(p, shade);
        stroke.setColor(0xFF77818F);
        stroke.setStrokeWidth(1.5f);
        c.drawPath(p, stroke);
        fill.setColor(0xFF0A0C0F);
        c.drawPath(poly(x - 12, y - 8, x + 12, y - 8, x + 14, y - 17, x - 14, y - 17), fill);
        c.drawPath(poly(x - 11, y + 18, x + 11, y + 18, x + 13, y + 26, x - 13, y + 26), fill);
        for (int i = 0; i < 4; i++) {
            float wx = i % 2 == 0 ? x - 23 : x + 18, wy = i < 2 ? y - 25 : y + 11;
            fill.setColor(0xFF8C95A2);
            c.drawRect(wx, wy, wx + 5, wy + 16, fill);
        }
    }

    private void hex(Canvas c, float r, Shader s) {
        hexPath(r);
        shade.setShader(s);
        c.drawPath(tmp, shade);
    }

    private void hexPath(float r) {
        tmp.reset();
        float k = r * 0.42f;
        tmp.moveTo(HX - r + k, HY - r);
        tmp.lineTo(HX + r, HY - r);
        tmp.lineTo(HX + r, HY + r - k);
        tmp.lineTo(HX + r - k, HY + r);
        tmp.lineTo(HX - r, HY + r);
        tmp.lineTo(HX - r, HY - r + k);
        tmp.close();
    }

    private void tileTrack(Canvas c, float x, float y, float w) {
        fill.setColor(TRACK);
        float s = w / TILE_SEG;
        for (int i = 0; i < TILE_SEG; i++) c.drawPath(cell(x + i * s, y, s - 2.5f), fill);
    }

    private Path cell(float x, float y, float w) {
        tmp.reset();
        tmp.moveTo(x + 4, y - 4);
        tmp.lineTo(x + w + 4, y - 4);
        tmp.lineTo(x + w, y + 6);
        tmp.lineTo(x, y + 6);
        tmp.close();
        return tmp;
    }

    /** Panel ze scietymi rogami, gradientem i akcentem. */
    void panel(Canvas c, float l, float top, float r, float b, float cut) {
        Path p = poly(l + cut, top, r, top, r, b - cut, r - cut, b, l, b, l, top + cut);
        shade.setShader(new LinearGradient(0, top, 0, b, new int[] {0xF0262B33, 0xF0131619, 0xF00B0D10},
                new float[] {0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(p, shade);
        stroke.setColor(0xFF39404A);
        stroke.setStrokeWidth(1.5f);
        c.drawPath(p, stroke);
        stroke.setColor(0x40FFFFFF);
        stroke.setStrokeWidth(1f);
        c.drawLine(l + cut, top + 1.5f, r - 2, top + 1.5f, stroke);
        fill.setColor(accent);
        c.drawPath(poly(l + cut, top - 1, l + cut + 44, top - 1, l + cut + 40, top + 3, l + cut - 4, top + 3), fill);
        c.drawPath(poly(r - cut + 1, b + 1, r + 1, b - cut + 1, r + 1, b - cut + 6, r - cut + 6, b + 1), fill);
    }

    // ============================================================== na zywo

    /** shown: wygladzone obroty paska; liczba zawsze pokazuje prawdziwa probke. now: do migania. */
    void drawLive(Canvas c, Frame f, Config cfg, float shown, long now) { drawLive(c, f, cfg, shown, now, false); }

    void drawLive(Canvas c, Frame f, Config cfg, float shown, long now, boolean bladeOnly) {
        drawStatus(c, f, 26, 36);
        drawBlade(c, f, cfg, shown, now);
        if (bladeOnly) {                       // klatka animacji: reszta ekranu sie nie zmienia
            drawAlarm(c, f, cfg, now);
            return;
        }
        drawG(c, f);

        int gc = f.rpm >= red ? RED : VALUE;
        d(c, f.gear, HX - 3, HY + 30, f.gear.length() > 1 ? 70 : 92, gc, Paint.Align.CENTER);
        df(c, Frame.ok(f.speed) ? num(cfg.speed(f.speed)) : "--", 534, 260, 68, 120, VALUE, Paint.Align.RIGHT);
        if (Frame.ok(f.steer)) {
            int n = Math.round(Math.max(-1f, Math.min(1f, f.steer / 500f)) * 13);
            fill.setColor(accent);
            for (int i = Math.min(0, n); i <= Math.max(0, n); i++) {
                float x = 322 + (13 + i) * 6.2f;
                tmp.reset();
                tmp.moveTo(x + 2, 344);
                tmp.lineTo(x + 6, 344);
                tmp.lineTo(x + 4, 356);
                tmp.lineTo(x, 356);
                tmp.close();
                c.drawPath(tmp, fill);
            }
            t(c, num(f.steer) + "°", 534, 356, 17, VALUE, Paint.Align.RIGHT);
        }

        temp(c, f.oil, 166, f.oilIsHot ? 2 : f.oilIsWarm ? 3 : f.oilIsCold ? 0 : 1, 150f, true, now);
        temp(c, f.coolant, 270, f.coolantIsHot ? 2 : f.coolantIsWarm ? 3 : f.coolantIsCold ? 0 : 1, 130f, false, now);
        power(c, cfg.power(f.powerKw), cfg.powerName(), 8, cfg.power(294.2f), cfg.power(f.powerPeak));
        power(c, cfg.torque(f.torque), cfg.torqueName(), 206, cfg.torque(450f), cfg.torque(f.torquePeak));

        for (int i = 0; i < 4; i++) {
            float p = f.tyre[i];
            boolean bad = p < cfg.tyreLow / 10f - 0.001f || p > cfg.tyreHigh / 10f + 0.001f, left = i % 2 == 0;
            df(c, Frame.ok(p) ? cfg.pressText(p) : "--", left ? 468 : 528, i < 2 ? 426 : 460, 25, 50,
                    bad ? RED : Frame.ok(p) ? VALUE : LABEL, left ? Paint.Align.RIGHT : Paint.Align.LEFT);
            if (bad) {
                fill.setColor(RED);
                float wx = left ? 475 : 516, wy = i < 2 ? 403 : 439;
                c.drawRect(wx, wy, wx + 5, wy + 16, fill);
            }
        }
        boolean moving = Frame.ok(f.instL100);
        df(c, moving ? one(f.instL100) : Frame.ok(f.lph) ? one(f.lph) : "--", 708, 440, 36, 96,
                moving || Frame.ok(f.lph) ? VALUE : LABEL, Paint.Align.RIGHT);
        t(c, moving ? "l/100" : "l/h", 776, 398, 15, LABEL, Paint.Align.RIGHT);
        t(c, "śr. " + (Frame.ok(f.avgL100) ? one(f.avgL100) : "--") + "   " + one(cfg.speed(f.tripKm)) + (cfg.speedUnit == 0 ? " km" : " mi"),
                614, 464, 15, LABEL, Paint.Align.LEFT);
        drawAlarm(c, f, cfg, now);
        for (int i = 0; i < 4; i++) {          // ktory ekran, mozna przesuwac palcem
            fill.setColor(i == 0 ? accent : 0xFF59616D);
            c.drawCircle(382 + i * 12, 476, 3f, fill);
        }
    }

    void drawStatus(Canvas c, Frame f, float x, float y) {
        String st;
        int sc;
        if (!f.anyData && f.linking) { st = "ŁĄCZENIE Z AUTEM"; sc = AMBER; }
        else if (!f.anyData) { st = "BRAK DANYCH"; sc = RED; }
        else if (f.oilIsHot || f.coolantIsHot) { st = "ZWOLNIJ"; sc = RED; }
        else if (f.oilIsWarm || f.coolantIsWarm) { st = "WYSOKA TEMP."; sc = AMBER; }
        else if (!Frame.ok(f.oil)) { st = "BRAK T. OLEJU"; sc = AMBER; }
        else if (f.oilIsCold) { st = "ROZGRZEWANIE"; sc = COLD; }
        else { st = "GOTOWY"; sc = OK; }
        fill.setColor((sc & 0x00FFFFFF) | 0x40000000);
        c.drawCircle(x + 10, y - 7, 11, fill);
        fill.setColor(sc);
        c.drawCircle(x + 10, y - 7, 6, fill);
        t(c, st, x + 27, y, 20, VALUE, Paint.Align.LEFT);
    }

    private void drawBlade(Canvas c, Frame f, Config cfg, float shown, long now) {
        boolean ok = Frame.ok(f.rpm);
        if (shown > 0) {
            float x = bx(Math.min(shown, RPM_MAX));
            if (cfg.light == 0) {
                shade.setShader(glow);
                c.drawRect(BX0, 26, x, BASE + 2, shade);
            }
            float pos = Math.min(SEG, shown / 200f);
            int n = (int) pos;
            for (int i = 0; i < n; i++) {
                int r = i * 200;
                int col = f.oilIsCold && r >= cfg.coldRpm ? COLD : segColor[i];
                fill.setColor(col);
                c.drawPath(seg[i], fill);
            }
            if (n < SEG && pos - n > 0.05f) {  // czesciowo zapalony segment: plynny ruch
                fill.setColor((f.oilIsCold && n * 200 >= cfg.coldRpm ? COLD : segColor[n]) & 0x00FFFFFF
                        | (int) (255 * (pos - n)) << 24);
                c.drawPath(seg[n], fill);
            }
            if (n > 0 && cfg.light == 0) {     // jasna krawedz prowadzaca
                stroke.setColor(VALUE);
                stroke.setStrokeWidth(2.5f);
                c.drawPath(seg[n - 1], stroke);
            }
        }
        if (f.rpmPeak > 0) marker(c, Math.min(f.rpmPeak, RPM_MAX), VALUE);
        if (f.oilIsCold) marker(c, cfg.coldRpm, cold);
        int col = !ok ? LABEL : f.coldOverRev ? COLD : f.rpm >= red ? RED : f.rpm >= red - 1100 ? AMBER : VALUE;
        float shownNum = cfg.smooth > 0 && shown > 0 ? Math.round(shown / 10f) * 10f : f.rpm;
        df(c, ok ? num(shownNum) : "--", 192, 118, 66, 170, col, Paint.Align.RIGHT);
        if (f.rpmEstimated) t(c, "SZAC.", 94, 148, 15, AMBER, Paint.Align.LEFT);
    }

    private void marker(Canvas c, float rpm, int color) {
        float x = bx(rpm), h = bladeHeight(rpm / 200f), top = BASE - h - 3, tx = x + h * 0.22f;
        stroke.setColor(color);
        stroke.setStrokeWidth(2.5f);
        c.drawLine(x, BASE + 3, tx, top, stroke);
        fill.setColor(color);
        tmp.reset();
        tmp.moveTo(tx - 7, top - 8);
        tmp.lineTo(tx + 8, top - 8);
        tmp.lineTo(tx, top + 2);
        tmp.close();
        c.drawPath(tmp, fill);
    }

    private void drawG(Canvas c, Frame f) {
        boolean ok = Frame.ok(f.gLat) && Frame.ok(f.gLon);
        tmp.reset();
        boolean any = false;
        for (int i = 0; i < Frame.SECT; i++) {
            float r = Math.min(1.5f, f.gEnv[i]) / 1.5f * GR;
            if (r > 2) any = true;
            double a = 2 * Math.PI * i / Frame.SECT;
            float x = GX + (float) Math.cos(a) * Math.max(r, 2), y = GY + (float) Math.sin(a) * Math.max(r, 2);
            if (i == 0) tmp.moveTo(x, y);
            else tmp.lineTo(x, y);
        }
        tmp.close();
        if (any && cfg.light == 0) {
            fill.setColor((accent & 0x00FFFFFF) | 0x2E000000);
            c.drawPath(tmp, fill);
            stroke.setColor((accent & 0x00FFFFFF) | 0xB0000000);
            stroke.setStrokeWidth(1.5f);
            c.drawPath(tmp, stroke);
        }
        for (int i = 1; i < f.trailN && cfg.light == 0; i++) {   // slad ostatnich sekund, najstarszy najslabszy
            stroke.setColor((0x00FFFFFF) | ((30 + 190 * i / Frame.TRAIL) << 24));
            stroke.setStrokeWidth(1f + 3f * i / Frame.TRAIL);
            c.drawLine(gx(f.trailX[i - 1]), gy(f.trailY[i - 1]), gx(f.trailX[i]), gy(f.trailY[i]), stroke);
        }
        float tot = (float) Math.sqrt(f.gLat * f.gLat + f.gLon * f.gLon);
        int col = tot >= 0.95f ? RED : tot >= 0.6f ? AMBER : accent;
        if (ok) {
            float s = tot > 1.5f ? 1.5f / tot : 1f, x = gx(f.gLat * s), y = gy(f.gLon * s);
            fill.setColor((col & 0x00FFFFFF) | 0x50000000);
            c.drawCircle(x, y, 13, fill);
            fill.setColor(col);
            c.drawCircle(x, y, 7, fill);
            fill.setColor(VALUE);
            c.drawCircle(x, y, 2.5f, fill);
        }
        d(c, ok ? two(tot) : "--", 236, 246, 26, ok ? col : LABEL, Paint.Align.RIGHT);
        t(c, "g", 234, 266, 18, LABEL, Paint.Align.RIGHT);
        d(c, two(f.gPeak), 235, 330, 24, VALUE, Paint.Align.RIGHT);
    }

    private static float gx(float g) { return GX + Math.max(-1.5f, Math.min(1.5f, g)) / 1.5f * GR; }

    private static float gy(float g) { return GY + Math.max(-1.5f, Math.min(1.5f, g)) / 1.5f * GR; }

    /** state: 0 zimno, 1 dobrze, 2 goraco, 3 wysoka */
    private void temp(Canvas c, float v, float top, int state, float max, boolean oil, long now) {
        boolean ok = Frame.ok(v);
        int col = !ok ? LABEL : state == 2 ? RED : state == 3 ? AMBER : state == 0 ? COLD : OK;
        if (ok && state != 1) {
            int a = state == 2 && (now / 300) % 2 == 0 ? 0x66000000 : 0x2E000000;
            panelPath(554, top, 792, top + 98, 14);
            fill.setColor((col & 0x00FFFFFF) | a);
            c.drawPath(tmp, fill);
            stroke.setColor(col);
            stroke.setStrokeWidth(2f);
            c.drawPath(tmp, stroke);
        }
        icon(c, 581, top + 19, oil, col);
        if (ok && state != 1) t(c, oil ? "OLEJ" : "PŁYN", 598, top + 24, 18, VALUE, Paint.Align.LEFT);
        if (ok) {
            String s = state == 2 ? "GORĄCY" : state == 3 ? "WYSOKA" : state == 0 ? "ZIMNY" : "OK";
            float w = state == 1 ? 34 : 70;
            tmp.reset();
            tmp.moveTo(574, top + 48);
            tmp.lineTo(574 + w, top + 48);
            tmp.lineTo(568 + w, top + 68);
            tmp.lineTo(568, top + 68);
            tmp.close();
            fill.setColor(col);
            c.drawPath(tmp, fill);
            t(c, s, 571 + w / 2, top + 64, 16, 0xFF07080A, Paint.Align.CENTER);
        }
        df(c, ok ? num(cfg.temp(v)) : "--", 750, top + 66, 56, 100, ok ? VALUE : LABEL, Paint.Align.RIGHT);
        t(c, cfg.tempName(), 780, top + 64, 19, LABEL, Paint.Align.RIGHT);
        cells(c, 570, top + 82, 206, v / max, col);
    }

    private void icon(Canvas c, float x, float y, boolean oil, int col) {
        fill.setColor(col);
        if (oil) {                             // kropla
            tmp.reset();
            tmp.moveTo(x, y - 10);
            tmp.quadTo(x + 9, y + 1, x + 7, y + 5);
            tmp.quadTo(x + 4, y + 10, x, y + 10);
            tmp.quadTo(x - 4, y + 10, x - 7, y + 5);
            tmp.quadTo(x - 9, y + 1, x, y - 10);
            tmp.close();
            c.drawPath(tmp, fill);
        } else {                               // termometr w cieczy
            c.drawRect(x - 2, y - 10, x + 2, y + 2, fill);
            c.drawCircle(x, y + 4, 4.5f, fill);
            c.drawRect(x + 2, y - 8, x + 6, y - 6, fill);
            c.drawRect(x + 2, y - 4, x + 6, y - 2, fill);
            stroke.setColor(col);
            stroke.setStrokeWidth(2f);
            c.drawLine(x - 10, y + 6, x - 5, y + 9, stroke);
            c.drawLine(x + 5, y + 9, x + 10, y + 6, stroke);
        }
    }

    /** Obrazek wysrodkowany w punkcie, z zachowaniem proporcji. */
    private void image(Canvas c, Bitmap b, float x, float y, float w) {
        if (b == null) return;
        float h = w * b.getHeight() / b.getWidth();
        box.set(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
        c.drawBitmap(b, null, box, bitmapPaint);
    }

    private void cells(Canvas c, float x, float y, float w, float k, int color) {
        if (!(k > 0f)) return;
        float s = w / TILE_SEG;
        int n = Math.min(TILE_SEG, Math.round(k * TILE_SEG));
        for (int i = 0; i < n; i++) {
            fill.setColor(mix(color, 0xFF000000, 0.45f * (1f - (i + 1f) / n)));
            c.drawPath(cell(x + i * s, y, s - 2.5f), fill);
        }
    }

    private void power(Canvas c, float v, String unit, float l, float max, float peak) {
        boolean ok = Frame.ok(v);
        t(c, "maks " + num(peak), l + 182, 398, 15, accent, Paint.Align.RIGHT);
        df(c, ok ? num(v) : "--", l + 148, 443, 46, 128, ok ? VALUE : LABEL, Paint.Align.RIGHT);
        t(c, unit, l + 180, 442, 18, LABEL, Paint.Align.RIGHT);
        cells(c, l + 16, 456, 160, v / max, accent);
        if (peak > 0) {
            float x = l + 16 + 160 * Math.min(1f, peak / max);
            stroke.setColor(VALUE);
            stroke.setStrokeWidth(3f);
            c.drawLine(x + 4, 450, x, 464, stroke);
        }
    }

    private void pedal(Canvas c, float y, float v, int color) {
        if (!(v > 0f)) return;
        float x = 660 + 120 * Math.min(100f, v) / 100f;
        tmp.reset();
        tmp.moveTo(660, y);
        tmp.lineTo(x, y);
        tmp.lineTo(x - 6, y + 14);
        tmp.lineTo(654, y + 14);
        tmp.close();
        fill.setColor(color);
        c.drawPath(tmp, fill);
    }

    /** Alarm zaslania dolny rzad, a nie bieg i predkosc. */
    void drawAlarm(Canvas c, Frame f, Config cfg, long now) {
        if (cfg.banner == 0) return;
        String a, b;
        int bg, fg;
        if (f.coldOverRev) {
            a = "ZMNIEJSZ OBROTY";
            b = "zimny olej, limit " + cfg.coldRpm;
            bg = COLD;
            fg = 0xFF07080A;
        } else if (f.oilIsHot || f.coolantIsHot) {
            a = f.oilIsHot ? "OLEJ ZA GORĄCY" : "PŁYN ZA GORĄCY";
            b = num(cfg.temp(f.oilIsHot ? f.oil : f.coolant)) + " " + cfg.tempName() + ", odpuść gaz";
            bg = RED;
            fg = 0xFFFFFFFF;
        } else {
            return;
        }
        stroke.setColor((now / 300) % 2 == 0 ? bg : (bg & 0x00FFFFFF) | 0x70000000);
        stroke.setStrokeWidth(6f);
        c.drawRect(3, 3, 797, 477, stroke);
        panelPath(8, 374, 792, 473, 20);
        fill.setColor(bg);
        c.drawPath(tmp, fill);
        fill.setColor(0x30000000);
        for (int i = 0; i < 4; i++) {          // pasy ostrzegawcze po bokach
            for (int s = 0; s < 2; s++) {
                float x = (s == 0 ? 40 : 668) + i * 22;
                tmp.reset();
                tmp.moveTo(x + 14, 384);
                tmp.lineTo(x + 25, 384);
                tmp.lineTo(x + 5, 466);
                tmp.lineTo(x - 6, 466);
                tmp.close();
                c.drawPath(tmp, fill);
            }
        }
        d(c, a, 400, 425, 38, fg, Paint.Align.CENTER);
        t(c, b, 400, 456, 25, fg, Paint.Align.CENTER);
    }

    // ============================================================ inne ekrany

    private void staticSettings(Canvas c) {
        shade.setShader(new RadialGradient(500, 60, 420, (accent & 0x00FFFFFF) | 0x26000000, accent & 0x00FFFFFF,
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, shade);
        panel(c, 8, 8, 192, 472, 16);
        panel(c, 200, 8, 792, 472, 18);
        t(c, "Autor: Mateusz \"Chudy\" Chudaś", 776, 33, 16, LABEL, Paint.Align.RIGHT);
        image(c, icons[2], 566, 27, 54);
    }

    /** Plytka jak panele zegarow: gradient, ostre rogi, jasna krawedz. */
    void plate(Canvas c, float l, float top, float r, float b, float cut, int hi, int lo, int edge) {
        panelPath(l, top, r, b, cut);
        shade.setShader(new LinearGradient(0, top, 0, b, hi, lo, Shader.TileMode.CLAMP));
        c.drawPath(tmp, shade);
        stroke.setColor(edge);
        stroke.setStrokeWidth(1.5f);
        c.drawPath(tmp, stroke);
        stroke.setColor(0x38FFFFFF);
        stroke.setStrokeWidth(1f);
        c.drawLine(l + cut, top + 1.5f, r - 2, top + 1.5f, stroke);
    }

    /** Wybrana opcja: kolor motywu z metalicznym przejsciem i poswiata. */
    void litPlate(Canvas c, float l, float top, float r, float b, float cut, int col) {
        panelPath(l, top, r, b, cut);
        stroke.setColor((col & 0x00FFFFFF) | 0x50000000);
        stroke.setStrokeWidth(6f);
        c.drawPath(tmp, stroke);
        plate(c, l, top, r, b, cut, mix(col, 0xFFFFFFFF, 0.22f), mix(col, 0xFF000000, 0.35f), mix(col, 0xFFFFFFFF, 0.45f));
    }

    void drawSettings(Canvas c, Ui ui, long now) {
        for (int i = 0; i < Settings.TABS.length; i++) {
            float y = 18 + i * 55;
            boolean on = i == ui.tab;
            if (on) litPlate(c, 16, y, 184, y + 46, 12, accent);
            else plate(c, 16, y, 184, y + 46, 12, 0xFF2A3038, 0xFF12151A, 0xFF3D444F);
            fill.setColor(on ? onAccent() : accent);
            tmp.reset();
            tmp.moveTo(28, y + 16);
            tmp.lineTo(33, y + 16);
            tmp.lineTo(30, y + 31);
            tmp.lineTo(25, y + 31);
            tmp.close();
            c.drawPath(tmp, fill);
            tf(c, Settings.TABS[i], 40, y + 31, 21, 136, on ? onAccent() : VALUE, Paint.Align.LEFT);
        }
        button(c, 16, 412, 184, 462, "< POWRÓT", 23);
        d(c, Settings.TABS[ui.tab], 220, 35, 22, accent, Paint.Align.LEFT);
        if (ui.tab == Settings.TAB_SENSORS) {
            drawSensors(c, ui, now);
        } else if (ui.tab == Settings.TAB_INFO) {
            drawInfo(c, ui);
        } else {
            int[] items = Settings.ITEMS[ui.tab];
            for (int i = 0; i < items.length; i++) drawRow(c, ui, items[i], 46 + i * 53);
        }
    }

    /** Pierwsza strona z logo, dalej same wyniki testu. */
    private void drawInfo(Canvas c, Ui ui) {
        String[] s = ui.info();
        int page = ui.sensorPage, from = page == 0 ? 0 : INFO_FIRST + (page - 1) * INFO_ROWS;
        int rows = page == 0 ? INFO_FIRST : INFO_ROWS;
        float y0 = page == 0 ? 170 : 62;
        if (page == 0) image(c, icons[1], 496, 98, 178);
        for (int i = 0; i < rows && from + i < s.length; i++) {
            tf(c, s[from + i], 220, y0 + i * 18f, 16, 560, VALUE, Paint.Align.LEFT);
        }
        button(c, 214, 428, 296, 466, "<", 28);
        button(c, 314, 428, 396, 466, ">", 28);
        t(c, (page + 1) + " / " + infoPages(s.length), 412, 442, 18, LABEL, Paint.Align.LEFT);
        tf(c, section(s, from), 412, 462, 13, 176, LABEL, Paint.Align.LEFT);
        button(c, 596, 428, 778, 466, "NASTĘPNY DZIAŁ", 19);
    }

    /** Nazwa dzialu, w ktorym zaczyna sie strona. */
    static String section(String[] s, int from) {
        for (int i = Math.min(from, s.length - 1); i >= 0; i--) {
            if (s[i].startsWith("---")) {
                String n = s[i].substring(3).trim();
                int p = n.indexOf(" (");
                return p > 0 ? n.substring(0, p) : n;
            }
        }
        return "Połączenie z autem";
    }

    static int infoPageOf(int line) { return line < INFO_FIRST ? 0 : 1 + (line - INFO_FIRST) / INFO_ROWS; }

    /** Strona z poczatkiem nastepnego dzialu; po ostatnim wraca na pierwsza. */
    static int nextSection(String[] s, int page) {
        for (int i = 0; i < s.length; i++) if (s[i].startsWith("---") && infoPageOf(i) > page) return infoPageOf(i);
        return 0;
    }

    static final int INFO_FIRST = 14, INFO_ROWS = 20;

    static int infoPages(int lines) {
        return 1 + Math.max(0, (lines - INFO_FIRST + INFO_ROWS - 1) / INFO_ROWS);
    }

    private void drawRow(Canvas c, Ui ui, int id, float y) {
        plate(c, 208, y, 784, y + 49, 10, 0xFF20252C, 0xFF0D0F13, 0xFF313842);
        fill.setColor(accent);
        tmp.reset();
        tmp.moveTo(216, y + 13);
        tmp.lineTo(220, y + 13);
        tmp.lineTo(217, y + 37);
        tmp.lineTo(213, y + 37);
        tmp.close();
        c.drawPath(tmp, fill);
        String hint = Settings.hint(id), v = Settings.value(id, ui.config);
        tf(c, Settings.label(id), 228, hint.length() == 0 ? y + 33 : y + 23, 22, 246, VALUE, Paint.Align.LEFT);
        tf(c, hint, 228, y + 41, 14.5f, 248, LABEL, Paint.Align.LEFT);
        if (Settings.isAction(id)) {
            boolean ask = ui.confirming(id);
            if (ask) litPlate(c, OX, y + 5, OX + OW, y + 44, 9, RED);
            else plate(c, OX, y + 5, OX + OW, y + 44, 9, 0xFF3A424E, 0xFF181B20, id == Settings.UNINSTALL ? RED : 0xFF59636F);
            t(c, ask ? "NA PEWNO? DOTKNIJ" : v, OX + OW / 2, y + 32, 21, VALUE, Paint.Align.CENTER);
            return;
        }
        String[] o = Settings.options(id);
        if (o != null) {
            float w = OW / o.length;
            for (int i = 0; i < o.length; i++) {
                float l = OX + i * w + 2, r = OX + (i + 1) * w - 2;
                boolean on = o[i].equals(v);
                int col = id == Settings.THEME ? ACCENTS[i] : accent;
                if (on) litPlate(c, l, y + 6, r, y + 43, 8, col);
                else if (id == Settings.THEME) plate(c, l, y + 6, r, y + 43, 8, mix(col, 0xFF000000, 0.45f), mix(col, 0xFF000000, 0.75f), mix(col, 0xFF000000, 0.35f));
                else plate(c, l, y + 6, r, y + 43, 8, 0xFF2C323B, 0xFF14171C, 0xFF3D444F);
                if (id != Settings.THEME) tf(c, o[i], (l + r) / 2, y + 32, 20, w - 14, on ? onAccent() : LABEL, Paint.Align.CENTER);
            }
            return;
        }
        step(c, OX, y, false);
        step(c, OX + OW - 64, y, true);
        plate(c, OX + 70, y + 5, OX + OW - 70, y + 44, 8, 0xFF07080A, 0xFF14171B, 0xFF313842);
        df(c, v, OX + OW / 2, y + 30, 23, 136, VALUE, Paint.Align.CENTER);
        float k = Settings.fraction(id, ui.config);
        for (int i = 0; i < 14; i++) {         // polozenie w zakresie
            float x = OX + 82 + i * 9.1f;
            tmp.reset();
            tmp.moveTo(x + 2, y + 35);
            tmp.lineTo(x + 8.5f, y + 35);
            tmp.lineTo(x + 6.5f, y + 40);
            tmp.lineTo(x, y + 40);
            tmp.close();
            fill.setColor(i < Math.round(k * 14) ? mix(accent, 0xFF000000, 0.45f * (1f - i / 13f)) : TRACK);
            c.drawPath(tmp, fill);
        }
    }

    private void step(Canvas c, float l, float y, boolean plus) {
        plate(c, l, y + 5, l + 64, y + 44, 9, 0xFF3A424E, 0xFF181B20, 0xFF59636F);
        fill.setColor(accent);
        c.drawRect(l + 22, y + 22.5f, l + 42, y + 26.5f, fill);
        if (plus) c.drawRect(l + 30, y + 14.5f, l + 34, y + 34.5f, fill);
    }

    private void drawSensors(Canvas c, Ui ui, long now) {
        String[] head = {"NR", "NAZWA", "WARTOŚĆ", "MIN", "MAKS", "PRÓBEK", ""};
        float[] x = {240, 250, 522, 588, 654, 712, 718};
        int total = ui.data.sensorCount();
        for (int k = 0; k < 7; k++) {
            t(c, head[k], x[k], 60, 14, LABEL, k == 1 || k == 6 ? Paint.Align.LEFT : Paint.Align.RIGHT);
        }
        if (total == 0) t(c, "System nie udostępnił żadnego czujnika auta.", 218, 110, 24, RED, Paint.Align.LEFT);
        for (int i = 0; i < SENSOR_ROWS; i++) {
            String[] s = ui.data.sensor(ui.sensorPage * SENSOR_ROWS + i, now);
            if (s == null) break;
            float y = 84 + i * 24.5f;
            if (i % 2 == 0) {
                fill.setColor(0x14FFFFFF);
                c.drawRect(210, y - 18, 784, y + 6.5f, fill);
            }
            boolean live = s[6].length() == 0 || s[6].charAt(0) == 'x';
            for (int k = 0; k < 7; k++) {
                int col = k == 2 ? (live ? accent : LABEL) : k == 6 ? AMBER : k == 1 && live ? VALUE : LABEL;
                t(c, s[k], x[k], y, k == 2 ? 19 : 16, col, k == 1 || k == 6 ? Paint.Align.LEFT : Paint.Align.RIGHT);
            }
        }
        int pages = Math.max(1, (total + SENSOR_ROWS - 1) / SENSOR_ROWS);
        button(c, 214, 428, 296, 466, "<", 28);
        button(c, 314, 428, 396, 466, ">", 28);
        t(c, (ui.sensorPage + 1) + " / " + pages + "   czujników: " + total, 412, 454, 18, LABEL, Paint.Align.LEFT);
        button(c, 596, 428, 778, 466, "KASUJ MIN/MAKS", 19);
    }

    /** Napis ze strzalka: ten kafelek otwiera inny ekran. */
    private void go(Canvas c, String s, float x, float y) {
        t(c, s, x, y, 16, LABEL, Paint.Align.LEFT);
        text.setTextSize(16);
        chevron(c, x + text.measureText(s) + 6, y, 16);
    }

    /** Podwojna strzalka >> z ostrym czubkiem, na wysokosci wielkich liter napisu (linia bazowa y). */
    private void chevron(Canvas c, float x, float y, float size) {
        float h = size * 0.68f, cy = y - h / 2, t = size * 0.2f, half = h / 2;
        fill.setColor(accent);
        for (int i = 0; i < 2; i++) {
            float l = x + i * (t + half * 0.55f);
            tmp.reset();
            tmp.moveTo(l, cy - half);
            tmp.lineTo(l + t, cy - half);
            tmp.lineTo(l + t + half * 0.8f, cy);
            tmp.lineTo(l + t, cy + half);
            tmp.lineTo(l, cy + half);
            tmp.lineTo(l + half * 0.8f, cy);
            tmp.close();
            c.drawPath(tmp, fill);
        }
    }

    /** Podpowiedz przy pierwszych uruchomieniach. */
    void drawHint(Canvas c) {
        panelPath(30, 286, 770, 470, 18);
        fill.setColor(0xF20B0D10);
        c.drawPath(tmp, fill);
        stroke.setColor(accent);
        stroke.setStrokeWidth(2.5f);
        c.drawPath(tmp, stroke);
        d(c, "WIĘCEJ EKRANÓW", 400, 326, 30, accent, Paint.Align.CENTER);
        tf(c, "Przesuń palcem w bok albo dotknij kafelka ze strzałką:", 400, 362, 22, 700, VALUE, Paint.Align.CENTER);
        tf(c, "SPALANIE  =  TRASA,   PRĘDKOŚĆ  =  CZASY,   MOC  =  HAMOWNIA", 400, 394, 21, 700, VALUE, Paint.Align.CENTER);
        tf(c, "Wyłączysz to w: zębatka > SYSTEM > Podpowiedź przy starcie", 400, 428, 18, 700, LABEL, Paint.Align.CENTER);
        tf(c, "dotknij, aby zamknąć", 400, 456, 17, 700, accent, Paint.Align.CENTER);
    }

    void drawToast(Canvas c, String s) {
        panelPath(220, 196, 580, 264, 16);
        fill.setColor(0xF2101317);
        c.drawPath(tmp, fill);
        stroke.setColor(accent);
        stroke.setStrokeWidth(2f);
        c.drawPath(tmp, stroke);
        tf(c, s, 400, 239, 27, 330, VALUE, Paint.Align.CENTER);
    }

    void drawDim(Canvas c, int pct) {
        if (pct <= 0) return;
        fill.setColor((pct * 255 / 100) << 24);
        c.drawRect(0, 0, W, H, fill);
    }

    /** Czarny napis na jasnych akcentach. */
    int onAccent() { return theme == 3 || theme == 4 ? 0xFF07080A : VALUE; }

    /** Metalowa zebatka; w kolorze motywu jest tylko poswiata. */
    void gearIcon(Canvas c, float x, float y) {
        shade.setShader(new RadialGradient(x, y, 22, (accent & 0x00FFFFFF) | 0x90000000, accent & 0x00FFFFFF,
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, 22, shade);
        if (icons[0] == null) return;
        c.drawBitmap(icons[0], null, new RectF(x - 14.5f, y - 14.5f, x + 14.5f, y + 14.5f), bitmapPaint);
    }

    // ============================================================ pomocnicze

    private static float bx(float rpm) { return BX0 + (BX1 - BX0) * rpm / RPM_MAX; }

    void button(Canvas c, float l, float top, float r, float b, String s, float size) {
        plate(c, l, top, r, b, 10, 0xFF3A424E, 0xFF181B20, 0xFF59636F);
        t(c, s, (l + r) / 2, (top + b) / 2 + size * 0.34f, size, VALUE, Paint.Align.CENTER);
    }

    void panelPath(float l, float top, float r, float b, float cut) {
        tmp.reset();
        tmp.moveTo(l + cut, top);
        tmp.lineTo(r, top);
        tmp.lineTo(r, b - cut);
        tmp.lineTo(r - cut, b);
        tmp.lineTo(l, b);
        tmp.lineTo(l, top + cut);
        tmp.close();
    }

    private static Path poly(float... p) {
        Path r = new Path();
        r.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) r.lineTo(p[i], p[i + 1]);
        r.close();
        return r;
    }

    static int mix(int a, int b, float k) {
        int r = 0xFF;
        for (int s = 16; s >= 0; s -= 8) {
            int x = (a >> s) & 255, y = (b >> s) & 255;
            r = (r << 8) | Math.round(x + (y - x) * k);
        }
        return r;
    }

    void t(Canvas c, String s, float x, float y, float size, int color, Paint.Align a) {
        text.setTypeface(label);
        put(c, s, x, y, size, color, a);
    }

    void d(Canvas c, String s, float x, float y, float size, int color, Paint.Align a) {
        text.setTypeface(digits);
        put(c, s, x, y, size, color, a);
    }

    /** Cyfry zmniejszone tak, zeby zmiescily sie w szerokosci max. */
    void df(Canvas c, String s, float x, float y, float size, float max, int color, Paint.Align a) {
        text.setTypeface(digits);
        put(c, s, x, y, fit(s, size, max), color, a);
    }

    void tf(Canvas c, String s, float x, float y, float size, float max, int color, Paint.Align a) {
        text.setTypeface(label);
        put(c, s, x, y, fit(s, size, max), color, a);
    }

    private float fit(String s, float size, float max) {
        text.setTextSize(size);
        float w = text.measureText(s);
        return w > max ? size * max / w : size;
    }

    private void put(Canvas c, String s, float x, float y, float size, int color, Paint.Align a) {
        text.setTextSize(size);
        text.setColor(color);
        text.setTextAlign(a);
        c.drawText(s, x, y, text);
    }

    static String num(float v) { return String.valueOf(Math.round(v)); }

    static String one(float v) {
        int n = Math.round(Math.abs(v) * 10);
        return n / 10 + "." + n % 10;
    }

    static String two(float v) {
        int n = Math.round(Math.abs(v) * 100);
        return n / 100 + "." + (n % 100 < 10 ? "0" : "") + n % 100;
    }
}
