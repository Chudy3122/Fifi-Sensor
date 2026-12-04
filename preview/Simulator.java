package pl.fifisensor.dash;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Symulator na PC: prawdziwy Renderer, VehicleData i Perf, zmyslone auto. Mysz = palec. */
public class Simulator extends JPanel implements Ui.Host {
    private static final double[] RATIO = {4.783, 3.102, 1.984, 1.371, 1, 0.87, 0.775};
    private static final String[] MODES = {"Jazda", "Zimny silnik", "Przegrzanie", "Postój", "Brak danych", "Przejazd M3"};

    private final VehicleData data = new VehicleData();
    private final Ui ui;
    private int mode;
    private float downX;
    private long downAt;

    private double v;          // m/s
    private double accel, throttle, brake;
    private int gear;          // 0..6
    private double wait = 2;
    private boolean braking;
    private double oil = 96;

    Simulator() {
        ui = new Ui(data, new Renderer(font("dash"), font("num"), icons()), this, "", "");
        setPreferredSize(new Dimension(1200, 720));
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                downX = e.getX() * 800f / getWidth();
                downAt = e.getWhen();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                float x = e.getX() * 800f / getWidth();
                ui.touch(x, e.getY() * 480f / getHeight(), x - downX, e.getWhen() - downAt >= 800,
                        System.currentTimeMillis());
            }
        };
        addMouseListener(m);
    }

    static Bitmap[] icons() {
        try {
            Bitmap[] b = new Bitmap[3];
            String[] n = {"gear", "logo", "emblem"};
            for (int i = 0; i < 3; i++) b[i] = new Bitmap(ImageIO.read(new File("assets/app/" + n[i] + ".png")));
            return b;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static Typeface font(String n) {
        try {
            return new Typeface(Font.createFont(Font.TRUETYPE_FONT, new File("assets/fonts/" + n + ".ttf")));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    void setMode(int m) {
        mode = m;
        v = accel = throttle = brake = 0;
        gear = 0;
        wait = 2;
        braking = false;
        oil = m == 1 ? 38 : m == 2 ? 133 : 96;
        if (m < 5) ui.screen = Ui.DASH;
        data.resetPairing();
    }

    /** Krok symulacji auta. */
    void step(double dt) {
        if (mode == 5) {
            pull(dt);
            return;
        }
        boolean drive = mode <= 2;
        if (!drive || wait > 0) {
            v = accel = throttle = 0;
            brake = 30;
            gear = 0;
            wait -= dt;
            return;
        }
        double limit = mode == 1 ? 80 : 205;
        double rpm = rpm();
        if (braking) {
            accel = -7;
            throttle = 0;
            brake = 55;
            while (gear > 0 && rpm() < 2200) gear--;
            if (v < 0.4) {
                braking = false;
                wait = 3;
            }
        } else {
            throttle = mode == 1 ? 45 : 100;
            brake = 0;
            double shift = mode == 1 ? 3900 : 7300;
            if (rpm > shift && gear < 6) gear++;
            accel = Math.min(6.2, (power(rpm()) * throttle / 100 / Math.max(v, 1)
                    - (156 + 3.63 * v + 0.305 * v * v)) / (1800 * 1.11));
            if (v * 3.6 > limit) braking = true;
        }
        v = Math.max(0, v + accel * dt);
    }

    /** Hamownia: M3, spokojnie 2600 obr., gaz do odciecia, hamowanie i od nowa. */
    private void pull(double dt) {
        gear = 2;
        double cruise = 2600 / (60 / (2 * Math.PI * 0.329) * RATIO[2] * 3.133);
        if (wait > 0) {
            wait -= dt;
            v = cruise;
            accel = brake = 0;
            throttle = 22;
        } else if (braking) {
            accel = -6;
            throttle = 0;
            brake = 45;
            if (v <= cruise) {
                braking = false;
                wait = 4;
            }
        } else {
            throttle = 100;
            brake = 0;
            accel = (power(rpm()) / Math.max(v, 1) - (156 + 3.63 * v + 0.305 * v * v)) / (1800 * 1.11);
            if (rpm() > 7480) braking = true;
        }
        v = Math.max(0, v + accel * dt);
    }

    private double rpm() {
        double r = v * 60 / (2 * Math.PI * 0.329) * RATIO[gear] * 3.133;
        return Math.max(r, throttle > 0 && gear == 0 ? 1800 : 700);
    }

    /** Moc na kolach dla momentu zblizonego do seryjnego VQ37VHR (365 Nm przy 5200). */
    static double power(double rpm) {
        double x = (rpm - 5200) / 5200;
        return 0.85 * 365 * (1 - 0.72 * x * x) * rpm * Math.PI / 30;
    }

    /** Paczka danych jak z InTouch, w tej samej kolejnosci. */
    void feed(long now) {
        if (mode == 4) return;
        double r = rpm();
        double tq = braking ? -35 : throttle == 0 ? 25 : power(r) / 0.85 / (r * Math.PI / 30) * throttle / 100;
        int g = mode == 3 ? 1 : v < 0.3 ? 4 : 16 + gear;
        double lat = v > 8 ? (mode == 5 ? 0.08 : gear == 2 ? 0.12 : 0.75) * Math.sin(now / 1900.0) : 0;
        Object[][] s = {{12, tq, "EFFECTIVE_TORQUE"}, {13, r, "ENGINE_RPM"},
            {14, mode == 1 ? 48.0 : mode == 2 ? 104.0 : 91.0, "ENGINE_COOLANT_TEMPERATURE"},
            {15, oil, "ENGINE_OIL_TEMPERATURE"}, {17, v * 3.6, "VEHICLE_SPEED"}, {18, 412.0, "DISTANCE_TO_EMPTY"},
            {20, lat, "TRANSVERSAL_ACCELERATION"}, {21, accel / 9.81, "LONGITUDINAL_ACCELERATION"},
            {22, (double) g, "GEAR_POSITION"}, {23, throttle, "ACCELERATOR_PEDAL_POSITION"},
            {19, Math.max(15, power(r) / 0.85 * throttle / 100 / 1000 * 0.3 / 0.745 / 0.06), "FUEL_CONSUMPTION_FINE"},
            {24, brake, "BRAKE_PEDAL_POSITION"}, {25, lat * 260, "STEERING_ANGLE"}, {32, tq * r, "ENGINE_POWER"},
            {36, 33.25, "TIRE_PRESSURE_DATA_FR"}, {37, 33.5, "TIRE_PRESSURE_DATA_FL"},
            {38, mode == 2 ? 27.0 : 32.75, "TIRE_PRESSURE_DATA_RR"}, {39, 33.0, "TIRE_PRESSURE_DATA_RL"}};
        for (Object[] e : s) {
            data.setName((Integer) e[0], "VS_ID_" + e[2]);
            data.record((Integer) e[0], ((Double) e[1]).floatValue(), now);
        }
    }

    void draw(Graphics2D g, long now) {
        Canvas c = new Canvas(g);
        ui.renderer.drawStatic(c, ui.staticKind());
        ui.draw(c, now);
    }

    @Override
    public void saveConfig(String s) { }

    @Override
    public void savePerf() { }

    @Override
    public void saveText(String k, String v) { }

    @Override
    public String loadText(String k) { return ""; }

    @Override
    public void startProbe() { }

    @Override
    public String[] systemInfo() {
        return new String[] {"FifiSensor 0.12, symulator", "W aucie: wersja systemu, sieć, porty, czujniki spoza listy."};
    }

    @Override
    public String uninstall() { return "W aucie otworzy okno systemu"; }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D k = (Graphics2D) g.create();
        k.scale(getWidth() / 800.0, getHeight() / 480.0);
        draw(k, System.currentTimeMillis());
        k.dispose();
    }

    public static void main(String[] a) throws Exception {
        final Simulator s = new Simulator();
        if (a.length > 0) {                    // autotest bez okna
            long t = 1000;
            float top = 0;
            s.ui.touch(310 + 100, 20, 0, false, t);
            s.ui.screen = Ui.TIMES;
            s.ui.touch(640, 430, 0, false, t);
            for (int i = 0; i < 1200; i++, t += 50) {
                s.step(0.05);
                if (i % 10 == 0) s.feed(t);
                if (i % 5 == 0) s.ui.refresh(t);
                top = Math.max(top, s.ui.frame.speed);
            }
            if (top < 150 || s.ui.perf.best[0] <= 0) throw new AssertionError(top + " " + s.ui.perf.best[0] + " " + s.ui.perf.hint);
            s.ui.screen = Ui.DYNO;
            s.setMode(5);
            for (int k = 0; k < 3; k++) {
                s.ui.touch(640, 440, 0, false, t);
                for (int i = 0; i < 900; i++, t += 50) {
                    s.step(0.05);
                    if (i % 10 == 0) s.feed(t);
                    if (i % 5 == 0) s.ui.refresh(t);
                }
            }
            if (s.ui.perf.runs.size() != 3) throw new AssertionError("przejazdy " + s.ui.perf.runs.size() + " " + s.ui.perf.fail + " " + s.ui.perf.hint);
            Perf.Run q = s.ui.shownRun();
            double err = q.y(2, q.peak(2)) * 1000 / power(q.rpm[q.peak(2)]) - 1;
            if (Math.abs(err) > 0.08) throw new AssertionError("moc " + err);
            BufferedImage im = new BufferedImage(800, 480, BufferedImage.TYPE_INT_RGB);
            s.draw(im.createGraphics(), t);
            ImageIO.write(im, "png", new File("build/preview/symulator.png"));
            System.out.println("OK: symulator");
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() { window(s); }
        });
    }

    private static void window(final Simulator s) {
        JFrame f = new JFrame("FifiSensor 0.12 - symulator (dane zmyślone)");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel bar = new JPanel();
        bar.setBackground(new Color(0x2A2C34));
        for (int i = 0; i < MODES.length; i++) {
            final int m = i;
            JButton b = new JButton(MODES[i]);
            b.addActionListener(e -> s.setMode(m));
            bar.add(b);
        }
        JButton k = new JButton("Kolor");
        k.addActionListener(e -> {
            Settings.change(Settings.THEME, 1, s.ui.config);
            s.ui.renderer.setStyle(s.ui.config);
        });
        bar.add(k);
        JButton p = new JButton("Ekran");
        p.addActionListener(e -> s.ui.screen = s.ui.screen == Ui.DASH ? Ui.TRIP : s.ui.screen == Ui.TRIP ? Ui.TIMES : s.ui.screen == Ui.TIMES ? Ui.DYNO : Ui.DASH);
        bar.add(p);
        JLabel tip = new JLabel("   Zębatka działa na postoju");
        tip.setForeground(Color.WHITE);
        bar.add(tip);
        f.add(s, BorderLayout.CENTER);
        f.add(bar, BorderLayout.SOUTH);
        f.pack();
        f.setLocationRelativeTo(null);
        f.setVisible(true);
        f.toFront();
        final int[] n = {0};
        final long[] prev = {System.currentTimeMillis()};
        new Timer(50, e -> {
            long now = System.currentTimeMillis();
            s.step(Math.min(0.2, (now - prev[0]) / 1000.0));
            prev[0] = now;
            if (n[0] % 10 == 0) s.feed(now);
            if (n[0] % 5 == 0) s.ui.refresh(now);
            else s.ui.poll(now);
            n[0]++;
            s.repaint();
        }).start();
    }
}
