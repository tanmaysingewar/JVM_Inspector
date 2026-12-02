package com.jvminspector.cli;

import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.TypeConversionException;

import java.time.Duration;
import java.util.regex.Pattern;

public class DurationConverter implements ITypeConverter<Duration> {

    private static final Pattern FORMAT =
            Pattern.compile("([0-9]+)(ms|s|m)");

    @Override
    public Duration convert(String value) {
        var matcher = FORMAT.matcher(value);

        if (!matcher.matches()) {
            throw new TypeConversionException(
                    "Use a positive duration such as 500ms, 2s, or 1m."
            );
        }

        try {
            long amount = Long.parseLong(matcher.group(1));

            Duration duration = switch (matcher.group(2)) {
                case "ms" -> Duration.ofMillis(amount);
                case "s" -> Duration.ofSeconds(amount);
                case "m" -> Duration.ofMinutes(amount);
                default -> throw new IllegalArgumentException();
            };

            if (duration.isZero()) {
                throw new TypeConversionException(
                        "Interval must be greater than zero."
                );
            }

            duration.toNanos();
            return duration;

        } catch (NumberFormatException | ArithmeticException exception) {
            throw new TypeConversionException("Interval is too large.");
        }
    }
}