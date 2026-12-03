package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.BatchInputFormat;
import com.cryptocarver.crypto.icsf.DiffTestTokens;
import com.cryptocarver.crypto.icsf.IcsfBatchAnalyzer;
import com.cryptocarver.crypto.icsf.IcsfBatchReport;
import com.cryptocarver.crypto.icsf.Origin;

import java.util.ArrayList;
import java.util.List;

/** The before / after inventories the tests share. Labels are {@code <prefix>NN}. */
public final class InventoryFixtures {

    private InventoryFixtures() { }

    public static final String PREFIX = "INV.KEY.";

    public static String label(String prefix, int number) {
        return prefix + String.format("%02d", number);
    }

    /** A clean IMPORTER key with material of its own. */
    public static byte[] base(int number) {
        return DiffTestTokens.des("IMPORTER", 16, null, false, number);
    }

    public static IcsfBatchReport analyse(List<String> lines) {
        return IcsfBatchAnalyzer.analyse(String.join("\n", lines), BatchInputFormat.LINE, Origin.INFER);
    }

    public static String line(String prefix, int number, byte[] token) {
        return label(prefix, number) + "|" + DiffTestTokens.hex(token);
    }

    /** 23 entries, INV.KEY.01 to INV.KEY.23. */
    public static List<String> beforeLines(String prefix) {
        List<String> lines = new ArrayList<>();
        for (int number = 1; number <= 23; number++) lines.add(line(prefix, number, base(number)));
        return lines;
    }

    /**
     * 24 entries: #05 gone, #24 new, #07 changes key type, #09 gains a finding, #11 becomes
     * non-exportable, #13 appears twice, #15 cannot be read.
     */
    public static List<String> afterLines(String prefix) {
        List<String> lines = new ArrayList<>();
        for (int number = 1; number <= 23; number++) {
            if (number == 5) continue;
            byte[] token = switch (number) {
                case 7 -> DiffTestTokens.des("EXPORTER", 16, null, false, number);
                case 9 -> DiffTestTokens.des("IMPORTER", 16, 0x40, false, number);
                case 11 -> DiffTestTokens.des("IMPORTER", 16, null, true, number);
                default -> base(number);
            };
            if (number == 15) {
                lines.add(label(prefix, number) + "|ZZ-NOT-HEX");
                continue;
            }
            lines.add(line(prefix, number, token));
            if (number == 13) lines.add(line(prefix, 13, DiffTestTokens.des("IMPORTER", 16, null, false, 99)));
        }
        lines.add(line(prefix, 24, base(24)));
        return lines;
    }

    public static IcsfInventorySnapshot before(String prefix) {
        return IcsfInventorySnapshots.fromReport(analyse(beforeLines(prefix)));
    }

    public static IcsfInventorySnapshot after(String prefix) {
        return IcsfInventorySnapshots.fromReport(analyse(afterLines(prefix)));
    }
}
