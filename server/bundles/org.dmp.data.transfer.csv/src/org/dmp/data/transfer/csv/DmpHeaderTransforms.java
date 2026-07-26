/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Port of Helper.ru_translit / Helper.to_snake_case / strip.
 */
public final class DmpHeaderTransforms {

    private DmpHeaderTransforms() {
    }

    private static final Map<Character, String> RU_TRANSLIT = new HashMap<>();

    static {
        String[][] pairs = {
            {"а", "a"}, {"б", "b"}, {"в", "v"}, {"г", "g"}, {"д", "d"}, {"е", "e"}, {"ё", "e"},
            {"ж", "zh"}, {"з", "z"}, {"и", "i"}, {"й", "y"}, {"к", "k"}, {"л", "l"}, {"м", "m"},
            {"н", "n"}, {"о", "o"}, {"п", "p"}, {"р", "r"}, {"с", "s"}, {"т", "t"}, {"у", "u"},
            {"ф", "f"}, {"х", "kh"}, {"ц", "ts"}, {"ч", "ch"}, {"ш", "sh"}, {"щ", "shch"},
            {"ъ", ""}, {"ы", "y"}, {"ь", ""}, {"э", "e"}, {"ю", "yu"}, {"я", "ya"},
            {"А", "A"}, {"Б", "B"}, {"В", "V"}, {"Г", "G"}, {"Д", "D"}, {"Е", "E"}, {"Ё", "E"},
            {"Ж", "Zh"}, {"З", "Z"}, {"И", "I"}, {"Й", "Y"}, {"К", "K"}, {"Л", "L"}, {"М", "M"},
            {"Н", "N"}, {"О", "O"}, {"П", "P"}, {"Р", "R"}, {"С", "S"}, {"Т", "T"}, {"У", "U"},
            {"Ф", "F"}, {"Х", "Kh"}, {"Ц", "Ts"}, {"Ч", "Ch"}, {"Ш", "Sh"}, {"Щ", "Shch"},
            {"Ъ", ""}, {"Ы", "Y"}, {"Ь", ""}, {"Э", "E"}, {"Ю", "Yu"}, {"Я", "Ya"},
        };
        for (String[] p : pairs) {
            RU_TRANSLIT.put(p[0].charAt(0), p[1]);
        }
    }

    /**
     * Port of Helper.ru_translit, including the python `dict.get(x) or x` quirk:
     * letters mapped to an empty string ("ъ", "ь") fall back to the original char.
     */
    public static String ruTranslit(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String mapped = RU_TRANSLIT.get(c);
            if (mapped != null && !mapped.isEmpty()) {
                sb.append(mapped);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static final Pattern CAMEL_1 = Pattern.compile("(.)([A-Z][a-z]+)");
    private static final Pattern CAMEL_2 = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Pattern MULTI_UNDERSCORE = Pattern.compile("_{2,}");

    /**
     * Port of Helper.to_snake_case.
     */
    public static String toSnakeCase(String x) {
        String s1 = x
            .replace(" ", "_")
            .replace(":", "_")
            .replace("-", "_")
            .replace("=", "_")
            .replace("/", "_")
            .replace("\\", "_");
        String s2 = CAMEL_1.matcher(s1).replaceAll("$1_$2");
        String s3 = CAMEL_2.matcher(s2).replaceAll("$1_$2");
        String s4 = MULTI_UNDERSCORE.matcher(s3).replaceAll("_");
        return s4.toLowerCase(java.util.Locale.ROOT);
    }
}
