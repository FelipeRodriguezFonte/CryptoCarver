package com.cryptocarver.service;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The words of the reports in the language of the interface. A report mixes what the program says with the data of
 * whoever uses it, and only the first is translated: a deciphered "Odd" has to go on being "Odd".
 */
public final class ReportWords {
    public static final String PREFIX = "report.text.";
    private static final UiText.Dictionary WORDS = new UiText.Dictionary(PREFIX) {
        /** A part agrees with what the translation says of it: "integridad: No válida". */
        @Override
        String part(String value, String before, I18nService i18n) {
            return agreeing(localize(value, i18n), before.replaceFirst("(?s).*[,;(·]\\s*", ""));
        }
    };

    /** Names of what the user brought or the operation recovered: their value is never translated. */
    private static final Set<String> DATA = Set.of("plaintext", "text", "data", "info", "decoded", "content", "ascii", "utf-8",
            "subject", "issuer", "input", "output", "decrypted", "decrypted text", "decrypted data", "username", "user name",
            "alias", "label", "component", "payload", "claim", "original", "tweak", "context", "value", "name", "user ids",
            "input col", "output col", "preview", "analysis directory", "attempt log", "file");

    /** Their value is a list of words of the program. */
    private static final Set<String> LISTS = Set.of("Key usage", "Extended key usage");

    /** Feminine in Spanish without looking like it, or looking like it without being. */
    private static final Set<String> MASCULINE = Set.of("día", "esquema", "sistema", "criptograma", "sobre", "ancla", "mapa");

    /** Written in capitals in every language. */
    private static final Set<String> ABBREVIATIONS = Set.of("HKDF", "PBKDF", "HMAC", "CMAC", "DUKPT", "IPEK", "APDU", "ARQC", "ARPC",
            "ECDH", "ECDSA", "EDDSA", "JOSE", "COSE", "CBOR", "ASN", "TDES", "AES", "RSA", "KCV", "IBM", "ICSF", "PKCS", "PKIX",
            "OCSP", "XML", "SOAP", "JSON", "MAGTEK", "ANSI", "EMV", "CMS", "CSR", "CRL", "VISA", "BER", "TLV", "DSA", "KEK", "BDK",
            "SPKI", "UDK", "IMK", "ISO", "DKPT", "PADES", "CADES", "XADES", "SCRYPT", "FPE", "CVV", "PVV", "CAVV", "HCE", "MAC", "CSA", "ETSI", "DCQL", "MDL", "SCA");

    private ReportWords() { }

    /** A heading or the name of a value. */
    public static String name(String name) {
        Matcher field = NUMBERED.matcher(name);
        if (field.matches()) return field.group(1) + WORDS.localize(field.group(2));
        String found = WORDS.localize(name);
        // Many of them are also the label of a field, which ends in a colon.
        if (found.equals(name)) found = UiText.localize(name);
        if (found.equals(name)) found = UiText.localize(name + ":").replaceFirst(":$", "");
        return agreeing(found, "");
    }

    /** A field and its number: "F002 Primary account number". */
    private static final Pattern NUMBERED = Pattern.compile("(F\\d{3} )(.+)");

    public static String value(String name, String value) {
        // "0200 — ISO 8583:1987; financial message; request; acquirer": each part goes by itself.
        if ("MTI".equals(name)) return Arrays.stream(value.split("; ")).map(WORDS::localize).collect(Collectors.joining("; "));
        // "Info" is what a derivation takes; "INFO", how much a message matters.
        boolean data = DATA.contains(name.toLowerCase(Locale.ROOT)) && !"INFO".equals(name);
        if (value.length() > 300 || data && !OWN.matcher(value).matches()) return value;
        String[] span = value.split(" to ");
        if (span.length == 2 && WHEN.matcher(span[0]).matches() && WHEN.matcher(span[1]).matches()) {
            return I18nService.getInstance().text("report.span", span[0], span[1]);
        }
        String found = WORDS.localize(value);
        if (found.equals(value) && LISTS.contains(name)) {
            String said = Arrays.stream(value.split(", ")).map(WORDS::localize).map(ReportWords::lower).collect(Collectors.joining(", "));
            return said.equals(value.toLowerCase(Locale.ROOT)) ? value : said.substring(0, 1).toUpperCase(Locale.ROOT) + said.substring(1);
        }
        Matcher coded = CODED.matcher(value);
        if (found.equals(value) && coded.matches()) {
            return coded.group(1) != null ? coded.group(1) + agreeing(WORDS.localize(coded.group(2)), "")
                    : coded.group(3) + agreeing(WORDS.localize(coded.group(4)), "") + ")";
        }
        return agreeing(found, name(name));
    }

    /** Only the first of a list opens with a capital, except what is an abbreviation. */
    private static String lower(String text) {
        return text.matches("\\p{Lu}\\p{Ll}.*") ? text.substring(0, 1).toLowerCase(Locale.ROOT) + text.substring(1) : text;
    }

    /** What the program says under a name that is otherwise of data. */
    private static final Pattern OWN = Pattern.compile("(?:IN)?VALID Dates.*|Content present \\(\\w+\\)|Detached content missing|\\d+ (?:bytes|characters)");

    /** A code and what it stands for: "B0 (Base Derivation Key (BDK))", "E — encrypt only"; or a step and what it lacks. */
    private static final Pattern CODED = Pattern.compile("(\\w{1,4} — |\\[[\\w -]+] )(.+)|(\\w{1,4} \\()(.+)\\)");

    private static final Pattern WHEN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}.*|\\p{Lu}\\p{Ll}{2} \\p{Lu}\\p{Ll}{2} \\d{2} .* \\d{4}");

    /** "Válido|Válida": the one that goes with the name it is said of, or the first when it is said of nothing. */
    private static String agreeing(String text, String name) {
        int second = text.indexOf('|');
        if (second < 1 || second != text.lastIndexOf('|') || text.charAt(second - 1) == ' ') return text;
        String noun = name.toLowerCase(Locale.ROOT).split("[\\s(]")[0].replaceFirst("s$", "");
        boolean feminine = noun.matches(".*(?:a|ón|dad|ud)") && !MASCULINE.contains(noun);
        return feminine ? text.substring(second + 1) : text.substring(0, second);
    }

    public static String sentence(String text) {
        String found = WORDS.localize(text);
        if (found.equals(text)) found = UiText.localize(text);
        Matcher cited = CLAUSE.matcher(text);
        if (found.equals(text) && cited.matches()) found = cited.group(1) + ": " + WORDS.localize(cited.group(2));
        return agreeing(found, "");
    }

    /** The clause of the standard that a finding quotes: "TS12 5.2 The Key Binding JWT…", "GEN-6.6.1-05 The…". */
    private static final Pattern CLAUSE = Pattern.compile("((?:TS12|OpenID4VP)(?: [\\d.]+)?|\\p{Lu}{3}-[\\d.]+-\\d{2}) (.+)");

    public static boolean isAbbreviation(String word) { return ABBREVIATIONS.contains(word); }
}
