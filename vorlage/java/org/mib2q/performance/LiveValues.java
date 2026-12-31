// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Die letzten DSI-Werte aus DSICarVehicleStates: high()/mid() werden aus dem eigenen Haken in den Rueckruf gerufen (nicht Teil dieser Vorlage).
 * Nur Felder setzen: die Rueckrufe kommen viele Male je Sekunde, hier wird nichts angelegt.
 * Jeder Wert bleibt stehen, bis das Auto einen neuen meldet; noch nie gemeldet = NaN ("--" auf der Seite).
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

import org.dsi.ifc.carvehiclestates.DynamicVehicleInfoHighFrequent;
import org.dsi.ifc.carvehiclestates.DynamicVehicleInfoMidFrequent;

final class LiveValues {

    /* Plaetze */
    static final int SPEED = 0, RPM = 1, GEAR = 2, BOOST = 3, GEAROIL = 4, PEDAL = 5, BRAKE = 6, WHEEL = 7, TORQUE = 8, POWER = 9, VOLTAGE = 10,
            ACC_LON = 11, ACC_LAT = 12;
    static final int COUNT = 13;

    private static final float[] VALUE = new float[COUNT];

    static {
        reset();
    }

    private LiveValues() {}

    static void reset() {
        for (int i = 0; i < COUNT; i++) {
            VALUE[i] = Float.NaN;
        }
    }

    /** Ein Wert ausserhalb der Grenzen gilt als "nicht gemeldet". */
    static void set(int i, float v, float min, float max) {
        if (v == 0f && (i == TORQUE || i == POWER) && VALUE[i] != VALUE[i]) {
            return;                                           /* Leistung/Drehmoment: 0 vor dem ersten echten Wert = nicht geliefert */
        }
        VALUE[i] = v >= min && v <= max ? v : Float.NaN;      /* NaN faellt durch beide Vergleiche */
    }

    static float get(int i) {
        return VALUE[i];
    }

    static void high(DynamicVehicleInfoHighFrequent d) {
        set(SPEED, d.vehicleSpeed == null ? Float.NaN : d.vehicleSpeed.speedValue, 0f, 450f);
        set(RPM, d.engineSpeed, 0f, 12000f);
        set(BOOST, d.absChargingAirPressure, 0f, 10f);
        set(PEDAL, d.acceleratorPosition & 0xff, 0f, 200f);
        set(BRAKE, d.brakePressure, -5f, 400f);
        set(WHEEL, d.wheelAngle, -100000f, 100000f);
        set(TORQUE, d.currentTorque, -2000f, 3000f);
        set(POWER, d.currentOutputPower, -1000f, 2000f);
        set(ACC_LON, d.longitudinalAcceleration, -50f, 50f);
        set(ACC_LAT, d.lateralAcceleration * GForce.G, -50f, 50f);   /* quer kommt schon in g, laengs in m/s2 */
        GForce.sample(VALUE[ACC_LON], VALUE[ACC_LAT]);    /* Hoechstwerte */
        FsSettings.sample(VALUE[BOOST], Float.NaN);
    }

    static void mid(DynamicVehicleInfoMidFrequent d) {
        set(GEAR, d.currentGear, -1f, 20f);
        set(GEAROIL, d.gearboxOilTemperature, -40f, 200f);    /* -58 = "keine Angabe" */
        set(VOLTAGE, d.batteryVoltage, 1f, 40f);
        FsSettings.sample(Float.NaN, VALUE[GEAROIL]);
    }
}
