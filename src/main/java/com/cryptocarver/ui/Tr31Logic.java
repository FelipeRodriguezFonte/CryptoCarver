package com.cryptocarver.ui;

import com.cryptocarver.crypto.TR31Operations;

/** Input processing and report formatting without JavaFX or module controller references. */
final class Tr31Logic {
    private Tr31Logic() { }

    record ExportResult(String kbpk, String key, String usage, String keyBlock, TR31Operations.TR31Header header, String report) { }

    static ExportResult export(String kbpkText, String keyText, String versionStr, String usageStr, String algoStr, String modeStr, String exportStr, String optionalBlocks, java.util.function.Function<String, String> text) throws Exception {
        String kbpk = kbpkText.trim().replaceAll("\\s+", "");
        String key = keyText.trim().replaceAll("\\s+", "");

        // Validate inputs
        if (kbpk.isEmpty() || key.isEmpty()) {
            throw new KeyDistributionValidation("module.keys.tr31.required", kbpk.isEmpty() ? "tr31KbpkExportField" : "tr31KeyToWrapField");
        }

        if (!kbpk.matches("[0-9A-Fa-f]+")) {
            throw new KeyDistributionValidation("module.keys.tr31.kbpkInvalid", "tr31KbpkExportField");
        }

        if (!key.matches("[0-9A-Fa-f]+")) {
            throw new KeyDistributionValidation("module.keys.tr31.keyInvalid", "tr31KeyToWrapField");
        }

        // Extract parameters
        char version = versionStr.charAt(0); // 'B' or 'D'

        String usage = usageStr.substring(0, 2); // Extract "P0", "D0", etc.

        char algorithm = algoStr.charAt(0); // 'T' or 'A'

        char mode = modeStr.charAt(0); // 'E', 'D', 'B', etc.

        char exportability = exportStr.charAt(0); // 'E', 'N', or 'S'

        // Wrap key
        String keyBlock = TR31Operations.wrapKey(kbpk, key, usage, version, algorithm, mode, exportability, optionalBlocks);

        // Parse header for display
        TR31Operations.TR31Header header = TR31Operations.TR31Header.parse(keyBlock);

        // Build result
        StringBuilder result = new StringBuilder();
        result.append("========================================\n");
        result.append("TR-31 KEY BLOCK EXPORT\n");
        result.append("========================================\n\n");

        result.append("HEADER INFORMATION:\n");
        result.append("------------------\n");
        result.append("Version ID:        ").append(header.versionId).append("\n");
        result.append("Key Block Length:  ").append(header.keyBlockLength).append(" characters\n");
        result.append("Key Usage:         ").append(header.keyUsage);
        result.append(" (").append(TR31Operations.getKeyUsageDescription(header.keyUsage)).append(")\n");
        result.append("Algorithm:         ").append(header.algorithm);
        result.append(" (").append(TR31Operations.getAlgorithmDescription(header.algorithm.charAt(0)))
                .append(")\n");
        result.append("Mode of Use:       ").append(header.modeOfUse);
        result.append(" (").append(TR31Operations.getModeOfUseDescription(header.keyUsage, header.modeOfUse.charAt(0)))
                .append(")\n");
        result.append("Key Version:       ").append(header.keyVersionNumber).append("\n");
        result.append("Exportability:     ").append(header.exportability);
        result.append(" (").append(TR31Operations.getExportabilityDescription(header.exportability.charAt(0)))
                .append(")\n");
        result.append("Optional Blocks:   ").append(header.numOptionalBlocks).append("\n\n");
        if (!header.optionalBlockDetails.isEmpty()) {
            result.append(text.apply("module.keys.tr31.optionalBlock").toUpperCase(java.util.Locale.ROOT)).append(":\n");
            for (TR31Operations.OptionalBlock block : header.optionalBlockDetails) {
                result.append("  ").append(block.id()).append(" (" ).append(block.dataCharacters()).append(" characters): ").append(block.data()).append("\n");
            }
            result.append("\n");
        }

        result.append("KEY BLOCK:\n");
        result.append("------------------\n");
        result.append(keyBlock).append("\n\n");

        result.append("KEY BLOCK (Formatted):\n");
        result.append("------------------\n");
        result.append("Header:       ")
                .append(keyBlock.substring(0, Math.min(header.build().length(), keyBlock.length()))).append("\n");
        int headerLen = header.build().length();
        int macLen = (header.versionId.equals("A") || header.versionId.equals("C")) ? 8 : 16;
        if (keyBlock.length() > headerLen + macLen) {
            result.append("Encrypted Key: ").append(keyBlock.substring(headerLen, keyBlock.length() - macLen))
                    .append("\n");
            result.append("MAC:          ").append(keyBlock.substring(keyBlock.length() - macLen)).append("\n");
        }

        result.append("\n========================================\n");
        return new ExportResult(kbpk, key, usage, keyBlock, header, result.toString());
    }

    record ImportResult(TR31Operations.TR31Header header, String unwrappedKey, String report) { }

    static ImportResult importBlock(String kbpkText, String blockText) throws Exception {
        String kbpk = kbpkText.trim().replaceAll("\\s+", "");
        String keyBlock = blockText.trim().replaceAll("\\s+", "");

        // Validate inputs
        if (keyBlock.isEmpty()) throw new KeyDistributionValidation("module.keys.tr31.keyBlockRequired", "tr31KeyBlockField");
        if (kbpk.isEmpty()) throw new KeyDistributionValidation("module.keys.tr31.kbpkRequired", "tr31KbpkImportField");

        // Parse header
        TR31Operations.TR31Header header = TR31Operations.TR31Header.parse(keyBlock);

        // Unwrap key
        String unwrappedKey = TR31Operations.unwrapKey(kbpk, keyBlock);

        // Build result
        StringBuilder result = new StringBuilder();
        result.append("========================================\n");
        result.append("TR-31 KEY BLOCK IMPORT\n");
        result.append("========================================\n\n");

        result.append("HEADER INFORMATION:\n");
        result.append("------------------\n");
        result.append("Version ID:        ").append(header.versionId).append("\n");
        result.append("Key Block Length:  ").append(header.keyBlockLength).append(" characters\n");
        result.append("Key Usage:         ").append(header.keyUsage);
        result.append(" (").append(TR31Operations.getKeyUsageDescription(header.keyUsage)).append(")\n");
        result.append("Algorithm:         ").append(header.algorithm);
        result.append(" (").append(TR31Operations.getAlgorithmDescription(header.algorithm.charAt(0)))
                .append(")\n");
        result.append("Mode of Use:       ").append(header.modeOfUse);
        result.append(" (").append(TR31Operations.getModeOfUseDescription(header.keyUsage, header.modeOfUse.charAt(0)))
                .append(")\n");
        result.append("Key Version:       ").append(header.keyVersionNumber).append("\n");
        result.append("Exportability:     ").append(header.exportability).append("\n");
        result.append("Optional Blocks:   ").append(header.numOptionalBlocks).append("\n");
        result.append("\n");

        result.append("UNWRAPPED KEY:\n");
        result.append("------------------\n");
        result.append(unwrappedKey.toUpperCase()).append("\n");
        result.append("\nKey Length: ").append(unwrappedKey.length() / 2).append(" bytes (");
        result.append(unwrappedKey.length()).append(" hex characters)\n");

        result.append("\n========================================\n");
        return new ImportResult(header, unwrappedKey, result.toString());
    }

    /** Public details of a header parse, shared by the pane and by practice grading. */
    static java.util.List<com.cryptocarver.model.OperationDetail> headerDetails(com.cryptocarver.crypto.Tr31BlockLayout layout) {
        java.util.List<com.cryptocarver.model.OperationDetail> details = new java.util.ArrayList<>();
        if (layout.algorithm() != null) {
            details.add(com.cryptocarver.model.OperationDetail.publicDetail("Algorithm",
                    TR31Operations.getAlgorithmDescription(layout.algorithm().charAt(0))));
        }
        if (layout.versionId() != null) details.add(com.cryptocarver.model.OperationDetail.publicDetail("Version", layout.versionId()));
        if (layout.usage() != null) details.add(com.cryptocarver.model.OperationDetail.publicDetail("Usage", layout.usage()));
        if (layout.modeOfUse() != null) {
            details.add(com.cryptocarver.model.OperationDetail.publicDetail("Mode of Use", layout.modeOfUse() + " ("
                    + TR31Operations.getModeOfUseDescription(layout.usage(), layout.modeOfUse().charAt(0)) + ")"));
        }
        details.add(com.cryptocarver.model.OperationDetail.publicDetail("Optional blocks", String.valueOf(layout.optionalBlockCount())));
        return details;
    }

    record ParseResult(String report, com.cryptocarver.crypto.Tr31BlockLayout layout) { }

    private static final int MAX_VALUE_WIDTH = 48;

    static ParseResult parseHeader(String blockText, java.util.function.Function<String, String> text) throws Exception {
        String keyBlock = blockText.trim().replaceAll("\\s+", "");

        if (keyBlock.isEmpty()) {
            throw new KeyDistributionValidation("module.keys.tr31.keyBlockRequired", "tr31KeyBlockField");
        }

        var layout = com.cryptocarver.crypto.Tr31BlockLayout.of(keyBlock);
        StringBuilder result = new StringBuilder();
        result.append("========================================\n");
        result.append("TR-31 HEADER PARSE\n");
        result.append("========================================\n\n");

        for (var section : layout.sections()) {
            String title = switch (section.type()) {
                case HEADER -> "HEADER (" + section.characters() + " characters)";
                case OPTIONAL_BLOCKS -> "OPTIONAL BLOCKS (" + section.characters() + " characters)";
                case ENCRYPTED_KEY_DATA -> "ENCRYPTED KEY DATA (" + section.characters() + " characters / " + section.bytes() + " bytes)";
                case AUTHENTICATOR -> "KEY BLOCK AUTHENTICATOR (MAC) (" + section.characters() + " characters / " + section.bytes() + " bytes)";
            };
            result.append(title).append('\n');
            if (section.segments().isEmpty()) {
                result.append("  (none)\n\n");
                continue;
            }
            appendTable(result, section.segments(),
                    section.type() == com.cryptocarver.crypto.Tr31BlockLayout.SectionType.OPTIONAL_BLOCKS
                            ? "Meaning (" + text.apply("module.keys.tr31.decoded") + ")" : "Meaning");
            result.append('\n');
        }

        // Existing header diagnostics, plus layout findings that the diagnostics do not already cover.
        java.util.List<String> findings = new java.util.ArrayList<>();
        try {
            for (String diagnostic : TR31Operations.TR31Header.parse(keyBlock).getDiagnostics()) {
                // Numeric identifiers are proprietary (X9.143), so they are not a catalogue gap.
                findings.add(diagnostic.replaceFirst("^WARNING: optional block ([0-9][0-9A-Z]) is not in the documented standard catalogue$",
                        "INFO: optional block $1 uses a proprietary numeric identifier"));
            }
        } catch (Exception e) {
            findings.add("ERROR: " + e.getMessage());
        }
        for (String warning : layout.warnings()) findings.add("WARNING: " + warning);

        result.append(text.apply("module.keys.tr31.headerWarnings").toUpperCase(java.util.Locale.ROOT)).append(":\n");
        result.append("------------------\n");
        if (findings.isEmpty()) result.append("No structural warnings detected.\n\n");
        else {
            for (String finding : findings) result.append(finding).append("\n");
            result.append("\n");
        }

        result.append(text.apply("module.keys.tr31.parseOnlyNote")).append("\n");
        result.append("\n========================================\n");
        return new ParseResult(result.toString(), layout);
    }

    private static void appendTable(StringBuilder out, java.util.List<com.cryptocarver.crypto.Tr31BlockLayout.Segment> segments, String meaningHeader) {
        String[] headers = {"Offset", "Field", "Value", meaningHeader};
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        for (var segment : segments) {
            String offset = segment.length() <= 1 ? String.valueOf(segment.offset())
                    : segment.offset() + "-" + (segment.offset() + segment.length() - 1);
            String value = segment.value();
            int chunks = Math.max(1, (value.length() + MAX_VALUE_WIDTH - 1) / MAX_VALUE_WIDTH);
            for (int c = 0; c < chunks; c++) {
                String part = value.substring(Math.min(value.length(), c * MAX_VALUE_WIDTH),
                        Math.min(value.length(), (c + 1) * MAX_VALUE_WIDTH));
                rows.add(c == 0 ? new String[] {offset, segment.field(), part, segment.meaning()}
                        : new String[] {"", "", part, ""});
            }
        }
        int[] widths = new int[3];
        for (int i = 0; i < 3; i++) {
            widths[i] = headers[i].length();
            for (String[] row : rows) widths[i] = Math.max(widths[i], row[i].length());
        }
        appendRow(out, headers, widths);
        StringBuilder rule = new StringBuilder();
        for (int i = 0; i < 3; i++) rule.append("-".repeat(widths[i])).append("-+-");
        rule.append("-".repeat(headers[3].length()));
        out.append(rule).append('\n');
        for (String[] row : rows) appendRow(out, row, widths);
    }

    private static void appendRow(StringBuilder out, String[] cells, int[] widths) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            line.append(String.format("%-" + widths[i] + "s", cells[i])).append(" | ");
        }
        line.append(cells[3]);
        out.append(line.toString().stripTrailing()).append('\n');
    }
}
