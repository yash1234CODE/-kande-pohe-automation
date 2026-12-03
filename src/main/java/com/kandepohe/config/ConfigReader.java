package com.kandepohe.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Reads config.properties. A -Dkey=value system property overrides the file. */
public final class ConfigReader {

    private static final Properties PROPS = new Properties();

    static {
        try (InputStream in = ConfigReader.class.getClassLoader().getResourceAsStream("config.properties")) {
            if (in == null) {
                throw new IllegalStateException("config.properties not found in src/main/resources");
            }
            PROPS.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read config.properties", e);
        }
    }

    private ConfigReader() { }

    /** Returns the value, or "" if the key is missing. */
    public static String get(String key) {
        String value = System.getProperty(key, PROPS.getProperty(key, ""));
        return value == null ? "" : value.trim();
    }

    public static boolean getBool(String key) {
        return Boolean.parseBoolean(get(key));
    }

    public static int getInt(String key) {
        String value = get(key);
        return value.isEmpty() ? 15 : Integer.parseInt(value);
    }
}
