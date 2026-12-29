// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/*
 * Kleine Dateien (Einstellungen, Hoechstwerte, Schutz-Merker): lesen mit Groessengrenze, schreiben erst daneben, dann umbenennen.
 *
 * Java 1.2 kompatibel.
 */
final class FsFiles {

    static File dir = new File("/mnt/persist/mib2q-performance");      /* ueberlebt Neustarts; Tests setzen einen eigenen Ordner */

    private FsFiles() {}

    static File file(String name) {
        return new File(dir, name);
    }

    /** null = nicht da oder zu gross. Wirft nie. */
    static String read(String name, int maxBytes) {
        FileInputStream in = null;
        String out = null;
        try {
            File f = file(name);
            long len = f.length();
            if (len > 0 && len <= maxBytes) {
                byte[] b = new byte[(int) len];
                in = new FileInputStream(f);
                int off = 0;
                int n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) {
                    off += n;
                }
                out = new String(b, 0, off, "UTF-8");
            }
        } catch (Throwable t) {
            out = null;
        }
        close(in);
        return out;
    }

    /** Erst daneben schreiben, dann umbenennen. Wirft nie. */
    static boolean write(String name, String content) {
        FileOutputStream out = null;
        boolean ok = false;
        try {
            File f = file(name);
            File dir = f.getParentFile();
            if (dir != null) {
                dir.mkdirs();
            }
            File tmp = new File(f.getPath() + ".neu");
            out = new FileOutputStream(tmp);
            out.write(content.getBytes("UTF-8"));
            try {
                out.getFD().sync();                      /* ein harter Neustart darf den Merker nicht verlieren */
            } catch (Throwable ignored) {
                /* dann ohne */
            }
            out.close();
            out = null;
            ok = tmp.renameTo(f);
            if (!ok) {                                   /* QNX ersetzt beim Umbenennen; andere Systeme brauchen erst das Loeschen */
                f.delete();
                ok = tmp.renameTo(f);
            }
        } catch (IOException e) {
            ok = false;
        } catch (Throwable t) {
            ok = false;
        }
        try {
            if (out != null) {
                out.close();
            }
        } catch (Throwable t) {
            ok = false;
        }
        return ok;
    }

    private static void close(FileInputStream in) {
        try {
            if (in != null) {
                in.close();
            }
        } catch (Throwable t) {
            /* egal */
        }
    }
}
