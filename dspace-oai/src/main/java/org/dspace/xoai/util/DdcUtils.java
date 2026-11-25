package org.dspace.xoai.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DdcUtils {

    /**
     * Default constructor
     */
    private DdcUtils() { }

    /**
     * Extract three-digit DDC numbers from a given string.
     * The Method returns an empty list if the input is null or no number is found.
     *
     * @param ddcString
     * @return List of ddc numbers as Strings
     */
    public static List<String> extractDdcNumbers(String ddcString) {
        if (ddcString == null) {
            return List.of();
        }
        Pattern pattern = Pattern.compile("\\d{3}");
        Matcher matcher = pattern.matcher(ddcString);
        List<String> numbers = new ArrayList<>();
        while (matcher.find()) {
            numbers.add(matcher.group());
        }
        return numbers;
    }
}
