package com.cryptocarver.ui;

import com.cryptocarver.service.ReportWords;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A report written as plain text, read back into what it says: headings, names with their values, remarks,
 * and what has a layout of its own. The operations go on writing text, which is what is saved and compared.
 */
final class ReportText {
    /** How something came out, for what is said with a tick, a cross or a warning. */
    enum Tone { PLAIN, GOOD, BAD, WARNING, INFO }

    sealed interface Block permits Heading, Row, Claim, Note, Layout, Field, Bit, Call { }

    record Heading(String text) implements Block { }

    /** Marked when the report itself points at it as what came out. */
    record Row(String name, String value, Tone tone, boolean marked) implements Block {
        Row(String name, String value, Tone tone) { this(name, value, tone, false); }
    }

    /** A member of a JSON object: neither its name nor its value are words of the program. */
    record Claim(String name, String value) implements Block { }

    record Note(String text, Tone tone) implements Block { }

    /** A tree, a PEM block or anything else whose blanks mean something. When it is carried, its words are not those of the program. */
    record Layout(String text, boolean carried) implements Block {
        Layout(String text) { this(text, false); }
    }

    /** From here on it is not a summary to read, and drawing it piece by piece would be slow. */
    private static final int LONGEST = 500;

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Pattern RULE = Pattern.compile("\\s*[=\\-─═_*~]{3,}\\s*");
    private static final Pattern MARKED = Pattern.compile("\\s*(?:={2,}|-{2,}|─{2,}|═{2,}|\\*{2,}|#{1,3})\\s+(\\S.*?)\\s*(?:={2,}|-{2,}|─{2,}|═{2,}|\\*{2,}|#{1,3})?\\s*");
    private static final Pattern ROW = Pattern.compile("\\s*([^\\s:(\\[{\"<][^:]{0,79}?)\\s*:\\s+(\\S.*)");
    private static final Pattern NAME_ALONE = Pattern.compile("\\s*([^\\s:(\\[{\"<][^:]{0,79}?)\\s*:");
    private static final Pattern STEP = Pattern.compile("(?i)(?:step|paso|phase|fase)\\s+\\d+.*");
    private static final Pattern BULLET = Pattern.compile("\\s*[-•*·>]\\s+(?:NOTE:\\s+)?(\\S.*)");
    private static final Pattern TAG = Pattern.compile("\\s*\\[([A-Z_ ]{2,24})]\\s+(\\S.*)");
    private static final Pattern BRANCH = Pattern.compile("\\s*└─+\\s*(\\S.*)");
    private static final Pattern BOXED_NAME = Pattern.compile("\\s*\\[([^\\]]{2,80})]\\s*");
    private static final Pattern MATERIAL = Pattern.compile("(?:[0-9A-Fa-f]{2}\\s?){4,}|[A-Za-z0-9+/_\\-]{24,}={0,2}");
    private static final Pattern COUNTED = Pattern.compile("([0-9A-Fa-f]{8,}) \\((\\d+) bytes\\)");
    /** "[0] family_name = Doe": an element of a credential, which is data like a claim. */
    private static final Pattern ELEMENT = Pattern.compile("\\s*\\[\\d+]\\s+(\\S+) = (.*)");
    /** "(hex: 0123…)", said of the line before. */
    private static final Pattern IN_HEX = Pattern.compile("\\(hex: ([0-9A-Fa-f]+)\\)");
    /** "F002 Primary account number   N   LLVAR  = 4761…": the columns of its type stay in the text. */
    private static final Pattern ISO_8583_FIELD = Pattern.compile("(F\\d{3} )(.{40,}?) (?:N|AN|ANS|Z|B) +(?:fixed|LL+VAR) += (.*)");
    /** A value and whether it is the one expected. */
    private static final Pattern COMPARED = Pattern.compile("([0-9A-Fa-f]{4,})\\s{2,}(MATCHES|DOES NOT MATCH)");
    private static final Pattern HEX = Pattern.compile("(?:[0-9A-Fa-f]{2}\\s*)+");
    /** Under these goes a message of the user, which can look like a report and is not one. */
    private static final Pattern CARRIED = Pattern.compile("(Content|Payload|PLAINTEXT \\(\\d+ bytes\\)):");
    private static final String AFTER_CARRIED = "✅ TAG VERIFIED";
    /** What {@link java.util.Date#toString()} writes, which no language uses. */
    private static final Pattern JAVA_DATE = Pattern.compile("(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun) (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{2}) (\\d{2}:\\d{2}:\\d{2}) (\\S+) (\\d{4})");
    private static final String MONTHS = "JanFebMarAprMayJunJulAugSepOctNovDec";

    private ReportText() { }

    // ---- Reading -----------------------------------------------------------------------------

    /** The PEM block a report opens with, when it is the only one in it: the rest is what there is to say about it. */
    private static Row pem(List<Block> blocks) {
        if (blocks.size() < 2 || !(blocks.get(0) instanceof Heading heading) || !isPem(blocks.get(1))) return null;
        return new Row(heading.text(), ((Layout) blocks.get(1)).text(), Tone.PLAIN);
    }

    static boolean isPem(Block block) { return block instanceof Layout layout && layout.text().stripLeading().startsWith("-----BEGIN "); }

    /** The parts of the report; none when the text is a value, a document, or anything that is not a report. */
    static List<Block> parse(String text) {
        String whole = text == null ? "" : text.strip();
        if (whole.isEmpty() || whole.matches("(?s)[{<].*[}>]") || whole.matches("(?s)\\[\\s*[\\[{\"].*]") || whole.startsWith("-----BEGIN")) return List.of();
        String[] lines = text.replace("\r", "").replace("\t", "    ").split("\n");
        if (lines.length > LONGEST) return List.of();
        List<Block> blocks = new Reader(lines).read();
        long said = blocks.stream().filter(block -> block instanceof Row || block instanceof Claim || block instanceof Layout layout && layout.carried()).count();
        long headings = blocks.stream().filter(block -> block instanceof Heading).count();
        // One line alone is a value with a colon in it, unless the page says that it is its result.
        boolean told = blocks.size() == 1 && blocks.get(0) instanceof Row row && row.marked();
        return told || said > 1 || said + headings > 1 || said == 1 && blocks.size() > 1 ? blocks : List.of();
    }

    private static final class Reader {
        private final String[] lines;
        private final List<Block> blocks = new ArrayList<>();
        private int at;

        Reader(String[] lines) { this.lines = lines; }

        List<Block> read() {
            for (at = 0; at < lines.length; at++) {
                String line = lines[at];
                if (line.isBlank() || RULE.matcher(line).matches()) continue;
                if (carried() || pem() || json() || table() || tree() || heading() || boxed()) continue;
                line(line);
            }
            return withoutEmptyHeadings();
        }

        private String next(int ahead) { return at + ahead < lines.length ? lines[at + ahead] : ""; }

        /** What was signed or encrypted, to the end: as it came, except an object, which is read by its members. */
        private boolean carried() {
            Matcher name = CARRIED.matcher(lines[at]);
            if (!name.matches() || at > 0 && !lines[at - 1].isBlank() || next(1).strip().startsWith("{")) return false;
            int end = lines.length;
            for (int i = at + 1; i < lines.length; i++) if (lines[i].startsWith(AFTER_CARRIED)) end = i;
            String text = String.join("\n", List.of(lines).subList(at + 1, end)).stripTrailing();
            if (text.isBlank() || MATERIAL.matcher(text).matches()) return false;
            blocks.add(new Heading(name.group(1)));
            blocks.add(new Layout(text, true));
            at = end - 1;
            return true;
        }

        private boolean pem() {
            if (!lines[at].strip().startsWith("-----BEGIN")) return false;
            StringBuilder block = new StringBuilder(lines[at].strip());
            while (at + 1 < lines.length && !lines[at].strip().startsWith("-----END")) block.append('\n').append(lines[++at].strip());
            blocks.add(new Layout(block.toString()));
            return true;
        }

        /** An object, in one line or in several, is as many names with their values. */
        private boolean json() {
            if (!lines[at].strip().startsWith("{")) return false;
            StringBuilder text = new StringBuilder();
            for (int end = at; end < lines.length && end < at + 200; end++) {
                text.append(lines[end]).append('\n');
                if (!lines[end].strip().endsWith("}")) continue;
                List<Block> claims = claims(text.toString());
                if (claims.isEmpty()) continue;
                blocks.addAll(claims);
                at = end;
                return true;
            }
            return false;
        }

        /** Columns under their names and a rule: they are only read when they are straight. */
        private boolean table() {
            if (!lines[at].contains(" | ") || !next(1).contains("-+-") || !TABLE_RULE.matcher(next(1)).matches()) return false;
            int end = at + 2;
            while (end < lines.length && (lines[end].contains(" | ") || lines[end].endsWith(" |"))) end++;
            blocks.add(new Layout(String.join("\n", List.of(lines).subList(at, end))));
            at = end - 1;
            return true;
        }

        /** Lines at three or more depths, or joined by drawn branches, are read by their place on the page. */
        private boolean tree() {
            if (endsAHeading(lines[at])) return false;
            if (at > 0 && !lines[at - 1].isBlank() && !RULE.matcher(lines[at - 1]).matches() && !endsAHeading(lines[at - 1])) return false;
            Set<Integer> depths = new LinkedHashSet<>();
            boolean drawn = false;
            boolean named = true;
            int end = at;
            for (; end < lines.length && !lines[end].isBlank() && !RULE.matcher(lines[end]).matches(); end++) {
                if (end > at && goesOn(lines[end - 1], lines[end])) continue;
                depths.add(lines[end].length() - lines[end].stripLeading().length());
                drawn |= lines[end].matches("\\s*[├│].*");
                named &= end == at && opens(lines[at]) || ROW.matcher(lines[end]).matches() || NAME_ALONE.matcher(lines[end]).matches() || BULLET.matcher(lines[end]).matches()
                        || ELEMENT.matcher(lines[end]).matches() || end + 1 < lines.length && ELEMENT.matcher(lines[end + 1]).matches();
            }
            if (end - at < 2 || !drawn && (named || depths.size() < 3)) return false;
            String block = String.join("\n", List.of(lines).subList(at, end));
            blocks.add(new Layout(block.stripIndent().stripTrailing()));
            at = end - 1;
            return true;
        }

        /** What starts right under a value says more of it. */
        private static boolean goesOn(String before, String line) {
            Matcher row = ROW.matcher(before);
            return row.matches() && row.start(2) >= 8 && line.length() - line.stripLeading().length() == row.start(2);
        }

        private static boolean endsAHeading(String line) { return MARKED.matcher(line).matches() || shouts(line); }

        /** "Declared profiles" with what it is about further in, in the lines below. */
        private boolean opens(String line) {
            return !line.startsWith(" ") && next(1).startsWith("  ") && line.strip().length() <= 60 && !NAME_ALONE.matcher(line).matches()
                    && !BULLET.matcher(line).matches() && !TAG.matcher(line).matches() && !BOXED_NAME.matcher(line).matches();
        }

        private boolean heading() {
            String line = lines[at];
            Matcher marked = MARKED.matcher(line);
            boolean underlined = RULE.matcher(next(1)).matches();
            boolean row = ROW.matcher(line).matches();
            String text;
            if (marked.matches()) text = marked.group(1);
            else if (underlined && (!row || STEP.matcher(line.strip()).matches()) && !MATERIAL.matcher(line.strip()).matches()) text = line;
            else if (!row && (shouts(line) || opens(line))) text = line;
            else return false;
            Tone tone = tone(text);
            text = bare(text).replaceFirst(":$", "");
            if (NAME_ALONE.matcher(line).matches() && !underlined && nameWithValueBelow()) return true;
            blocks.add(tone == Tone.PLAIN ? new Heading(text) : new Note(text, tone));
            return true;
        }

        /** "[BDK]" and, under it, "└─ 0123…". */
        private boolean boxed() {
            Matcher name = BOXED_NAME.matcher(lines[at]);
            if (!name.matches()) return false;
            if (!BRANCH.matcher(next(1)).matches()) {
                blocks.add(new Heading(name.group(1)));
                return true;
            }
            List<String> values = new ArrayList<>();
            for (Matcher branch = BRANCH.matcher(next(1)); branch.matches(); branch = BRANCH.matcher(next(1))) {
                values.add(branch.group(1));
                at++;
            }
            blocks.add(new Row(name.group(1), String.join("\n", values), Tone.PLAIN));
            return true;
        }

        private void line(String text) {
            // What a JSON result adds after the object comes as a comment.
            String line = text.startsWith("// ") ? text.substring(3) : text;
            Matcher element8583 = ISO_8583_FIELD.matcher(line);
            if (element8583.matches()) {
                blocks.add(new Row(element8583.group(1) + element8583.group(2).strip(), element8583.group(3), Tone.PLAIN));
                return;
            }
            if (line.startsWith("MTI ") && line.contains(" — ")) {
                blocks.add(new Row("MTI", line.substring(4), Tone.PLAIN));
                return;
            }
            if (NAME_ALONE.matcher(line).matches()) {
                if (!nameWithValueBelow()) blocks.add(new Heading(line.strip().replaceFirst("\\s*:$", "")));
                return;
            }
            Matcher element = ELEMENT.matcher(line);
            if (element.matches()) {
                blocks.add(new Claim(element.group(1), element.group(2)));
                return;
            }
            Matcher tag = TAG.matcher(line);
            if (tag.matches()) {
                said(tag.group(2), toneOf(tag.group(1).strip()), tag.group(1).strip());
                return;
            }
            Matcher bullet = BULLET.matcher(line);
            if (bullet.matches()) {
                tag = TAG.matcher(bullet.group(1));
                if (tag.matches()) said(tag.group(2), toneOf(tag.group(1).strip()), tag.group(1).strip());
                else said(bullet.group(1), tone(bullet.group(1)), null);
                return;
            }
            String[] several = line.split("\\s+\\|\\s+|\\s+-\\s+(?=\\p{Lu}[^:]{2,30}:\\s)");
            if (several.length > 1 && List.of(several).stream().allMatch(part -> ROW.matcher(part).matches())) {
                for (String part : several) said(part, Tone.PLAIN, null);
                return;
            }
            said(line, tone(line), null);
        }

        /** "Name:" with its value in the lines below; false when what is below are more names. */
        private boolean nameWithValueBelow() {
            List<String> values = new ArrayList<>();
            for (int i = at + 1; i < lines.length && !lines[i].isBlank(); i++) {
                String below = lines[i];
                if (RULE.matcher(below).matches() || ROW.matcher(below).matches() || NAME_ALONE.matcher(below).matches()
                        || BULLET.matcher(below).matches() || TAG.matcher(below).matches() || tone(below) != Tone.PLAIN
                        || !values.isEmpty() && below.stripLeading().startsWith("(")) break;
                values.add(below.strip());
            }
            if (values.isEmpty() || values.size() > 1 && !values.stream().allMatch(value -> MATERIAL.matcher(value).matches() || HEX.matcher(value).matches())) return false;
            if (values.get(0).startsWith("-----BEGIN")) return false;
            blocks.add(new Row(bare(lines[at].strip().replaceFirst("\\s*:$", "")), joined(values), Tone.PLAIN));
            at += values.size();
            return true;
        }

        private void said(String line, Tone tone, String tag) {
            String clean = bare(line);
            if (line.matches("\\s*[❌✗✘✖⚠✅✓✔ℹ].*")) {
                blocks.add(new Note(clean, tone));
                return;
            }
            Matcher aside = IN_HEX.matcher(clean);
            if (aside.matches() && !blocks.isEmpty() && blocks.get(blocks.size() - 1) instanceof Row told) {
                blocks.add(new Row(told.name().replaceFirst("\\s*\\(.*\\)$", "") + " (hex)", aside.group(1), Tone.PLAIN));
                return;
            }
            Matcher row = ROW.matcher(clean);
            boolean sentence = tag != null && clean.endsWith(".") && clean.split("\\s*:\\s")[0].split("\\s+").length > 3;
            if (!sentence && row.matches() && row.group(1).split("\\s+").length <= 9) {
                String value = ("NOT_EVALUATED".equals(tag) ? "Not evaluated: " : "") + row.group(2).strip();
                Matcher compared = COMPARED.matcher(value);
                if (compared.matches()) {
                    blocks.add(new Row(row.group(1), compared.group(1), Tone.PLAIN));
                    blocks.add(new Row(row.group(1), compared.group(2), tone(compared.group(2))));
                    return;
                }
                Tone own = tone == Tone.PLAIN ? tone(value) : tone;
                Matcher counted = COUNTED.matcher(value);
                if (counted.matches()) {
                    blocks.add(new Row(row.group(1) + " (" + counted.group(2) + " bytes)", counted.group(1), own));
                    return;
                }
                blocks.add(new Row(row.group(1), indented(joined(List.of(bare(value)))), own, line.matches("\\s*[➜→].*")));
            } else if (MATERIAL.matcher(clean).matches()) {
                blocks.add(new Layout(joined(List.of(clean))));
            } else {
                blocks.add(new Note(("DIFF".equals(tag) ? "Different: " : "SAME".equals(tag) ? "Same: " : "") + clean, tone));
            }
        }

        private List<Block> withoutEmptyHeadings() {
            List<Block> kept = new ArrayList<>();
            for (int i = 0; i < blocks.size(); i++) {
                boolean empty = blocks.get(i) instanceof Heading && (i + 1 == blocks.size() || blocks.get(i + 1) instanceof Heading);
                // The first one names the report.
                if (!empty || i == 0 && blocks.size() > 1) kept.add(blocks.get(i));
            }
            return kept;
        }
    }

    static List<Block> claims(String json) {
        try {
            List<Block> claims = new ArrayList<>();
            JsonParser.parseString(json).getAsJsonObject().entrySet().forEach(member -> {
                String value = member.getValue().isJsonPrimitive() ? member.getValue().getAsString() : member.getValue().toString();
                claims.add(new Claim(member.getKey(), indented(value) + moment(member.getKey(), value)));
            });
            return claims;
        } catch (JsonParseException | IllegalStateException notAnObject) {
            return List.of();
        }
    }

    /** An object that does not fit in a line is read by its members. */
    private static String indented(String value) {
        if (value.length() <= 60 || !value.matches("(?s)[{\\[].*[}\\]]")) return value;
        try {
            return JSON.toJson(JsonParser.parseString(value));
        } catch (JsonParseException notJson) {
            return value;
        }
    }

    /** The dates of a token are seconds that nobody reads. */
    private static String moment(String name, String value) {
        if (!name.matches("exp|nbf|iat|auth_time|updated_at") || !value.matches("\\d{9,11}")) return "";
        return " (" + Instant.ofEpochSecond(Long.parseLong(value)).toString().replace("T", " ").replace("Z", " UTC") + ")";
    }

    /** Lines of bytes are one value; and it is written without blanks. */
    private static String joined(List<String> values) {
        String text = String.join("\n", values);
        return HEX.matcher(text).matches() && text.replaceAll("\\s", "").length() >= 8 ? text.replaceAll("\\s", "") : text;
    }

    private static boolean shouts(String line) {
        // What is said between brackets is an aside, in whatever voice.
        String text = line.strip().replaceAll("\\s*\\(.*?\\)", "");
        return text.length() >= 4 && text.length() <= 70 && text.matches(".*\\p{Lu}{3}.*") && text.equals(text.toUpperCase(Locale.ROOT))
                && !HEX.matcher(text).matches() && !text.matches(".*[=;{}<>].*") && text.matches("\\p{Lu}.*")
                && (text.contains(" ") || text.matches("\\p{Lu}{6,}:?"));
    }

    private static final Pattern HOLDS = Pattern.compile("The dynamic link holds\\.|El enlace dinámico se sostiene\\.");
    private static final Pattern DOES_NOT_HOLD = Pattern.compile("The dynamic link does NOT hold\\.|El enlace dinámico NO se sostiene\\.");

    private static Tone tone(String text) {
        if (text.matches("(?:VALID|PASSED|VERIFIED|SUCCESS|MATCHES|WELL FORMED)(?: \\(.*)?")) return Tone.GOOD;
        if (text.matches("(?:INVALID|FAILED|REVOKED|EXPIRED|MALFORMED|DOES NOT MATCH|NOT YET VALID)\\b.*")) return Tone.BAD;
        if (text.matches("(?:valid|verified|válida|verificada)(?: \\(.*)?|TOTAL_PASSED\\b.*") || HOLDS.matcher(text.strip()).matches()) return Tone.GOOD;
        if (text.matches("(?:invalid|no válida)(?: \\(.*)?|TOTAL_FAILED\\b.*") || DOES_NOT_HOLD.matcher(text.strip()).matches()) return Tone.BAD;
        if (text.matches("(?:not verified|no verificada)(?: \\(.*)?|suspended|INDETERMINATE\\b.*")) return Tone.WARNING;
        if (text.matches("(?s).*[❌✗✘✖].*")) return Tone.BAD;
        if (text.matches("(?s).*⚠.*")) return Tone.WARNING;
        if (text.matches("(?s).*[✅✓✔].*")) return Tone.GOOD;
        return text.contains("ℹ") ? Tone.INFO : Tone.PLAIN;
    }

    private static Tone toneOf(String tag) {
        return switch (tag) {
            case "VALID", "OK", "PASS", "SAME", "MATCH", "EQUAL" -> Tone.GOOD;
            case "INVALID", "ERROR", "FAIL", "FAILED", "REVOKED", "EXPIRED" -> Tone.BAD;
            case "WARN", "WARNING", "DIFF", "UNKNOWN", "INDETERMINATE" -> Tone.WARNING;
            case "INFO", "NOTE" -> Tone.INFO;
            default -> Tone.PLAIN;
        };
    }

    /** Without the marks that say with a drawing what is now said with a colour. */
    private static String bare(String text) {
        // An arrow in the middle goes from one thing to another: "UTF-8 → Hex".
        return text.replaceAll("[❌✗✘✖⚠✅✓✔ℹ\\uFE0F]", "").replaceAll("^\\s*[➜→]+|[➜→]+\\s*$", "").replaceAll("^\\s*[•·]\\s+", "").strip();
    }

    // ---- Yes or no ---------------------------------------------------------------------------

    private static final Pattern OUTCOME = Pattern.compile("(?i)status|estado|(?:chain )?validation(?: result)?|verification result|result|verdict|resultado|validación");
    private static final Pattern SAID = Pattern.compile("ARQC IS (?:IN)?VALID|(?:NO )?MATCH: .*|WSS Signature is (?:in)?valid.*|(?:IN)?VALID OpenPGP .*");

    /** What the report concludes, when it concludes one thing; null when it says several or none. */
    static Block outcome(List<Block> blocks) {
        List<Block> found = blocks.stream().filter(block -> block instanceof Row row
                ? OUTCOME.matcher(row.name()).matches() && (row.tone() == Tone.GOOD || row.tone() == Tone.BAD)
                : block instanceof Note note && (SAID.matcher(note.text()).matches() || HOLDS.matcher(note.text()).matches()
                        || DOES_NOT_HOLD.matcher(note.text()).matches())).toList();
        return found.size() == 1 ? found.get(0) : null;
    }

    static boolean passed(Block outcome) {
        if (outcome instanceof Row row) return row.tone() == Tone.GOOD;
        String text = ((Note) outcome).text();
        return !DOES_NOT_HOLD.matcher(text).matches() && !text.matches("NO MATCH.*|INVALID.*|.* (?:is invalid|IS INVALID)\\b.*");
    }

    // ---- What came out -----------------------------------------------------------------------

    /** What the reader came for: the value the operation returned or, without one, what the report points at. */
    static Row main(List<Block> blocks, List<String> written) {
        Heading above = null;
        for (Block block : blocks) {
            String value = block instanceof Row row ? row.value() : block instanceof Layout layout ? layout.text() : "";
            String compact = value.replaceAll("\\s", "");
            // Of a PEM block, the operation may have returned only what is inside.
            String body = compact.replaceAll("-----(?:BEGIN|END)[^-]+-----", "");
            if (!compact.isEmpty() && written.stream().anyMatch(one -> compact.equalsIgnoreCase(one) || body.equals(one))) {
                return block instanceof Row row ? row : new Row(above == null ? "" : above.text(), value, Tone.PLAIN);
            }
            above = block instanceof Heading heading ? heading : null;
        }
        if (!written.isEmpty()) return null;
        Row last = null;
        for (Block block : blocks) if (block instanceof Row row && row.marked()) last = row;
        for (Block block : blocks) {
            if (last == null && block instanceof Row row && row.tone() != Tone.WARNING && RESULT.matcher(row.name()).matches()) last = row;
        }
        return last == null ? pem(blocks) : last;
    }

    private static final Pattern RESULT = Pattern.compile("(?i)(?:results?|resultado)\\b.{0,20}|(?:un)?wrapped(?: key)?|(?:combined|recovered|derived|generated) key|KCV(?: \\(VISA\\))?|AKB");

    /** The rest of the report, also without the heading that was only for that value. */
    static List<Block> without(List<Block> blocks, Block main) {
        List<Block> rest = new ArrayList<>(blocks);
        if (rest.remove(main) || !(main instanceof Row value)) return rest;
        for (int i = 0; i < rest.size(); i++) {
            if (!(rest.get(i) instanceof Layout layout) || !layout.text().equals(value.value())) continue;
            rest.remove(i);
            if (i > 0 && rest.get(i - 1) instanceof Heading && (i == rest.size() || rest.get(i) instanceof Heading)) rest.remove(i - 1);
            break;
        }
        return rest;
    }

    // ---- Writing -----------------------------------------------------------------------------

    /** In the language of the interface, with the dates in the order everybody reads. */
    static List<Block> localize(List<Block> blocks) {
        return blocks.stream().map(ReportText::localize).toList();
    }

    private static Block localize(Block block) {
        if (block instanceof Heading heading) return new Heading(calm(ReportWords.name(heading.text())));
        if (block instanceof Row row) {
            String name = ReportWords.name(row.name());
            if (name.equals(row.name())) name = ReportWords.name(capital(row.name()));
            return new Row(capital(calm(name)), dates(ReportWords.value(row.name(), row.value())), row.tone(), row.marked());
        }
        if (block instanceof Claim || block instanceof Field || block instanceof Bit || block instanceof Call) return block;
        if (block instanceof Note note) return new Note(dates(ReportWords.sentence(note.text())), note.tone());
        if (((Layout) block).carried()) return block;
        String text = ((Layout) block).text();
        return new Layout(isTable(text) ? localizeTable(text) : dates(localizeLines(text)));
    }

    /** Some reports write their names in small letters; what is written so because it is a parameter stays. */
    private static String capital(String name) {
        return name.matches("\\p{Ll}{4,}|\\p{Ll}+ [^_=]*") && !name.matches("nonce|state")
                ? name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1) : name;
    }

    private static final Pattern TABLE_RULE = Pattern.compile("[-+\\s]{6,}");

    private static boolean isTable(String text) {
        return text.contains(" | ") && text.contains("-+-")
                && text.lines().allMatch(line -> line.contains(" | ") || line.endsWith(" |") || TABLE_RULE.matcher(line).matches());
    }

    /** A stretch of a block: where it is, what it is called, what it holds and what that means. Already in the language of the interface. */
    record Field(String place, String name, String value, String meaning) implements Block {
        /** What it holds and what that means, in one go. */
        String said() { return value.isEmpty() || meaning.isEmpty() ? value + meaning : value + " · " + meaning; }
    }

    /** One bit of a block that says something by itself when it is on. Already in the language of the interface. */
    record Bit(String name, boolean on, String help) implements Block {
        String state() { return on ? "ON" : "OFF"; }
    }

    /** What a service would make, and the parameter with the value that asks for it. Already in the language of the interface. */
    record Call(String name, String made, String parameter, String asked, String detail) implements Block { }

    private static String[] cells(String line) {
        return java.util.Arrays.stream(line.split("\\s\\|(?:\\s|$)", -1)).map(String::strip).toArray(String[]::new);
    }

    /** The rows of a table that goes through a block place by place; none when it is any other thing. */
    static List<Field> fields(Layout layout) {
        if (layout.carried() || !isTable(layout.text())) return List.of();
        List<Field> fields = new ArrayList<>();
        for (String line : layout.text().lines().skip(2).toList()) {
            String[] cells = cells(line);
            if (cells.length != 4) return List.of();
            if (cells[0].isEmpty() && cells[1].isEmpty() && !fields.isEmpty()) {
                // A long value goes on in the rows below.
                Field told = fields.remove(fields.size() - 1);
                fields.add(new Field(told.place(), told.name(), told.value() + cells[2], told.meaning()));
            } else if (cells[0].matches("\\d+(?:-\\d+)?")) {
                fields.add(new Field(cells[0], cells[1], cells[2], cells[3]));
            } else return List.of();
        }
        return fields;
    }

    /** What the cells say goes in the language of the interface, and the columns take the room that it needs. */
    private static String localizeTable(String text) {
        List<String[]> rows = text.lines().map(line -> TABLE_RULE.matcher(line).matches() ? null
                : java.util.Arrays.stream(cells(line)).map(ReportText::cell).toArray(String[]::new)).toList();
        int[] widths = new int[rows.stream().filter(java.util.Objects::nonNull).mapToInt(row -> row.length).max().orElse(0)];
        for (String[] row : rows) for (int i = 0; row != null && i < row.length; i++) widths[i] = Math.max(widths[i], row[i].length());
        StringBuilder out = new StringBuilder();
        for (String[] row : rows) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < widths.length; i++) {
                String cell = row == null ? "-".repeat(widths[i]) : i < row.length ? row[i] : "";
                line.append(i == 0 ? "" : row == null ? "-+-" : " | ").append(cell).append(" ".repeat(widths[i] - cell.length()));
            }
            out.append(out.isEmpty() ? "" : "\n").append(line.toString().stripTrailing());
        }
        return out.toString();
    }

    private static String cell(String text) {
        String found = ReportWords.value("", text);
        return found.equals(text) ? ReportWords.name(text) : found;
    }

    /** A line of a tree keeps its place and its bullet; what it says goes like the rest. */
    private static String localizeLine(String line) {
        String text = line.stripLeading().replaceFirst("^[-*•] (?=\\S)", "");
        String before = line.substring(0, line.length() - text.length());
        if (text.endsWith(":") && !text.contains(": ")) return before + ReportWords.name(text.substring(0, text.length() - 1)) + ":";
        Matcher row = ROW.matcher(text);
        if (row.matches()) return before + ReportWords.name(row.group(1)) + ": " + ReportWords.value(row.group(1), row.group(2));
        return before + (text.contains(" ") ? ReportWords.sentence(text) : text);
    }

    /** A list of names and values that is shown as it is written, line by line. */
    static String localizeLines(String text) {
        return text.lines().map(ReportText::localizeLine).collect(Collectors.joining("\n"));
    }

    static String name(Row row) { return ((Row) localize((Block) row)).name(); }

    /** A conclusion in one line; "Status" adds nothing to what it says. */
    static String said(Block outcome) {
        Block read = localize(outcome);
        if (read instanceof Note note) return note.text();
        Row row = (Row) read;
        return ((Row) outcome).name().matches("(?i)status|estado|result|resultado") ? row.value() : row.name() + ": " + lower(row.value());
    }

    private static String lower(String text) {
        return text.matches("\\p{Lu}\\p{Ll}.*") ? text.substring(0, 1).toLowerCase(Locale.ROOT) + text.substring(1) : text;
    }

    /** The same as plain text, to copy: with no rules or drawings. */
    static String write(List<Block> blocks) {
        return blocks.stream().map(ReportText::write).collect(Collectors.joining("\n")).strip();
    }

    private static String write(Block block) {
        if (block instanceof Heading heading) return "\n" + heading.text();
        if (block instanceof Row row) return row.name() + ": " + row.value();
        if (block instanceof Claim claim) return claim.name() + ": " + claim.value();
        if (block instanceof Field field) return field.name() + ": " + field.said();
        if (block instanceof Bit bit) return bit.name() + ": " + bit.state();
        if (block instanceof Call call) return call.name() + ": " + call.made() + "\n" + call.parameter() + ": " + call.asked() + "\n" + call.detail();
        return block instanceof Note note ? note.text() : ((Layout) block).text();
    }

    /** The text of a report as it is read on screen; any other text, as it is. */
    static String readable(String text) {
        List<Block> read = parse(text);
        return read.isEmpty() ? text : write(localize(read));
    }

    static String dates(String text) {
        return JAVA_DATE.matcher(text).replaceAll(date -> Matcher.quoteReplacement(String.format("%s-%02d-%s %s %s", date.group(5),
                MONTHS.indexOf(date.group(1)) / 3 + 1, date.group(2), date.group(3), date.group(4))));
    }

    /** "KEY BLOCK EXPORT" is a voice raised; what is an abbreviation stays as it is. */
    private static String calm(String text) {
        if (!shouts(text)) return text;
        StringBuilder out = new StringBuilder();
        for (String word : text.split(" ")) {
            boolean abbreviation = !word.matches("\\(?\\p{Lu}{4,}(?:-\\p{Lu}+)?[,.:)]?") || ReportWords.isAbbreviation(word.replaceAll("[^\\p{Lu}]", ""));
            String said = abbreviation && !word.matches("(?:AND|FOR|THE|OF|TO|KEY|PAN|DE|DEL|LA|EL|Y|CON|IN|BY|IS)") || word.equals("PAN") ? word : word.toLowerCase(Locale.ROOT);
            out.append(out.isEmpty() ? "" : " ").append(said);
        }
        return out.substring(0, 1).toUpperCase(Locale.ROOT) + out.substring(1);
    }
}
