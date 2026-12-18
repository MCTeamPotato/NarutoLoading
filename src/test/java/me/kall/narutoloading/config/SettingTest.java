package me.kall.narutoloading.config;

import me.kall.narutoloading.config.api.Config;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingTest {
    @Test
    void readsAndWritesEncodedValues() {
        Config config = Config.builder().syncSystem(false).build();
        Setting<Integer> setting = Setting.integer("value", 7, false);

        assertEquals(7, setting.read(config));
        setting.write(config, 42);
        assertEquals(42, setting.read(config));
    }

    @Test
    void fallsBackToDefaultForInvalidNumbers() {
        Config config = Config.builder().syncSystem(false).build();
        Setting<Integer> setting = Setting.integer("value", 7, false);

        config.set("value", "not-a-number");

        assertEquals(7, setting.read(config));
    }

    @Test
    void clampsRangedValuesOnReadAndWrite() {
        Config config = Config.builder().syncSystem(false).build();
        Setting<Integer> setting = Setting.integer("value", 10, 1, 20, false);

        config.set("value", "99");
        assertEquals(20, setting.read(config));

        setting.write(config, -5);
        assertEquals(1, setting.read(config));
    }

    @Test
    void decodesMappedValues() {
        Config config = Config.builder().syncSystem(false).build();
        Setting<Mode> setting = Setting.mapped("mode", Mode.RANDOM, Mode::parse, mode -> mode.name().toLowerCase(), false);

        config.set("mode", "sequential");

        assertEquals(Mode.SEQUENTIAL, setting.read(config));
    }

    @Test
    void exposesTheSameRangeUsedForClamping() {
        Setting<Integer> integer = Setting.integer("value", 10, 1, 20, false);
        assertEquals(1, integer.minInt());
        assertEquals(20, integer.maxInt());

        Setting<Double> explicit = Setting.decimal("value", 1.0D, 0.0D, 2.0D, 0.05D, false);
        assertEquals(0.05D, explicit.stepDouble());

        Setting<Double> derived = Setting.decimal("value", 1.0D, 0.0D, 1.0D, false);
        assertEquals(0.01D, derived.stepDouble());

        Setting<String> text = Setting.text("value", "", false);
        assertEquals(false, text.hasRange());
        assertEquals(1.0D, text.stepDouble());
    }

    private enum Mode {
        RANDOM,
        SEQUENTIAL;

        private static Mode parse(String value) {
            try {
                return valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException exception) {
                return RANDOM;
            }
        }
    }
}
