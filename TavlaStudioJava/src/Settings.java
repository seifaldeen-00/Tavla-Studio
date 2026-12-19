import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/**
 * Desktop preferences (theme, custom highlights, hints, animation, text
 * size) stored in a writable user folder, never next to the program:
 * %APPDATA%\TavlaStudio\settings.properties on Windows,
 * ~/.tavlastudio/settings.properties elsewhere.
 */
public class Settings {
    private Properties values = new Properties();
    private File file;
    private String lastError;

    public Settings() {
        String appData = System.getenv("APPDATA");
        File folder = appData != null && appData.length() > 0
            ? new File(appData, "TavlaStudio")
            : new File(System.getProperty("user.home"), ".tavlastudio");
        String override = System.getProperty("tavla.settings.dir");
        if (override != null) {
            folder = new File(override);
        }
        file = new File(folder, "settings.properties");
        try {
            InputStream in = new FileInputStream(file);
            try {
                values.load(in);
            } finally {
                in.close();
            }
        } catch (Exception missingOrUnreadable) {
            // First launch or unreadable file: defaults are used.
        }
    }

    public int getInt(String key, int fallback) {
        try {
            return Integer.parseInt(values.getProperty(key, String.valueOf(fallback)).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public boolean getBoolean(String key, boolean fallback) {
        return Boolean.parseBoolean(values.getProperty(key, String.valueOf(fallback)));
    }

    public void set(String key, Object value) {
        values.setProperty(key, String.valueOf(value));
    }

    public void remove(String key) {
        values.remove(key);
    }

    /** Writes the file; returns false (and keeps the reason) when that fails. */
    public boolean save() {
        try {
            file.getParentFile().mkdirs();
            OutputStream out = new FileOutputStream(file);
            try {
                values.store(out, "Tavla Studio settings");
            } finally {
                out.close();
            }
            lastError = null;
            return true;
        } catch (Exception e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            System.err.println("Settings not saved: " + lastError);
            return false;
        }
    }

    public String getLastError() {
        return lastError;
    }

    public String getPath() {
        return file.getAbsolutePath();
    }
}
