package pl.fifisensor.dash;

/** Jedna klatka danych dla ekranu. NaN = brak danych. */
final class Frame {
    float rpm = Float.NaN, speed = Float.NaN, coolant = Float.NaN, oil = Float.NaN;
    float torque = Float.NaN, powerKw = Float.NaN, gLat = Float.NaN, gLon = Float.NaN;
    float throttle = Float.NaN, brake = Float.NaN, range = Float.NaN, steer = Float.NaN;
    static final int SECT = 24, TRAIL = 16;
    /** Najwieksze przeciazenie w kazdym z kierunkow. */
    final float[] gEnv = new float[SECT];
    final float[] trailX = new float[TRAIL], trailY = new float[TRAIL];
    int trailN;
    /** Trasa od odpalenia. */
    float instL100 = Float.NaN, lph = Float.NaN, avgL100 = Float.NaN, avgKmh = Float.NaN;
    float tripKm, tripL, maxKmh;
    long tripMs;
    int gearsLearned;
    /** FL, FR, RL, RR w barach */
    final float[] tyre = {Float.NaN, Float.NaN, Float.NaN, Float.NaN};
    String gear = "--";
    boolean rpmEstimated;
    float rpmPeak, powerPeak, torquePeak, gPeak;
    /** Trwa (ponowne) laczenie z czujnikami auta. */
    boolean linking;
    boolean anyData, oilIsCold, coldOverRev, oilIsWarm, oilIsHot, coolantIsCold, coolantIsWarm, coolantIsHot;

    static boolean ok(float v) { return !Float.isNaN(v); }
}
