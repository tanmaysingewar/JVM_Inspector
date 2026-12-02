package com.jvminspector.terminal;

public class ProcessDescriptionFormatter {

    private static final int MAX_LENGTH = 80;

    public String format(String description) {
        if (description == null || description.isBlank()) {
            return "(name unavailable)";
        }

        String printable = description.replaceAll("\\p{Cntrl}", " ");

        if (printable.length() <= MAX_LENGTH) {
            return printable;
        }

        return printable.substring(0, MAX_LENGTH - 3) + "...";
    }
}