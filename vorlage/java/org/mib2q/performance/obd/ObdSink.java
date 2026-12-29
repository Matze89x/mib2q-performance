// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

/**
 * Where the OBD code puts what it found. The caller implements it: put = one named value (e.g. keep it for the display), log = one line of text.
 * Java 1.2 style: no generics, no newer API.
 */
public interface ObdSink {
    void put(String name, String value);
    void log(String line);
}
