package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** English source-text to bundle-key maps for the progressively localized module slices. */
public final class ModuleTextCatalog {
    private ModuleTextCatalog() { }

    /**
     * Every module slice, for lookups that cannot know which module owns a title.
     *
     * <p>Returned as a list rather than one merged map on purpose: the same English
     * source text appears in several slices under different bundle keys, and a merge
     * would silently drop all but one of the translations a caller has to recognize.</p>
     */
    public static List<Map<String, String>> allModules() {
        return List.of(
                cipher(), authentication(), keys(), pkcs11Profiles(), certificates(),
                generic(), processDesigner(), history(), clipboardShelf(), compareResults(),
                pqc(), xmlSecurity(), asn1(), wssSecurity(), cose(), jose(), payments(),
                wallet(),
                emv(), cmsInspector(), openPgp(), pades(), asic(), cryptoEnvelopeInspector(),
                icsf());
    }

    /** Texts of the application window that no module owns. */
    public static Map<String, String> shell() {
        return common();
    }

    private static Map<String, String> common() {
        Map<String, String> map = new LinkedHashMap<>(UiText.keysByEnglishText());
        map.put("Apply Template:", "module.common.applyTemplate");
        map.put("Select a template...", "module.common.selectTemplate");
        map.put("Apply", "module.common.apply");
        map.put("Manage Template", "module.common.manageTemplate");
        map.put("Save Current as Personal Template...", "module.common.saveTemplate");
        map.put("Export Selected Template...", "module.common.exportTemplate");
        map.put("Import Template File...", "module.common.importTemplate");
        map.put("Delete Selected Personal Template", "module.common.deleteTemplate");
        map.put("Reset Defaults", "module.common.resetDefaults");
        map.put("Algorithm:", "module.common.algorithm");
        map.put("Algorithm", "module.common.algorithmPlain");
        map.put("Mode:", "module.common.mode");
        map.put("Padding:", "module.common.padding");
        map.put("Generate", "module.common.generate");
        map.put("Encrypt", "module.common.encrypt");
        map.put("Decrypt", "module.common.decrypt");
        map.put("Inspect", "module.common.inspect");
        map.put("Save to Lab", "module.common.saveToLab");
        map.put("Paste Key", "module.common.pasteKey");
        map.put("Load Key…", "module.common.loadKey");
        map.put("Use from Shelf", "module.common.useShelf");
        map.put("Input:", "module.common.input");
        map.put("Output:", "module.common.output");
        map.put("Cancel", "module.common.cancel");
        map.put("Clear", "module.common.clear");
        map.put("Reset", "module.common.reset");
        map.put("Reset Defaults", "module.common.resetDefaults");
        map.put("Ready", "module.common.ready");
        return map;
    }

    public static Map<String, String> cipher() {
        Map<String, String> map = common();
        map.put("Data Encryption & Decryption", "module.cipher.title");
        map.put("Templates", "module.cipher.templatesCompact");
        map.put("Configure the key and parameters, then encrypt or decrypt using the fixed action bar.", "module.cipher.workspaceHelp");
        map.put("🔒 Symmetric Cipher (AES, DES, etc.)", "module.cipher.symmetric");
        map.put("Algorithm & Mode", "module.cipher.algorithmMode");
        map.put("Key Source", "module.cipher.keySource");
        map.put("Key Source *:", "module.cipher.keySourceRequired");
        map.put("IV / Nonce & AEAD parameters", "module.cipher.ivAead");
        map.put("AEAD Auth Tag:", "module.cipher.aeadTag");
        map.put("AAD (Optional):", "module.cipher.aad");
        map.put("File Cipher (Streaming)", "module.cipher.fileStreaming");
        map.put("OpenPGP (GPG compatible)", "module.cipher.openPgp");
        map.put("Asymmetric Cipher (RSA)", "module.cipher.asymmetric");
        map.putAll(resultCard());
        return map;
    }

    private static Map<String, String> resultCard() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("Input data", "module.common.inputData");
        map.put("Output result", "module.common.outputResult");
        map.put("Copy", "resultPanel.action.copy");
        map.put("Copy result", "resultPanel.action.copy.accessibleText");
        map.put("Shelf", "resultPanel.action.shelf");
        map.put("Add result to Shelf", "resultPanel.action.shelf.accessibleText");
        map.put("Expand", "resultPanel.action.expand");
        map.put("Expand result", "resultPanel.action.expand.accessibleText");
        map.put("Save", "resultPanel.action.saveStep");
        map.put("Save step", "resultPanel.action.saveStep.accessibleText");
        map.put("Use as input", "resultPanel.action.chain");
        map.put("Use result as input", "resultPanel.action.chain.accessibleText");
        return map;
    }

    public static Map<String, String> authentication() {
        Map<String, String> map = common();
        map.put("1. Data to authenticate", "module.auth.dataTitle");
        map.put("Enter the message used to generate or verify the signature/MAC. Format is selected in the global 'Payload format' bar above.", "module.auth.dataHelp");
        map.put("🔏 Digital Signatures", "module.auth.signatures");
        map.put("Keys (PEM format):", "module.auth.keysPem");
        map.put("Private Key", "module.auth.privateKey");
        map.put("Public Key", "module.auth.publicKey");
        map.put("Paste Private Key from Clipboard", "module.auth.pastePrivate");
        map.put("Paste Public Key from Clipboard", "module.auth.pastePublic");
        map.put("Load Private Key…", "module.auth.loadPrivate");
        map.put("Load Public Key…", "module.auth.loadPublic");
        map.put("Ready to sign/verify", "module.auth.ready");
        map.put("Sign", "module.auth.sign");
        map.put("Verify Signature", "module.auth.verifySignature");
        map.put("🔐 Message Authentication Codes (MAC)", "module.auth.mac");
        map.put("2. MAC configuration", "module.auth.macConfig");
        map.put("Output length", "module.auth.outputLength");
        map.put("Key material", "module.auth.keyMaterial");
        map.put("Save key to Lab", "module.auth.saveKey");
        map.put("Paste MAC Key", "module.auth.pasteMac");
        map.put("Load MAC Key…", "module.auth.loadMac");
        map.put("Generate MAC", "module.auth.generateMac");
        map.put("Verify an existing MAC", "module.auth.verifyMac");
        map.put("Verify", "module.auth.verify");
        map.put("3. Result", "module.auth.result");
        map.put("Templates", "module.cipher.templatesCompact");
        map.put("Key Source", "module.cipher.keySource");
        map.putAll(resultCard());
        return map;
    }

    public static Map<String, String> keys() {
        Map<String, String> map = common();
        map.put("🎛 Key Lab", "module.keys.keyLab");
        map.put("ICSF / CCA: what do you need to do?", "icsf.nav.title");
        map.put("Inspect a token", "icsf.nav.token");
        map.put("Read one key token and see its fields (read-only).", "icsf.nav.tokenHelp");
        map.put("Inspect a token: read one key token and see its fields, read-only", "icsf.nav.tokenAccessible");
        map.put("Audit an inventory", "icsf.nav.batch");
        map.put("Analyse a batch of tokens for statistics and findings.", "icsf.nav.batchHelp");
        map.put("Audit an inventory: analyse a batch of tokens for statistics and findings", "icsf.nav.batchAccessible");
        map.put("Export / import in the lab", "icsf.nav.keywrap");
        map.put("Wrap and unwrap test keys. Not the read-only analysis, nor TR-31 / TR-34.", "icsf.nav.keywrapHelp");
        map.put("Export or import in the lab: wrap and unwrap test keys; not the read-only analysis, nor TR-31 or TR-34", "icsf.nav.keywrapAccessible");
        map.put("Compare inventories", "icsf.nav.compare");
        map.put("Compare two saved inventories to see what changed between them.", "icsf.nav.compareHelp");
        map.put("Compare inventories: compare two saved inventory snapshots to see what was added, removed or changed", "icsf.nav.compareAccessible");
        map.put("Search:", "module.common.search");
        map.put("Import Metadata", "module.keys.importMetadata");
        map.put("Export Metadata", "module.keys.exportMetadata");
        map.put("No keys in Lab. Generate or import one below!", "module.keys.empty");
        map.put("Add New Key", "module.keys.add");
        map.put("Name:", "module.common.name");
        map.put("Key Size:", "module.keys.keySize");
        map.put("Generate Key", "module.keys.generate");
        map.put("Import Key", "module.keys.import");
        map.put("Key Details", "module.keys.details");
        map.put("ID/Alias:", "module.keys.idAlias");
        map.put("Bits:", "module.keys.bits");
        map.put("KCV:", "module.keys.kcv");
        map.put("Fingerprint:", "module.keys.fingerprint");
        map.put("Origin:", "module.keys.origin");
        map.put("Created:", "module.keys.created");
        map.put("Modified:", "module.keys.modified");
        map.put("Status:", "module.keys.status");
        map.put("Key Value:", "module.keys.value");
        map.put("Reveal Value", "module.keys.reveal");
        map.put("Copy ID", "module.keys.copyId");
        map.put("Save Metadata", "module.keys.saveMetadata");
        map.put("Archive", "module.keys.archive");
        map.put("Delete Key", "module.keys.delete");
        map.put("🔑 Key Generation", "module.keys.generation");
        map.put("Type:", "module.keys.type");
        map.put("Generated Key Summary", "module.keys.summary");
        map.put("Copy Key", "module.keys.copyKey");
        map.put("Copy KCV", "module.keys.copyKcv");
        map.put("Copy Summary", "module.keys.copySummary");
        map.put("Use 4-byte KCVs (otherwise 3 bytes)", "module.keys.useFourByteKcv");
        map.put("Validate & Calculate KCVs", "module.keys.validateKcv");
        map.put("🔎 Key Material Inspector", "module.keys.materialInspector");
        map.put("Inspect Material", "module.keys.inspectMaterial");
        map.put("🗄 KeyStore Inspector", "module.keys.keystoreInspector");
        map.put("Load", "module.common.load");
        map.put("Browse…", "module.common.browse");
        map.put("Save Profile", "module.common.saveProfile");
        map.put("Inspect KeyStore", "module.keys.inspectKeystore");
        map.put("🔐 PKCS#11 Token", "module.keys.pkcs11");
        map.put("PKCS#11 Profiles", "pkcs11.shortTitle");
        map.put("Connect & Inspect", "module.keys.connectInspect");
        map.put("Disconnect", "module.keys.disconnect");
        map.put("Sign Data", "module.keys.signData");
        map.put("Verify Signature", "module.auth.verifySignature");
        map.put("🔗 Compare Public / Private Key", "module.keys.compare");
        map.put("Compare Pair", "module.keys.comparePair");
        map.put("🔀 Key Sharing (XOR Split/Combine)", "module.keys.sharing");
        map.put("Split Key", "module.keys.split");
        map.put("Combine Components", "module.keys.combine");
        map.put("🔐 Key Derivation (KDF)", "module.keys.kdf");
        map.put("Derive Key", "module.keys.derive");
        map.put("🔗 AES Key Wrap (RFC 3394 / RFC 5649)", "module.keys.keyWrap");
        map.put("Execute Key Wrap", "module.keys.executeWrap");
        map.put("🏛 Thales Variant LMK",
                "module.keys.thales.title");
        map.put("Two different things are both called a variant here. The key type variant enforces what kind of key this is and lands on the first byte of the LMK; the key scheme variant enforces the order of a multi-part key and lands on the first byte of the LMK's right half. Both are applied to the encrypting key, and each 8-byte part is encrypted separately in ECB.",
                "module.keys.thales.help");
        map.put("LMK pair:",
                "module.keys.thales.lmk");
        map.put("Key type code:",
                "module.keys.thales.keyType");
        map.put("Key scheme:",
                "module.keys.thales.scheme");
        map.put("Clear key:",
                "module.keys.thales.clearKey");
        map.put("Key under LMK:",
                "module.keys.thales.cryptogram");
        map.put("Expected check value:",
                "module.keys.thales.checkValue");
        map.put("This is a key component, not a whole key",
                "module.keys.thales.component");
        map.put("Encrypt Under LMK",
                "module.keys.thales.encrypt");
        map.put("Decrypt Under LMK",
                "module.keys.thales.decrypt");
        map.put("Explain Wrapping",
                "module.keys.thales.describe");
        map.put("Find Key Type",
                "module.keys.thales.lookup");
        map.put("Load Manual Example",
                "module.keys.thales.loadExample");
        map.put("🧱 Thales Key Block",
                "module.keys.keyBlock.title");
        map.put("Same shape as an ANSI X9.143 / TR-31 block, with three differences that make a generic TR-31 reader refuse it: the version ID is a digit rather than a letter, Thales adds its own key usage codes, and it adds its own optional header blocks. The usage table is not a list of names — it says which algorithms and modes each usage permits, which is what lets a malformed header be called malformed. Give it the Key Block LMK and it also unwraps the key and checks the authenticator, which binds the header to the key: change one character of either and it stops matching.",
                "module.keys.keyBlock.help");
        map.put("Key block (with or without its leading S):",
                "module.keys.keyBlock.input");
        map.put("Inspect Key Block",
                "module.keys.keyBlock.inspect");
        map.put("Key Block LMK (optional, to unwrap the key):",
                "module.keys.keyBlock.lmk");
        map.put("Unwrap Key Block",
                "module.keys.keyBlock.unwrap");
        map.put("🔒 TR-31 Key Blocks", "module.keys.tr31");
        map.put("🔁 RSA Key Exchange", "module.keys.rsaKex");
        map.put("🔀 TR-34 Key Distribution", "module.keys.tr34");
        return map;
    }

    public static Map<String, String> pkcs11Profiles() {
        Map<String, String> map = common();
        map.put("🔐 PKCS#11 Profiles & Public Inventory", "pkcs11.title");
        map.put("Manage non-secret profiles and inspect public slots, tokens and mechanisms. No credentials or token objects are requested.", "pkcs11.help");
        map.put("Profile name", "pkcs11.profileName");
        map.put("Library path", "pkcs11.libraryPath");
        map.put("slotListIndex", "pkcs11.slotListIndex");
        map.put("No PKCS#11 profiles saved.", "pkcs11.empty");
        map.put("Profile name:", "pkcs11.profileNameLabel");
        map.put("Library path:", "pkcs11.libraryPathLabel");
        map.put("slotListIndex:", "pkcs11.slotListIndexLabel");
        map.put("Public profile name", "pkcs11.profileNamePrompt");
        map.put("Absolute native library path", "pkcs11.libraryPathPrompt");
        map.put("Non-negative integer", "pkcs11.slotListIndexPrompt");
        map.put("New profile", "pkcs11.new");
        map.put("Save profile", "pkcs11.save");
        map.put("Delete profile", "pkcs11.delete");
        map.put("Diagnose", "pkcs11.diagnose");
        map.put("Inventory", "pkcs11.inventory");
        map.put("Cancel", "pkcs11.cancel");
        map.put("Ready", "pkcs11.ready");
        map.put("Public inventory results will appear here.", "pkcs11.resultPrompt");
        return map;
    }

    /**
     * ICSF / CCA native key tokens: the single-token analyzer and the batch analysis.
     *
     * <p>Its own slice with its own {@code icsf.*} namespace, in the manner of the
     * PKCS#11 profiles pane. Deliberately separate from the TR-31 texts: TR-31 key
     * blocks and CCA native key tokens are different formats and must not read as
     * one feature in the interface.</p>
     */
    public static Map<String, String> icsf() {
        Map<String, String> map = common();

        // --- single-token analyzer ----------------------------------------
        map.put("🖥 ICSF / CCA Key Token Analyzer", "icsf.token.title");
        map.put("Analyses one IBM z/OS ICSF / CCA native key token: scope, algorithm, key type, "
                + "length and effective strength, key material state, wrapping, exportability, "
                + "Control Vector, TVV, MKVP and pedigree. These are CCA native tokens, not TR-31 "
                + "key blocks.", "icsf.token.help");
        map.put("⚠ This analysis decrypts nothing: protected key material is only recoverable "
                + "inside the cryptographic coprocessor, under its master key. Reports saved from "
                + "here do carry the token in full in hexadecimal, so handle them with the same "
                + "care as the dump they came from.", "icsf.token.security");
        map.put("⚠ Saved reports carry the token in full in hexadecimal: handle them like the dump they came from.",
                "icsf.token.saveWarning");
        map.put("Provenance:", "icsf.token.provenance");
        map.put("Input format:", "icsf.token.inputFormat");
        map.put("Label:", "icsf.token.label");
        map.put("Optional: names this token in History, e.g. CKDS PROD · DATAENC.ZPK.001",
                "icsf.token.labelPrompt");
        map.put("Provenance is not derivable from the bytes, so it is declared, not detected. It "
                + "changes how an absent MKVP or TVV is read: normal in a raw non-KDSR CKDS "
                + "record, anomalous in one returned by Key Record Read.", "icsf.token.provenanceHelp");
        map.put("Key token (hexadecimal):", "icsf.token.input");
        map.put("01 AF 02 ... — or paste the two host rows, high digits above and low digits below",
                "icsf.token.inputPrompt");
        map.put("Analyze token", "icsf.token.analyze");
        map.put("Save Report…", "icsf.token.save");
        map.put("Load .bin File…", "icsf.token.loadBinary");
        map.put("Examples", "icsf.token.examples");
        map.put("Summary card", "icsf.token.summary");
        map.put("Field", "icsf.token.columnField");
        map.put("Value", "icsf.token.columnValue");
        map.put("Explanation", "icsf.token.columnDetail");
        map.put("Field by field", "icsf.token.detail");
        map.put("The full analysis will appear here.", "icsf.token.detailPrompt");

        // --- batch analysis ------------------------------------------------
        map.put("🖥 ICSF / CCA Batch Analysis", "icsf.batch.title");
        map.put("Analyses many ICSF / CCA key tokens at once and produces statistics, audit "
                + "findings and a normalized inventory. It reinterprets nothing: every verdict "
                + "comes from the single-token analyzer, so the two views cannot disagree.",
                "icsf.batch.help");
        map.put("⚠ This batch decrypts nothing: protected key material is only recoverable inside "
                + "the cryptographic coprocessor, under its master key. Its outputs do carry the "
                + "tokens in full in hexadecimal, so the files it writes must be handled with the "
                + "same care as the dump they came from.", "icsf.batch.security");
        map.put("Reading:", "icsf.batch.reading");
        map.put("Automatic reading decides block by block, trying all three shapes and keeping the "
                + "one that produces tokens which genuinely analyse. Force a shape when a block is "
                + "being read the wrong way.", "icsf.batch.readingHelp");
        map.put("Key tokens — one per line, two host rows per token, or one block of stacked hex. "
                + "Blank lines separate blocks; lines starting with # are ignored; LABEL|hex is "
                + "accepted.", "icsf.batch.inputLabel");
        map.put("MY.KEY.01|020000000100C000... — one per line, or two host rows, or one stacked block",
                "icsf.batch.inputPrompt");
        map.put("Analyze batch", "icsf.batch.analyze");
        map.put("Load File…", "icsf.batch.loadFile");
        map.put("Load Example Batch", "icsf.batch.loadSample");
        map.put("Save Report (.txt)…", "icsf.batch.saveText");
        map.put("Save Inventory (.csv)…", "icsf.batch.saveCsv");
        map.put("For labelled TXT files, select the reading above. Repeat a label on its own line followed by one hex line or two host rows (high then low). Blank lines may separate records.", "icsf.batch.labelHint");
        map.put("Save History (.json)…", "icsf.batch.saveHistory");
        map.put("Save Snapshot (.json)…", "icsf.batch.saveSnapshot");
        map.put("Include the full per-token detail in the saved .txt (turn off for large batches: "
                + "a whole CKDS runs to tens of megabytes)", "icsf.batch.includeDetail");
        map.put("Cancel", "icsf.batch.cancel");
        map.put("Export profile:", "icsf.batch.profile");
        map.put("By default the summary omits labels, tokens, Control Vectors, TVVs and MKVPs. "
                + "Treat labeled files as confidential. You can choose columns when saving CSV.", "icsf.batch.profileHelp");
        map.put("Statistics", "icsf.batch.tabStatistics");
        map.put("Findings", "icsf.batch.tabFindings");
        map.put("Inventory", "icsf.batch.tabInventory");
        map.put("Report", "icsf.batch.tabReport");
        map.put("Dimension", "icsf.batch.statDimension");
        map.put("Tokens", "icsf.batch.statCount");
        map.put("Share", "icsf.batch.statPercent");
        map.put("Severity", "icsf.batch.findingSeverity");
        map.put("Code", "icsf.batch.findingCode");
        map.put("What it is", "icsf.batch.findingTitle");
        map.put("Double-click a finding to filter the inventory by it.", "icsf.batch.findingHint");
        map.put("Select a finding to read what it is and what to do about it.",
                "icsf.batch.findingDetailPrompt");
        map.put("Filter:", "icsf.batch.filter");
        map.put("label, key type, finding…", "icsf.batch.filterPrompt");
        map.put("Clear filter", "icsf.batch.clearFilter");
        map.put("Export in TR-31 as:", "icsf.batch.tr31Label");
        map.put("Hide the ones that cannot", "icsf.batch.tr31Hide");
        map.put("TR-31 export", "icsf.token.tr31Tab");
        map.put("Next to the key, a TR-31 block carries a code that tells the other system what the key "
                + "is for: its usage. ICSF does not let you choose any of them: it depends on the type "
                + "of the key.", "icsf.token.tr31Help");
        map.put("Looking for a particular usage?", "icsf.token.tr31Title");
        map.put("Choose one to see what key it asks for", "icsf.token.tr31Prompt");
        map.put("Paste a key token and press Analyze.", "icsf.token.noAnalysis");
        map.put("The report, exactly as it is saved, so it can be read without leaving the "
                + "application.", "icsf.batch.reportPrompt");
        map.put("This is the report without the per-token detail — exactly what the .txt carries "
                + "when the detail box below is unchecked. With it checked, the saved file adds "
                + "the full card for every token behind this.", "icsf.batch.reportScope");

        map.put("Open detail", "icsf.batch.openDetail");
        map.put("Double-click a row, or select one and press Open detail, to read that token's "
                + "full card.", "icsf.batch.inventoryHint");
        map.put("Token detail", "icsf.batch.tabDetail");
        map.put("Double-click an inventory row, or select one and press Open detail.",
                "icsf.batch.detailPlaceholder");
        map.put("This detail carries the full token in hexadecimal: do not paste it into "
                + "tickets or chats.", "icsf.batch.detailWarning");
        map.put("Back to inventory", "icsf.batch.backToInventory");

        // --- inventory comparison -------------------------------------------
        map.put("⇄ ICSF / CCA Inventory Comparison", "icsf.compare.title");
        map.put("Compares two saved inventory snapshots, before and after a change, and reports "
                + "what was added, removed or changed. Entries are matched by their declared label "
                + "only, never by token bytes or by how alike they look.", "icsf.compare.help");
        map.put("The comparison checks that the report is coherent; it does not prove that the "
                + "change is legitimate or that the inventory is complete. A snapshot holds "
                + "inventory identifiers (labels) and verdict codes, never tokens.",
                "icsf.compare.security");
        map.put("Before", "icsf.compare.before");
        map.put("After", "icsf.compare.after");
        map.put("Load Snapshot…", "icsf.compare.load");
        map.put("Use Current Batch", "icsf.compare.useBatch");
        map.put("Nothing loaded.", "icsf.compare.empty");
        map.put("Compare", "icsf.compare.run");
        map.put("Save Comparison Report (.txt)…", "icsf.compare.saveText");
        map.put("Save Comparison Result (.csv)…", "icsf.compare.saveCsv");
        map.put("The shareable summary keeps counts only: no ids, no field values. It is not an "
                + "anonymisation: your classification rules still apply. The local detail adds the "
                + "ids and every verdict before and after.", "icsf.compare.profileHelp");
        map.put("Category:", "icsf.compare.filter");
        map.put("Category", "icsf.compare.colKind");
        map.put("Id", "icsf.compare.colId");
        map.put("Changed columns", "icsf.compare.colChanged");
        map.put("Priority", "icsf.compare.colPriority");
        map.put("Select a row to see what changed.", "icsf.compare.detailPrompt");
        map.put("Warnings:", "icsf.compare.warnings");

        return map;
    }

    public static Map<String, String> certificates() {
        Map<String, String> map = common();
        map.put("📜 Generate Certificate", "module.cert.generate");
        map.put("Organization:", "module.cert.organization");
        map.put("Org. Unit:", "module.cert.orgUnit");
        map.put("Country:", "module.cert.country");
        map.put("State:", "module.cert.state");
        map.put("Locality:", "module.cert.locality");
        map.put("Email:", "module.common.email");
        map.put("Validity (days):", "module.cert.validity");
        map.put("Key Type:", "module.cert.keyType");
        map.put("Sign Algorithm:", "module.cert.signAlgorithm");
        map.put("SAN DNS:", "module.cert.sanDns");
        map.put("SAN IP:", "module.cert.sanIp");
        map.put("Generate Certificate", "module.cert.generateCertificate");
        map.put("Generate CSR", "module.cert.generateCsr");
        map.put("🏛 Issue Certificate from CSR (Laboratory CA)", "module.cert.issue");
        map.put("Issue Laboratory Certificate", "module.cert.issueButton");
        map.put("🔍 Parse Certificate", "module.cert.parse");
        map.put("Paste PEM Certificate:", "module.cert.pastePem");
        map.put("Certificate format:", "module.cert.format");
        map.put("Parse Certificate", "module.cert.parseButton");
        map.put("⚖ Compare Certificates", "module.cert.compare");
        map.put("Compare Certificates", "module.cert.compareButton");
        map.put("🛡 Validate Certificate", "module.cert.validate");
        map.put("Validate Certificate", "module.cert.validateButton");
        map.put("Validation Report", "module.cert.validationReport");
        map.put("🔗 Validate Chain", "module.cert.validateChain");
        map.put("Validate Chain", "module.cert.validateChainButton");
        map.put("Exportar informe (Markdown)", "module.cert.exportChainMarkdown");
        map.put("🚫 CRL Management", "module.cert.crl");
        map.put("Generate Empty CRL", "module.cert.generateCrl");
        map.put("Revoke & Update CRL", "module.cert.updateCrl");
        map.put("📄 PAdES PDF Signatures", "module.cert.pades");
        map.put("📦 ASiC-S Containers", "module.cert.asic");
        map.put("📦 CMS Operations", "module.cert.cms");
        map.put("Load Token Keys", "module.cert.loadTokenKeys");
        map.put("Output / Result:", "module.cert.outputResult");
        map.put("Validate revocation online (OCSP/CRL)", "module.cms.onlineRevocation");
        return map;
    }

    public static Map<String, String> generic() {
        Map<String, String> map = common();
        map.putAll(resultCard());
        map.put("🛠 Key & Certificate Format Workbench", "module.generic.workbench");
        map.put("🔐 Hashing", "module.generic.hashing");
        map.put("Calculate Hash", "module.generic.calculateHash");
        map.put("📦 Batch Runner", "module.generic.batch");
        map.put("Run Batch", "module.generic.runBatch");
        map.put("Dry Run", "module.generic.dryRun");
        map.put("Load CSV / JSON Lines…", "module.generic.loadBatch");
        map.put("Export Results…", "module.generic.exportResults");
        map.put("🔄 File Conversion", "module.generic.fileConversion");
        map.put("Convert File", "module.generic.convertFile");
        map.put("Compare Files (streaming)", "module.generic.compareFiles");
        map.put("Preview First 4 KiB", "module.generic.preview");
        map.put("🔤 Manual Conversion", "module.generic.manualConversion");
        map.put("Convert Data", "module.generic.convertData");
        map.put("Compress", "module.generic.compress");
        map.put("Decompress", "module.generic.decompress");
        map.put("Bit shift (hex):", "module.generic.bitShift");
        map.put("Shift left", "module.generic.shiftLeft");
        map.put("Shift right", "module.generic.shiftRight");
        map.put("Extract trace hex", "module.generic.extractTraceHex");
        map.put("Check Digit:", "module.generic.checkDigit");
        map.put("Validation Result:", "module.generic.validationResult");
        map.put("Runs safe, deterministic transformations. Input must contain an input column; no secret keys are accepted.", "module.batch.help");
        map.put("Key (Hex):", "module.batch.keyHex");
        map.put("IV/Nonce:", "module.batch.ivNonce");
        map.put("AAD:", "module.batch.aad");
        map.put("Hex (Req. for CBC)", "module.batch.ivPrompt");
        map.put("Hex (Optional for AEAD)", "module.batch.aadPrompt");
        map.put("32 bytes (only in memory)", "module.batch.keyPrompt");
        map.put("Charset:", "module.batch.charset");
        map.put("Stop on error", "module.batch.stopOnError");
        map.put("Compact records", "module.batch.compact");
        map.put("Load CSV / JSON Lines…", "module.generic.loadBatch");
        map.put("Export Results…", "module.generic.exportResults");
        return map;
    }

    public static Map<String, String> processDesigner() {
        Map<String, String> map = common();
        map.put("🧩 Process Designer", "module.process.title");
        map.put("Compose safe workflows by dragging blocks and connecting them. Process files store configuration, never secret keys.", "module.process.help");
        map.put("Process:", "module.process.process");
        map.put("Untitled process", "module.process.untitled");
        map.put("Run", "module.process.run");
        map.put("Dry Run", "module.process.dryRun");
        map.put("Cancel", "module.common.cancel");
        map.put("Expand results", "module.process.expandResults");
        map.put("Reverse connection", "module.process.reverseConnection");
        map.put("Hide inspector", "module.process.hideInspector");
        map.put("Show inspector", "module.process.showInspector");
        map.put("Presets", "module.process.presets");
        map.put("Edit", "menu.edit");
        map.put("Save…", "module.common.save");
        map.put("Open…", "module.common.open");
        map.put("Inputs", "module.process.inputs");
        map.put("Conversions", "module.process.conversions");
        map.put("Crypto", "module.process.crypto");
        map.put("Outputs", "module.process.outputs");
        map.put("Console input", "module.process.consoleInput");
        map.put("File input", "module.process.fileInput");
        map.put("Console output", "module.process.consoleOutput");
        map.put("File output", "module.process.fileOutput");
        map.put("Node name", "module.process.nodeName");
        map.put("Describe this step", "module.process.nodePrompt");
        map.put("Text / console value", "module.process.textValue");
        map.put("File path", "module.process.filePath");
        map.put("Browse", "module.common.browse");
        map.put("Mode", "module.common.mode");
        map.put("Charset", "module.process.charset");
        map.put("Hash Algorithm", "module.process.hashAlgorithm");
        map.put("Algorithm/Mode", "module.process.algorithmMode");
        map.put("Username", "module.process.username");
        map.put("Password", "module.process.password");
        map.put("Key Format", "module.process.keyFormat");
        map.put("Manual Key (Secret)", "module.process.manualKey");
        map.put("Nonce / IV", "module.process.nonceIv");
        map.put("Auto-generate", "module.process.autoGenerate");
        map.put("Connected inputs", "module.process.connectedInputs");
        map.put("Cipher output", "module.process.cipherOutput");
        map.put("Key size (bits)", "module.process.keySize");
        map.put("PBKDF2 iterations", "module.process.pbkdf2Iterations");
        map.put("Generated key algorithm", "module.process.generatedKeyAlgorithm");
        map.put("Length (bytes)", "module.process.lengthBytes");
        map.put("Keystore path", "module.process.keystorePath");
        map.put("Keystore Type", "module.process.keystoreType");
        map.put("Alias", "module.process.alias");
        map.put("Keystore Password", "module.process.keystorePassword");
        map.put("Key Password", "module.process.keyPassword");
        map.put("Public Material Path", "module.process.publicMaterialPath");
        map.put("Material Type", "module.process.materialType");
        map.put("Secrets are not stored in process files.", "module.process.secretsNotStored");
        map.put("Save block settings", "module.process.saveBlock");
        map.put("Select 2 blocks to connect", "module.process.selectTwo");
        map.put("Connect to...", "module.process.connectTo");
        map.put("Reverse selected connection", "module.process.reverseSelected");
        map.put("Delete selected", "module.process.deleteSelected");
        map.put("Delete selected (Del)", "module.process.deleteSelectedShortcut");
        map.put("Delete selected connection (Del)", "module.process.deleteSelectedConnectionShortcut");
        map.put("Clear canvas", "module.process.clearCanvas");
        map.put("Execution status", "module.process.executionStatus");
        map.put("Step", "module.process.step");
        map.put("Operation", "module.process.operation");
        map.put("Input", "module.process.column.input");
        map.put("Output", "module.process.column.output");
        map.put("Status", "module.process.status");
        map.put("Duration", "module.process.duration");
        map.put("Execution results", "module.process.executionResults");
        map.put("Execution results and validation messages appear here.", "module.process.executionPrompt");
        map.put("Open in window", "module.process.openWindow");
        map.put("Focus mode", "module.process.focusMode");
        map.put("Exit focus mode", "module.process.exitFocusMode");
        map.put("Tidy layout", "module.process.tidy");
        map.put("Zoom in", "module.process.zoomIn");
        map.put("Zoom out", "module.process.zoomOut");
        map.put("Reset zoom", "module.process.zoomReset");
        map.put("Fit to content", "module.process.zoomFit");
        map.put("Grid", "module.process.grid");
        map.put("Snap to grid", "module.process.snapToGrid");
        map.put("Undo", "module.process.undo");
        map.put("Redo", "module.process.redo");
        map.put("Duplicate", "module.process.duplicate");
        map.put("Open in Workbench", "module.process.launchWorkbench");
        map.put("Search palette…", "module.process.searchPalette");
        map.put("Palette", "module.process.palette");
        map.put("Plumbing", "module.process.category.plumbing");
        map.put("Utilities", "module.process.category.utilities");
        map.put("Connect to port: {0}", "module.process.connectToPort");
        map.put("Target node has multiple candidate ports ({0}). Drop connection onto a specific port handle.", "module.process.feedback.ambiguousPorts");
        return map;
    }

    public static Map<String, String> history() {
        Map<String, String> map = common();
        map.put("Recent Operations", "module.history.title");
        map.put("Values:", "module.history.values");
        map.put("⚠ Unsafe lab: sensitive values are visible", "module.history.unsafe");
        map.put("Filter:", "module.history.filter");
        map.put("Operation, date or property", "module.history.filterPrompt");
        map.put("Module:", "module.history.module");
        map.put("All modules", "module.history.allModules");
        map.put("Clear filters", "module.history.clearFilters");
        map.put("Compare 2", "module.history.compareTwo");
        map.put("Edit Label…", "module.history.editLabel");
        map.put("Delete Selected", "module.history.deleteSelected");
        map.put("Import Recipe", "module.history.importRecipe");
        map.put("Clear History", "module.history.clear");
        map.put("Open Selected Value", "module.history.openValue");
        map.put("Add Output to Shelf", "module.history.addShelf");
        map.put("Copy Selected Value", "module.history.copyValue");
        map.put("The selected ones…", "module.history.exportSelected");
        map.put("All the ones shown…", "module.history.exportVisible");
        map.put("Copy report as Markdown", "module.history.copyReport");
        map.put("Recipe to run it again…", "module.history.exportRecipe");
        map.put("Time", "module.history.time");
        map.put("Operation", "module.history.operation");
        map.put("Action", "module.history.action");
        map.put("Operation Details", "module.history.details");
        map.put("Property", "module.history.property");
        map.put("Value", "module.history.value");
        map.put("Class", "module.history.class");
        return map;
    }

    public static Map<String, String> clipboardShelf() {
        Map<String, String> map = common();
        map.put("Stores, tags, annotates and compares results generated or copied during this session.", "module.shelf.help");
        map.put("Search label, operation, tag, note...", "module.shelf.searchPrompt");
        map.put("Open Copy Window", "module.shelf.openCopy");
        map.put("Clear Shelf", "module.shelf.clear");
        map.put("No saved laboratory results yet", "module.shelf.empty");
        map.put("Time", "module.shelf.time");
        map.put("Label", "module.shelf.label");
        map.put("Source", "module.shelf.source");
        map.put("Algorithm", "module.shelf.algorithm");
        map.put("Format", "module.shelf.format");
        map.put("Class", "module.shelf.class");
        map.put("Tags", "module.shelf.tags");
        map.put("Preview", "module.shelf.preview");
        map.put("Entry Details", "module.shelf.details");
        map.put("⚠️ Contains sensitive data", "module.shelf.sensitive");
        map.put("Pin", "module.shelf.pin");
        map.put("Edit Note & Tags", "module.shelf.editNoteTags");
        map.put("Compare...", "module.shelf.compare");
        map.put("Use in...", "module.shelf.useIn");
        map.put("Copy", "module.shelf.copy");
        map.put("Open Expanded", "module.shelf.openExpanded");
        map.put("Rename", "module.shelf.rename");
        map.put("Delete", "module.shelf.delete");
        map.put("Reset", "module.common.reset");
        return map;
    }

    public static Map<String, String> compareResults() {
        Map<String, String> map = common();
        map.put("Compare Laboratory Results", "module.compare.title");
        map.put("Zero-crypto side-by-side comparison of stored result snapshots.", "module.compare.help");
        map.put("Property", "module.compare.property");
        map.put("Item 1", "module.compare.item1");
        map.put("Item 2", "module.compare.item2");
        map.put("Label", "module.compare.label");
        map.put("Source Operation", "module.compare.source");
        map.put("Algorithm", "module.compare.algorithm");
        map.put("Timestamp", "module.compare.timestamp");
        map.put("Format / Size", "module.compare.formatSize");
        map.put("Classification", "module.compare.classification");
        map.put("SHA-256 Hash", "module.compare.sha256");
        map.put("Diff Details", "module.compare.diffDetails");
        map.put("Export Comparison Report...", "module.compare.export");
        map.put("Close", "module.common.close");
        map.put("Reset", "module.common.reset");
        return map;
    }

    public static Map<String, String> pqc() {
        Map<String, String> map = common();
        map.put("🔑 PQC Key Generation", "module.pqc.keyGeneration");
        map.put("Algorithm (NIST Standards):", "module.pqc.algorithmNist");
        map.put("Generate Key Pair", "module.pqc.generatePair");
        map.put("Import PEM Keys...", "module.pqc.importPem");
        map.put("Export Public...", "module.pqc.exportPublic");
        map.put("Export Private...", "module.pqc.exportPrivate");
        map.put("Use from Shelf", "module.common.useShelf");
        map.put("Public Key", "module.pqc.publicKey");
        map.put("Private Key", "module.pqc.privateKey");
        map.put("Key Details", "module.pqc.keyDetails");
        map.put("🔏 PQC Sign / Verify", "module.pqc.signVerify");
        map.put("Data to Sign (UTF-8):", "module.pqc.dataToSign");
        map.put("Sign Data", "module.pqc.signData");
        map.put("Signature (Hex):", "module.pqc.signatureHex");
        map.put("Verify Signature (Paste Hex):", "module.pqc.verifySignatureHex");
        map.put("Paste Signature", "module.pqc.pasteSignature");
        map.put("Verify Signature", "module.pqc.verifySignature");
        map.put("🎓 KEM Educational Demo (Alice & Bob)", "module.pqc.kemDemo");
        map.put("This demo illustrates the Key Encapsulation Mechanism (KEM). It is not a full communication protocol.", "module.pqc.kemHelp");
        map.put("1. Alice generates a key pair (uses the ML-KEM key generated above).", "module.pqc.aliceStep");
        map.put("KEM algorithm:", "module.pqc.kemAlgorithm");
        map.put("2. Bob uses Alice's public key to encapsulate a shared secret.", "module.pqc.bobStep");
        map.put("Bob: Encapsulate Shared Secret", "module.pqc.encapsulate");
        map.put("Encapsulation Ciphertext sent to Alice (Hex):", "module.pqc.ciphertextHex");
        map.put("Bob's Shared Secret (Hex):", "module.pqc.bobSecretHex");
        map.put("3. Alice decapsulates the ciphertext using her private key.", "module.pqc.aliceDecapsulateStep");
        map.put("Alice: Decapsulate Ciphertext", "module.pqc.decapsulate");
        map.put("Alice's Shared Secret (Hex):", "module.pqc.aliceSecretHex");
        map.put("Generate an ML-KEM key pair to begin.", "module.pqc.kemEmpty");
        map.put("⏱️ Benchmark & Performance", "module.pqc.benchmark");
        map.put("Run Benchmark", "module.pqc.runBenchmark");
        return map;
    }

    public static Map<String, String> xmlSecurity() {
        Map<String, String> map = common();
        map.put("📝 Sign XML (XAdES)", "module.xml.signTitle");
        map.put("XML File to Sign:", "module.xml.inputFile");
        map.put("Signature Source:", "module.xml.signatureSource");
        map.put("Local KeyStore / PEM", "module.xml.localSource");
        map.put("Connected PKCS#11 Token", "module.xml.tokenSource");
        map.put("PKCS#12 / JKS / PEM KeyStore:", "module.xml.keyStore");
        map.put("KeyStore Password:", "module.xml.keyStorePassword");
        map.put("Key Alias (Select Key):", "module.xml.keyAlias");
        map.put("Load Keys", "module.xml.loadKeys");
        map.put("Signature Level:", "module.xml.signatureLevel");
        map.put("Signature Packaging:", "module.xml.signaturePackaging");
        map.put("TSA (required for T/LT/LTA):", "module.xml.tsa");
        map.put("Select a preset or enter your corporate TSA URL", "module.xml.tsaPrompt");
        map.put("Save TSA", "module.xml.saveTsa");
        map.put("Test TSA", "module.xml.testTsa");
        map.put("TSA Auth:", "module.xml.tsaAuth");
        map.put("TSA Profile:", "module.xml.tsaProfile");
        map.put("Saved TSA profile", "module.xml.savedTsaProfile");
        map.put("Save New Profile:", "module.xml.saveNewProfile");
        map.put("Profile name", "module.xml.profileName");
        map.put("Save Profile", "module.xml.saveProfile");
        map.put("Sign XML", "module.xml.sign");
        map.put("Signed XML Output:", "module.xml.signedOutput");
        map.put("Save Signed XML...", "module.xml.saveSigned");
        map.put("🔬 Inspect Signed XML", "module.xml.inspectTitle");
        map.put("Signed XML to inspect (local structural analysis, no validation):", "module.xml.inspectHelp");
        map.put("Open XML...", "module.xml.openXml");
        map.put("Inspect Signed XML", "module.xml.inspect");
        map.put("Signature structure report:", "module.xml.structureReport");
        map.put("⏱ RFC 3161 Timestamp", "module.xml.timestampTitle");
        map.put("File to timestamp:", "module.xml.timestampFile");
        map.put("Imprint hash:", "module.xml.imprintHash");
        map.put("TSA URL:", "module.xml.tsaUrl");
        map.put("Request Timestamp", "module.xml.requestTimestamp");
        map.put("Save Token...", "module.xml.saveToken");
        map.put("Saved token to inspect (opt):", "module.xml.savedToken");
        map.put("TrustStore (optional):", "module.xml.trustStoreOptional");
        map.put("TrustStore Path:", "module.xml.trustStorePath");
        map.put("Inspect Token", "module.xml.inspectToken");
        map.put("Validate Token", "module.xml.validateToken");
        map.put("RFC 3161 token report:", "module.xml.timestampReport");
        map.put("🔍 Verify XML (XAdES)", "module.xml.verifyTitle");
        map.put("Paste Signed XML Content:", "module.xml.pasteSigned");
        map.put("TrustStore Profile (opt):", "module.xml.trustStoreProfile");
        map.put("Saved KeyStore profile", "module.xml.savedKeyStore");
        map.put("TrustStore Password:", "module.xml.trustStorePassword");
        map.put("Verify XML", "module.xml.verify");
        map.put("Verification Report:", "module.xml.verificationReport");
        return map;
    }

    public static Map<String, String> asn1() {
        Map<String, String> map = common();
        map.put("Clear", "module.common.clear");
        map.put("Reset Defaults", "module.common.resetDefaults");
        map.put("Ready", "module.common.ready");
        return map;
    }

    public static Map<String, String> wssSecurity() {
        Map<String, String> map = common();
        map.put("🔐 Sign SOAP (WSS)", "module.wss.signTitle");
        map.put("SOAP 1.1/1.2 · X.509 BinarySecurityToken + SecurityTokenReference", "module.wss.signHelp");
        map.put("SOAP XML to Sign:", "module.wss.soapToSign");
        map.put("Paste SOAP XML here...", "module.wss.soapPrompt");
        map.put("Load from File...", "module.wss.loadFile");
        map.put("Signature Algorithm:", "module.wss.signatureAlgorithm");
        map.put("Timestamp Options:", "module.wss.timestampOptions");
        map.put("Add wsu:Timestamp", "module.wss.addTimestamp");
        map.put("Validity (min):", "module.wss.validity");
        map.put("Protect Timestamp", "module.wss.protectTimestamp");
        map.put("KeyStore (JKS/PKCS12):", "module.wss.keyStore");
        map.put("KeyStore Password:", "module.wss.keyStorePassword");
        map.put("Key Alias:", "module.wss.keyAlias");
        map.put("Load Keys", "module.wss.loadKeys");
        map.put("Private Key Password:", "module.wss.privateKeyPassword");
        map.put("Leave blank if same as KeyStore", "module.wss.privateKeyPrompt");
        map.put("Sign SOAP Body", "module.wss.signBody");
        map.put("Signed SOAP Output:", "module.wss.signedOutput");
        map.put("Save Signed XML...", "module.wss.saveSigned");
        map.put("✅ Verify SOAP (WSS)", "module.wss.verifyTitle");
        map.put("The SOAP version and embedded X.509 token are detected automatically.", "module.wss.verifyHelp");
        map.put("Paste Signed SOAP XML Content:", "module.wss.pasteSigned");
        map.put("Trusted Certificate:", "module.wss.trustedCertificate");
        map.put("Verify SOAP Signature", "module.wss.verifySignature");
        map.put("Verification Report:", "module.wss.verificationReport");
        map.put("👤 Add UsernameToken (WSS)", "module.wss.usernameTitle");
        map.put("Adds credentials to wsse:Security. This is authentication data, not a cryptographic signature.", "module.wss.usernameHelp");
        map.put("SOAP XML:", "module.wss.soapXml");
        map.put("Username:", "module.wss.username");
        map.put("Password:", "module.wss.password");
        map.put("Password format:", "module.wss.passwordFormat");
        map.put("Add UsernameToken", "module.wss.addUsername");
        map.put("SOAP Output:", "module.wss.soapOutput");
        map.put("Save SOAP XML...", "module.wss.saveSoap");
        map.put("🔎 Verify UsernameToken (WSS)", "module.wss.verifyUsernameTitle");
        map.put("Checks username/password, nonce encoding and Created freshness. It does not validate a SOAP signature or TLS.", "module.wss.verifyUsernameHelp");
        map.put("SOAP XML with UsernameToken:", "module.wss.soapWithUsername");
        map.put("Expected username:", "module.wss.expectedUsername");
        map.put("Expected password:", "module.wss.expectedPassword");
        map.put("Max token age (sec):", "module.wss.maxAge");
        map.put("Verify UsernameToken", "module.wss.verifyUsername");
        map.put("🔒 Encrypt SOAP Body (WSS)", "module.wss.encryptTitle");
        map.put("Encrypts the SOAP Body content with a fresh AES key and transports that key with the recipient RSA certificate.", "module.wss.encryptHelp");
        map.put("Recipient Certificate:", "module.wss.recipientCertificate");
        map.put("Data encryption:", "module.wss.dataEncryption");
        map.put("Key transport:", "module.wss.keyTransport");
        map.put("Encrypt SOAP Body", "module.wss.encryptBody");
        map.put("Encrypted SOAP Output:", "module.wss.encryptedOutput");
        map.put("Encryption Report:", "module.wss.encryptionReport");
        map.put("Save Encrypted XML...", "module.wss.saveEncrypted");
        map.put("🔓 Decrypt SOAP Body (WSS)", "module.wss.decryptTitle");
        map.put("Decrypts EncryptedKey and EncryptedData using an RSA private key from PKCS#12/JKS.", "module.wss.decryptHelp");
        map.put("Encrypted SOAP XML:", "module.wss.encryptedXml");
        map.put("Decryption KeyStore:", "module.wss.decryptionKeyStore");
        map.put("KeyStore password:", "module.wss.keyStorePasswordLower");
        map.put("Private key password:", "module.wss.privateKeyPasswordLower");
        map.put("If different", "module.wss.ifDifferent");
        map.put("Decrypt SOAP Body", "module.wss.decryptBody");
        map.put("Decrypted SOAP Output:", "module.wss.decryptedOutput");
        map.put("Decryption Report:", "module.wss.decryptionReport");
        map.put("Save Decrypted XML...", "module.wss.saveDecrypted");
        return map;
    }

    public static Map<String, String> wallet() {
        Map<String, String> map = common();
        map.put("Wallet / eIDAS 2 — credential formats and trust infrastructure", "module.wallet.subtitle");
        map.put("SD-JWT VC (RFC 9901), mdoc / mDL (ISO/IEC 18013-5), Token Status List, eIDAS certificate profiles (TS 119 412-6, TS 119 411-8) and Trusted Lists (TS 119 612). Everything is local: no issuer metadata, JWKS, status list or trusted list is ever fetched. Nothing here decides qualification — a trusted list does that, not the bytes.",
                "module.wallet.disclaimer");
        map.put("SD-JWT VC", "module.wallet.sdJwtTitle");
        map.put("mdoc / mDL", "module.wallet.mdocTitle");
        map.put("Token Status List", "module.wallet.statusListTitle");
        map.put("eIDAS certificate profiles", "module.wallet.eidasCertTitle");
        map.put("Trusted List", "module.wallet.trustedListTitle");
        map.put("Trusted Entity List (TS 119 602 JSON):", "module.wallet.trustedEntityListJsonLabel");
        map.put("Paste the TS 119 602 JSON or compact JAdES", "module.wallet.trustedEntityListJsonPrompt");
        map.put("List signer certificate (PEM or Base64 DER, optional):", "module.wallet.trustedEntityListSignerCertLabel");
        map.put("Certificate to find in this JSON list (PEM or Base64 DER, optional):", "module.wallet.trustedEntityListSearchCertLabel");
        map.put("Inspect JSON", "module.wallet.trustedEntityListJsonInspect");
        map.put("CBOR", "module.wallet.cborTitle");
        map.put("Issue", "module.wallet.issue");
        map.put("Present", "module.wallet.present");
        map.put("Verify and inspect", "module.wallet.verifyAndInspect");
        map.put("Verify", "module.wallet.verify");
        map.put("Inspect", "module.wallet.inspect");
        map.put("Resolve", "module.wallet.resolve");
        map.put("From JSON", "module.wallet.fromJson");
        map.put("PSD2 dynamic linking: what the payer authenticates has to be this payment, so a captured authentication cannot be replayed against another. The wallet signs the hash of the transaction inside the Key Binding JWT; verifying that hash is verifying what the user agreed to. Two authentication factors are counted as categories, not as tokens.",
                "module.wallet.scaHelp");
        map.put("XAdES, PAdES, CAdES and ASiC through one validator. The baseline level is the answer, not a detail: B-B proves who signed, B-T adds when, B-LT carries its revocation evidence so it survives the certificate expiring, B-LTA keeps that provable as algorithms age. Without a trust anchor the chain ends nowhere and the result stays INDETERMINATE.",
                "module.wallet.adesHelp");
        map.put("Claims are taken as JSON, which cannot express CBOR tags, so elements are issued untagged. A real birth date carries tag 1004: documents from here exercise the digest and signature machinery and are not byte-identical to an issuer's.",
                "module.wallet.mdocHelp");
        map.put("Reads qcStatements (EN 319 412-5), PSD2 roles (TS 119 495), the PID, Wallet and PSBEAA provider identifiers of TS 119 412-6, and the wallet-relying party access policies of TS 119 411-8. Findings carry the clause identifier they come from. This describes the certificate; qualification is decided by a trusted list.",
                "module.wallet.eidasCertHelp");
        map.put("A signature check here establishes that the list is intact, not that its publisher was entitled to publish it: a forged list verifies against its own key just as well. Authority comes from checking the signing certificate against the List of Trusted Lists and the Official Journal, by hand.",
                "module.wallet.trustedListHelp");
        map.put("Issuer private key (PEM, EC or RSA):",
                "module.wallet.lbl.issuerPrivateKeyPEM");
        map.put("Selectively disclosable paths (one per line; a [] suffix makes each element of an array disclosable):",
                "module.wallet.lbl.selectivelyDisclosablePathsOne");
        map.put("Credential type (vct, optional — set it to issue an SD-JWT VC):",
                "module.wallet.lbl.credentialTypeVctOptional");
        map.put("Claims to reveal (one per line; empty reveals all):",
                "module.wallet.lbl.claimsToRevealOne");
        map.put("Key binding — audience and nonce, both or neither:",
                "module.wallet.lbl.keyBindingAudienceAnd");
        map.put("Holder private key (PEM, for the Key Binding JWT):",
                "module.wallet.lbl.holderPrivateKeyPEM");
        map.put("Holder public key (PEM, optional — needed to verify key binding):",
                "module.wallet.lbl.holderPublicKeyPEM");
        map.put("Expected audience and nonce (optional):",
                "module.wallet.lbl.expectedAudienceAndNonce");
        map.put("Presentation (no key needed):",
                "module.wallet.lbl.presentationNoKeyNeeded");
        map.put("Issuer private key (PEM, EC):",
                "module.wallet.lbl.issuerPrivateKeyPEM");
        map.put("Document signer certificate (PEM) — travels as x5chain:",
                "module.wallet.lbl.documentSignerCertificatePEM");
        map.put("Device public key (PEM, optional) — bound into the MSO so a device signature can be tied to this document:",
                "module.wallet.lbl.devicePublicKeyPEM");
        map.put("Elements (JSON, keyed by namespace):",
                "module.wallet.lbl.elementsJSONKeyedBy");
        map.put("Issuer public key (PEM). Leave empty to use the certificate the document carries, which shows internal consistency and not provenance:",
                "module.wallet.lbl.issuerPublicKeyPEM");
        map.put("Statuses (comma or whitespace separated; 0 valid, 1 revoked, 2 suspended):",
                "module.wallet.lbl.statusesCommaOrWhitespace");
        map.put("List URI (goes in sub, and must match the credential's uri):",
                "module.wallet.lbl.listURIGoesIn");
        map.put("Issuer private key (PEM):",
                "module.wallet.lbl.issuerPrivateKeyPEM");
        map.put("Issuer public key (PEM, optional):",
                "module.wallet.lbl.issuerPublicKeyPEM");
        map.put("Certificate (PEM or base64 DER):",
                "module.wallet.lbl.certificatePEMOrBase64");
        map.put("Certificate to look up (PEM, optional):",
                "module.wallet.lbl.certificateToLookUp");
        map.put("Credential identifiers (comma separated):",
                "module.wallet.lbl.credentialIdentifiersCommaSeparated");
        map.put("Presentation (SD-JWT VC with its Key Binding JWT):",
                "module.wallet.lbl.presentationSDJWTVC");
        map.put("Transaction data entries, one per line — every one must be covered by the Key Binding JWT:",
                "module.wallet.lbl.transactionDataEntriesOne");
        map.put("Expected audience, nonce and response mode:",
                "module.wallet.lbl.expectedAudienceNonceAnd");
        map.put("Request object (a signed JAR, or the plain JSON request):",
                "module.wallet.lbl.requestObjectASigned");
        map.put("Verifier public key (PEM, optional):",
                "module.wallet.lbl.verifierPublicKeyPEM");
        map.put("File name — DSS picks its validator from the extension, so an ASiC handed over as \"document\" is read as a plain zip:",
                "module.wallet.lbl.fileNameDSSPicks");
        map.put("Signed document (base64 or hexadecimal):",
                "module.wallet.lbl.signedDocumentBase64Or");
        map.put("Inspect only", "module.wallet.btn.inspectOnly");
        map.put("Resolve index", "module.wallet.btn.resolveIndex");
        map.put("Describe list", "module.wallet.btn.describeList");
        map.put("Verify signature", "module.wallet.btn.verifySignature");
        map.put("Find certificate", "module.wallet.btn.findCertificate");
        map.put("To JSON", "module.wallet.btn.toJson");
        map.put("Build", "module.wallet.btn.build");
        map.put("Validate", "module.wallet.btn.validate");
        map.put("ETSI report", "module.wallet.btn.etsiReport");
        map.put("Encode", "module.wallet.btn.encode");
        map.put("SCA with the wallet (TS12)", "module.wallet.scaTitle");
        map.put("AdES validation", "module.wallet.adesTitle");
        map.put("Build transaction data", "module.wallet.buildTransactionData");
        map.put("Verify dynamic linking", "module.wallet.verifyDynamicLinking");
        map.put("Inspect an OpenID4VP request", "module.wallet.inspectOid4vp");
        map.put("Load Example", "module.wallet.loadExample");
        return map;
    }

    public static Map<String, String> cose() {
        Map<String, String> map = common();
        map.put("COSE (RFC 9052/9053) — CBOR-binary sibling of JOSE", "module.cose.subtitle");
        map.put("Sign (COSE_Sign1), authenticate (COSE_Mac0) or encrypt (COSE_Encrypt0) a CBOR message with one key. Signatures: ES256/384/512, PS256/384/512 and EdDSA (Ed25519).",
                "module.cose.disclaimer");
        map.put("COSE_Sign1", "module.cose.sign1Title");
        map.put("COSE_Mac0", "module.cose.mac0Title");
        map.put("COSE_Encrypt0", "module.cose.encrypt0Title");
        map.put("Sign", "module.cose.sign");
        map.put("Verify", "module.cose.verify");
        map.put("Create MAC", "module.cose.createMac");
        map.put("Verify MAC", "module.cose.verifyMac");
        return map;
    }

    public static Map<String, String> jose() {
        Map<String, String> map = common();
        map.put("JSON Web Token (JWT)", "module.jose.jwtTitle");
        map.put("Generate JWT", "module.jose.generateJwt");
        map.put("Template:", "module.jose.template");
        map.put("Select Template...", "module.jose.selectTemplate");
        map.put("Serialization:", "module.jose.serialization");
        map.put("Unencoded Payload (b64=false)", "module.jose.unencodedPayload");
        map.put("WARNING: May cause interoperability issues with standard parsers", "module.jose.unencodedWarning");
        map.put("Signing Key 1:", "module.jose.signingKey1");
        map.put("Import from File...", "module.jose.importFile");
        map.put("Signer 2 (Only for General JSON)", "module.jose.signer2");
        map.put("Algorithm 2:", "module.jose.algorithm2");
        map.put("Signing Key 2:", "module.jose.signingKey2");
        map.put("Claims Builder (Optional)", "module.jose.claimsBuilder");
        map.put("Issuer (iss):", "module.jose.issuer");
        map.put("Subject (sub):", "module.jose.subject");
        map.put("Audience (aud):", "module.jose.audience");
        map.put("Valid for:", "module.jose.validFor");
        map.put("hours", "module.jose.hours");
        map.put("Apply to Payload", "module.jose.applyPayload");
        map.put("Payload (JSON):", "module.jose.payloadJson");
        map.put("Generate Signed JWT", "module.jose.generateSigned");
        map.put("Decode / Validate JWT", "module.jose.validateJwt");
        map.put("JWT Token:", "module.jose.jwtToken");
        map.put("Verification Key:", "module.jose.verificationKey");
        map.put("Advanced Validation Settings", "module.jose.advancedValidation");
        map.put("Expected Issuer (iss):", "module.jose.expectedIssuer");
        map.put("Expected Audience (aud):", "module.jose.expectedAudience");
        map.put("Clock Skew (sec):", "module.jose.clockSkew");
        map.put("Check Expiration (exp/nbf/iat)", "module.jose.checkExpiration");
        map.put("Strict OIDC Profile", "module.jose.strictOidc");
        map.put("Verify & Decode", "module.jose.verifyDecode");
        map.put("Decode without validation", "module.jose.decodeOnly");
        map.put("No key required. Signature and claims are not checked.", "module.jose.decodeOnlyHint");
        map.put("Time tolerance in seconds for exp, nbf and iat checks.", "module.jose.clockSkewHint");
        map.put("Decoded Header:", "module.jose.decodedHeader");
        map.put("Decoded Payload:", "module.jose.decodedPayload");
        map.put("JWS Detached (External Payload)", "module.jose.detachedTitle");
        map.put("External Payload:", "module.jose.externalPayload");
        map.put("Generate Detached JWS", "module.jose.generateDetached");
        map.put("Verify Detached JWS", "module.jose.verifyDetached");
        map.put("Output / Result:", "module.jose.outputResult");
        map.put("JSON Web Keys (JWK)", "module.jose.jwkTitle");
        map.put("JWK Tools", "module.jose.jwkTools");
        map.put("Key Type:", "module.jose.keyType");
        map.put("Key ID (kid):", "module.jose.keyId");
        map.put("Calc Thumbprint", "module.jose.calcThumbprint");
        map.put("JWK Set (JWKS)", "module.jose.jwksTitle");
        map.put("New JWKS", "module.jose.newJwks");
        map.put("Load JWKS...", "module.jose.loadJwks");
        map.put("Key Rotation & Operations", "module.jose.rotation");
        map.put("Simulate Key Rotation:", "module.jose.simulateRotation");
        map.put("Add New Key to Set", "module.jose.addKey");
        map.put("Public Export:", "module.jose.publicExport");
        map.put("Show Public JWKS Only", "module.jose.publicOnly");
        map.put("JSON Web Encryption (JWE)", "module.jose.jweTitle");
        map.put("Encrypt", "module.jose.encrypt");
        map.put("Key Management:", "module.jose.keyManagement");
        map.put("Content:", "module.jose.content");
        map.put("Compress (DEF)", "module.jose.compress");
        map.put("Recipient Public Key:", "module.jose.recipientKey");
        map.put("Payload (Any String):", "module.jose.payloadAny");
        map.put("Encrypt & Generate JWE", "module.jose.generateJwe");
        map.put("Output (JWE):", "module.jose.jweOutput");
        map.put("Decrypt", "module.jose.decrypt");
        map.put("JWE Token:", "module.jose.jweToken");
        map.put("Private Key (PEM):", "module.jose.privatePem");
        map.put("Decrypt JWE", "module.jose.decryptJwe");
        map.put("Secret Format:", "module.jose.secretFormat");
        map.put("How an HMAC secret is read. Ignored for RSA/EC keys.", "module.jose.hmacSecretFormatHelp");
        map.put("How an OCT secret is read. Ignored for RSA/EC/OKP keys.", "module.jose.jwkSecretFormatHelp");
        map.put("How the HMAC signing secret and the dir key are read. Ignored for RSA/EC keys.", "module.jose.nestedSecretFormatHelp");
        map.put("PBES2 Iterations:", "module.jose.pbes2Iterations");
        map.put("How a shared secret (AES-KW, AES-GCMKW, dir) or PBES2 password is read. Ignored for RSA/EC keys.", "module.jose.secretFormatHelp");
        map.put("Recipient Key:", "module.jose.recipientKeyAny");
        map.put("Header Parameters (Optional)", "module.jose.headerParams");
        map.put("Type (typ):", "module.jose.typ");
        map.put("Content Type (cty):", "module.jose.cty");
        map.put("Party U Info (apu):", "module.jose.apu");
        map.put("Party V Info (apv):", "module.jose.apv");
        map.put("Custom Parameters:", "module.jose.customParams");
        map.put("AAD:", "module.jose.aad");
        map.put("Claim Checks:", "module.jose.claimChecks");
        map.put("Teaching scenarios:", "module.jose.scenario.label");
        map.put("Load scenario", "module.jose.scenario.load");
        map.put("Explanation by layer", "module.jose.explain.title");
        map.put("Private Key / Secret:", "module.jose.privateOrSecret");
        map.put("Visual Breakdown (Layer 6)", "module.jose.visualBreakdownLayer");
        map.put("Protected Header:", "module.jose.protectedHeader");
        map.put("Encrypted Key:", "module.jose.encryptedKey");
        map.put("Decrypted CEK (Hex):", "module.jose.decryptedCek");
        map.put("Initialization Vector (IV):", "module.jose.iv");
        map.put("Ciphertext (Truncated):", "module.jose.ciphertext");
        map.put("Authentication Tag:", "module.jose.authTag");
        map.put("Nested (Sign + Encrypt)", "module.jose.nested");
        map.put("1. Inner Token (Signed):", "module.jose.innerToken");
        map.put("2. Outer Token (Encrypted):", "module.jose.outerToken");
        map.put("Generate Nested JWT", "module.jose.generateNested");
        map.put("Decrypt & Verify Nested JWT", "module.jose.verifyNested");
        map.put("Token (Input/Output):", "module.jose.tokenIo");
        map.put("Inner Payload (Output):", "module.jose.innerPayload");
        map.put("JSON Web Algorithms (JWA)", "module.jose.jwaTitle");
        map.put("Supported Algorithms Registry", "module.jose.registry");
        map.put("Type", "module.jose.type");
        map.put("Description", "module.jose.description");
        map.put("Unified Token Inspector", "module.jose.inspector");
        map.put("Paste any JOSE token (JWS or JWE) to see a visual breakdown of its components.", "module.jose.inspectorHelp");
        map.put("Analyze Token", "module.jose.analyze");
        map.put("Expand Report", "module.jose.expandReport");
        map.put("Copy Report", "module.jose.copyReport");
        map.put("Visual Breakdown:", "module.jose.visualBreakdown");
        return map;
    }

    public static Map<String, String> payments() {
        Map<String, String> map = common();
        map.put("💳 CVV Operations (CVV/CVV2/iCVV)", "module.payments.cvvTitle");
        map.put("Type:", "module.payments.type");
        map.put("CVK A (Hex):", "module.payments.cvkA");
        map.put("CVK B (Hex):", "module.payments.cvkB");
        map.put("PAN:", "module.payments.pan");
        map.put("Expiry (YYMM):", "module.payments.expiry");
        map.put("Service Code:", "module.payments.serviceCode");
        map.put("ATC/Tracker:", "module.payments.atc");
        map.put("Generate CVV", "module.payments.generateCvv");
        map.put("Verify CVV", "module.payments.verifyCvv");
        map.put("Result will appear here...", "module.payments.resultPrompt");
        map.put("🔢 Clear PIN Blocks", "module.payments.clearPinTitle");
        map.put("Encode PIN Block", "module.payments.encodePinBlock");
        map.put("PIN (4-12 digits):", "module.payments.pinDigits");
        map.put("Format:", "module.payments.format");
        map.put("Decode PIN Block", "module.payments.decodePinBlock");
        map.put("PIN Block (Hex):", "module.payments.pinBlockHex");
        map.put("🔐 Encrypted PIN Blocks (ISO)", "module.payments.encryptedPinTitle");
        map.put("Encode", "module.payments.encode");
        map.put("PIN:", "module.payments.pin");
        map.put("Encryption Key (Hex):", "module.payments.encryptionKey");
        map.put("Decode", "module.payments.decode");
        map.put("Encrypted PIN Block (Hex):", "module.payments.encryptedPinBlock");
        map.put("Decryption Key (Hex):", "module.payments.decryptionKey");
        map.put("🔑 PIN Generation (IBM 3624)", "module.payments.ibmTitle");
        map.put("Generate PIN from Offset", "module.payments.generatePinOffset");
        map.put("PVK (Hex):", "module.payments.pvk");
        map.put("Conversion Table:", "module.payments.conversionTable");
        map.put("Offset (4-16 digits):", "module.payments.offset");
        map.put("Validation Data Config", "module.payments.validationConfig");
        map.put("Start Pos:", "module.payments.startPos");
        map.put("Length:", "module.payments.length");
        map.put("Pad Char:", "module.payments.padChar");
        map.put("Generate PIN", "module.payments.generatePin");
        map.put("Verify PIN", "module.payments.verifyPin");
        map.put("PIN to Verify:", "module.payments.pinToVerify");
        map.put("🔑 PIN Utilities (Offset & PVV)", "module.payments.utilitiesTitle");
        map.put("Generate Offset (IBM 3624)", "module.payments.generateOffset");
        map.put("Dec Table (16 digits):", "module.payments.decTable");
        map.put("Desired PIN:", "module.payments.desiredPin");
        map.put("Generate Offset", "module.payments.generateOffsetButton");
        map.put("Generate PVV (VISA)", "module.payments.generatePvv");
        map.put("PIN:", "module.payments.pin");
        map.put("PVK Index:", "module.payments.pvkIndex");
        map.put("Generate PVV", "module.payments.generatePvvButton");
        map.put("Derive PIN from PVV (VISA)", "module.payments.derivePvv");
        map.put("Target PVV:", "module.payments.targetPvv");
        map.put("Find PIN", "module.payments.findPin");
        map.put("🔐 DUKPT KSN, TDES & AES", "module.payments.dukptTitle");
        map.put("BDK (hex):", "module.payments.bdk");
        map.put("KSN (hex):", "module.payments.ksn");
        map.put("TDES key purpose:", "module.payments.tdesPurpose");
        map.put("AES key usage:", "module.payments.aesUsage");
        map.put("Inspect KSN / Derive Key", "module.payments.inspectDerive");
        map.put("AES DUKPT PIN block (ISO 9564-4, 16 bytes; lab):", "module.payments.aesPinBlockHelp");
        map.put("Process AES PIN block", "module.payments.processAesPin");
        map.put("🖥 payShield Host Command Bank", "module.payments.hsmHost.title");
        map.put("Compose and inspect host frames locally. The bank never opens a socket. Command bodies remain opaque unless their field layout has been verified from a primary manual or an external vector.", "module.payments.hsmHost.help");
        map.put("Message header:", "module.payments.hsmHost.header");
        map.put("Command code:", "module.payments.hsmHost.commandCode");
        map.put("Command body:", "module.payments.hsmHost.body");
        map.put("Message trailer (optional):", "module.payments.hsmHost.trailer");
        map.put("Header length for analysis:", "module.payments.hsmHost.headerLength");
        map.put("Two-byte TCP length prefix", "module.payments.hsmHost.tcpPrefix");
        map.put("Captured frame:", "module.payments.hsmHost.capturedFrame");
        map.put("Compose Command", "module.payments.hsmHost.compose");
        map.put("Analyze Command", "module.payments.hsmHost.analyzeCommand");
        map.put("Analyze Response", "module.payments.hsmHost.analyzeResponse");
        map.put("Load NC Example", "module.payments.hsmHost.loadExample");
        map.put("ISO 8583 Message Inspector", "module.payments.iso8583.title");
        map.put("Parse and build ISO 8583 messages with version-aware field dictionaries, bitmap and length encoding.", "module.payments.iso8583.help");
        map.put("Build input: one MTI line followed by field=value lines (for example, 3=000000).", "module.payments.iso8583.buildHelp");
        map.put("Profile:", "module.payments.iso8583.profile");
        map.put("Bitmap encoding:", "module.payments.iso8583.bitmapEncoding");
        map.put("Length encoding:", "module.payments.iso8583.lengthEncoding");
        map.put("Message, or build definition (MTI then one field=value per line):", "module.payments.iso8583.message");
        map.put("The MTI and one field per line: 0200, 3=000000, 11=123456", "module.payments.iso8583.messagePrompt");
        map.put("Parse message", "module.payments.iso8583.parse");
        map.put("Build message", "module.payments.iso8583.build");
        map.put("Report:", "module.payments.iso8583.report");
        map.put("The field-by-field report will appear here...", "module.payments.iso8583.reportPrompt");
        map.put("No ISO 8583 message was provided.", "module.payments.iso8583.emptyMessage");
        map.put("ISO 8583 {0} completed.", "module.payments.iso8583.completed");
        map.put("ISO 8583 operation failed: {0}", "module.payments.iso8583.error");
        map.put("Error: PIN and PAN are required.", "module.payments.error.pinPanRequired");
        map.put("Error: PIN must be 4–12 digits.", "module.payments.error.pinLength");
        map.put("Error: PAN must contain 13–19 digits.", "module.payments.error.panInvalid");
        map.put("Error: CVK A must be exactly 16 hexadecimal characters (8 bytes).", "module.payments.error.cvkAInvalid");
        map.put("Error: CVK B must be exactly 16 hexadecimal characters (8 bytes).", "module.payments.error.cvkBInvalid");
        map.put("Error: expiry date must use YYMM format (4 digits).", "module.payments.error.expiryInvalid");
        map.put("Error: service code must contain exactly 3 digits.", "module.payments.error.serviceCodeInvalid");
        map.put("Error: ATC is required for dCVV.", "module.payments.error.atcRequired");
        map.put("Error: ATC must contain 1–4 hexadecimal digits for dCVV.", "module.payments.error.atcInvalid");
        map.put("Error: MAC key and data are required.", "module.payments.error.macRequired");
        map.put("Error: MAC key must be exactly 32 hexadecimal characters (16 bytes).", "module.payments.error.macKeyInvalid");
        map.put("Error: MAC data must be hexadecimal.", "module.payments.error.macDataHex");
        map.put("Error: PIN block and PAN are required for PIN translation.", "module.payments.error.pinBlockPanRequired");
        map.put("Error: PIN, PAN and PVK are required to generate or verify a PVV.", "module.payments.error.pvvRequired");
        map.put("Error: PVV must use the configured numeric length.", "module.payments.error.pvvFormatInvalid");
        map.put("Error: PAN, expiry and service code are required for Track 2.", "module.payments.error.trackRequired");
        map.put("Error: Track data must start with %B for Track 1 or ; for Track 2.", "module.payments.error.trackFormatInvalid");
        return map;
    }

    public static Map<String, String> emv() {
        Map<String, String> map = common();
        map.put("Derive the DS partial key, calculate its OWHF2 digest and the DS Summary (OWHF1).", "module.emv.ds.help");
        map.put("3. Summary (OWHF1)", "module.emv.ds.step3");
        map.put("DS Summary 1:", "module.emv.ds.summary1");
        map.put("Amount authorized:", "module.emv.ds.amount");
        map.put("Currency code:", "module.emv.ds.currency");
        map.put("Reference control parameter:", "module.emv.ds.rcp");
        map.put("Generate AC indicator:", "module.emv.ds.gac");
        map.put("DS unpredictable number:", "module.emv.ds.dsUn");
        map.put("Unpredictable number:", "module.emv.ds.un");
        map.put("Calculate summary", "module.emv.ds.summaryAction");
        map.put("12 digits", "module.emv.ds.prompt.amount");
        map.put("3 digits", "module.emv.ds.prompt.currency");
        map.put("01 first, 02 second", "module.emv.ds.prompt.gac");
        map.put("🔐 Secure Messaging (Issuer Script)", "module.emv.sm.title");
        map.put("Session keys, the enciphered PIN of a PIN change command and the command MAC, Mastercard or Visa. Each step fills the fields of the next; all of them stay editable.", "module.emv.sm.help");
        map.put("Scheme:", "module.emv.sm.scheme");
        map.put("Load Example", "module.emv.sm.loadExample");
        map.put("1. Card and session keys", "module.emv.sm.step1");
        map.put("MK-SMI (Mastercard):", "module.emv.sm.mkSmi");
        map.put("MK-SMC (Mastercard):", "module.emv.sm.mkSmc");
        map.put("PAN/SqNr (Mastercard):", "module.emv.sm.panSeq");
        map.put("UDK MAC (SMI):", "module.emv.sm.udkSmi");
        map.put("UDK ENC (SMC):", "module.emv.sm.udkSmc");
        map.put("Command nr (Mastercard):", "module.emv.sm.commandNumber");
        map.put("SK MAC:", "module.emv.sm.skMac");
        map.put("SK ENC:", "module.emv.sm.skEnc");
        map.put("Derive Session Keys", "module.emv.sm.deriveSessionKeys");
        map.put("2. PIN change data", "module.emv.sm.step2");
        map.put("New PIN:", "module.emv.sm.newPin");
        map.put("UDK A (Visa):", "module.emv.sm.udkA");
        map.put("Encipher PIN", "module.emv.sm.encipherPin");
        map.put("3. Command MAC", "module.emv.sm.step3");
        map.put("CLA INS P1 P2 Lc:", "module.emv.sm.header");
        map.put("Command data:", "module.emv.sm.data");
        map.put("Generate MAC", "module.emv.sm.generateMac");
        map.put("Issuer MAC master key, 16 bytes", "module.emv.sm.prompt.mkSmi");
        map.put("Issuer encryption master key, 16 bytes", "module.emv.sm.prompt.mkSmc");
        map.put("16 digits of PAN and sequence number", "module.emv.sm.prompt.panSeq");
        map.put("Card MAC key, 16 bytes", "module.emv.sm.prompt.udkSmi");
        map.put("Card encryption key, 16 bytes", "module.emv.sm.prompt.udkSmc");
        map.put("Application cryptogram, 8 bytes", "module.emv.sm.prompt.ac");
        map.put("Filled by Derive Session Keys", "module.emv.sm.prompt.sessionKey");
        map.put("4 to 12 digits", "module.emv.sm.prompt.pin");
        map.put("Card key the Visa PIN block is bound to, 16 bytes", "module.emv.sm.prompt.udkA");
        map.put("5 bytes, e.g. 8424000210", "module.emv.sm.prompt.header");
        map.put("Filled by Encipher PIN", "module.emv.sm.prompt.data");
        map.put("📱 Visa HCE", "module.emv.hce.title");
        map.put("Derive a limited-use key, then calculate MSD and qVSDC values. Each result remains editable in the next step.", "module.emv.hce.help");
        map.put("1. Limited-use key (LUK)", "module.emv.hce.step1");
        map.put("2. MSD verification value", "module.emv.hce.step2");
        map.put("3. qVSDC cryptogram", "module.emv.hce.step3");
        map.put("UDK:", "module.emv.hce.udk");
        map.put("Year:", "module.emv.hce.year");
        map.put("Hours since January 1:", "module.emv.hce.hours");
        map.put("Hourly counter:", "module.emv.hce.counter");
        map.put("LUK:", "module.emv.hce.luk");
        map.put("ATC:", "module.emv.hce.atc");
        map.put("Device type:", "module.emv.hce.deviceType");
        map.put("9F02 Amount:", "module.emv.hce.amount");
        map.put("9F03 Other amount:", "module.emv.hce.otherAmount");
        map.put("9F1A Terminal country:", "module.emv.hce.country");
        map.put("95 TVR:", "module.emv.hce.tvr");
        map.put("5F2A Transaction currency:", "module.emv.hce.currency");
        map.put("9A Transaction date:", "module.emv.hce.date");
        map.put("9C Transaction type:", "module.emv.hce.type");
        map.put("9F37 Unpredictable number:", "module.emv.hce.un");
        map.put("82 AIP:", "module.emv.hce.aip");
        map.put("CVR:", "module.emv.hce.cvr");
        map.put("Terminal data", "module.emv.hce.terminal");
        map.put("Chip data", "module.emv.hce.chip");
        map.put("Derive LUK", "module.emv.hce.lukAction");
        map.put("Calculate MSD", "module.emv.hce.msdAction");
        map.put("Calculate qVSDC", "module.emv.hce.qvsdcAction");
        map.put("16 bytes of card key in hex", "module.emv.hce.prompt.udk");
        map.put("1 or 2 decimal digits", "module.emv.hce.prompt.year");
        map.put("4 decimal digits", "module.emv.hce.prompt.hours");
        map.put("2 decimal digits", "module.emv.hce.prompt.counter");
        map.put("16-byte LUK in hex; filled by step 1", "module.emv.hce.prompt.luk");
        map.put("2 bytes in hex", "module.emv.hce.prompt.atc");
        map.put("8 bytes in hex", "module.emv.hce.prompt.deviceType");
        map.put("6 bytes in hex", "module.emv.hce.prompt.amount");
        map.put("6 bytes in hex (other amount)", "module.emv.hce.prompt.otherAmount");
        map.put("2 bytes in hex (country)", "module.emv.hce.prompt.country");
        map.put("5 bytes in hex", "module.emv.hce.prompt.tvr");
        map.put("2 bytes in hex (currency)", "module.emv.hce.prompt.currency");
        map.put("3 bytes in hex", "module.emv.hce.prompt.date");
        map.put("1 byte in hex", "module.emv.hce.prompt.type");
        map.put("4 bytes in hex", "module.emv.hce.prompt.un");
        map.put("2 bytes in hex (AIP)", "module.emv.hce.prompt.aip");
        map.put("4 bytes in hex (CVR)", "module.emv.hce.prompt.cvr");
        map.put("💾 Mastercard Data Storage", "module.emv.ds.title");
        map.put("ICC Dynamic Number", "module.emv.iccDn.title");
        map.put("Calculate the Mastercard ICC Dynamic Number from MK-DN, PAN/PSN, ATC and UN.", "module.emv.iccDn.help");
        map.put("Calculate dynamic number", "module.emv.iccDn.action");
        map.put("CAP Token", "module.emv.cap.title");
        map.put("Compresses token data with the IPB. The PAN sequence number is included only when IAF bit 40 is set.", "module.emv.cap.help");
        map.put("Calculate CAP token", "module.emv.cap.action");
                map.put("1. DS partial key (DSPK)", "module.emv.ds.step1");
        map.put("2. Digest (OWHF2)", "module.emv.ds.step2");
        map.put("DS ID:", "module.emv.ds.id");
        map.put("Operator ID:", "module.emv.ds.operatorId");
        map.put("DS input:", "module.emv.ds.input");
        map.put("Derive DSPK", "module.emv.ds.dspkAction");
        map.put("Calculate digest", "module.emv.ds.digestAction");
        map.put("At least 6 bytes in hex", "module.emv.ds.prompt.id");
        map.put("8-byte operator ID in hex", "module.emv.ds.prompt.operatorId");
        map.put("8-byte DS input in hex", "module.emv.ds.prompt.input");
        map.put("🧾 Offline Data Authentication (SDA/DDA/CDA)",
                "module.emv.oda.title");
        map.put("Each key is recovered from the certificate above it: the CA key opens tag 90, the issuer key it yields opens tag 9F46, and the ICC key that yields checks the dynamic signature. The static data is part of the ICC certificate's own hash, so an AFL assembled wrongly fails while recovering the key, not where anyone looks for it. SDA proves an issuer signed this data once and nothing about the card in front of you.",
                "module.emv.oda.help");
        map.put("Issue Test Card",
                "module.emv.oda.issueTestCard");
        map.put("Clear ODA",
                "module.emv.oda.clear");
        map.put("Certificate chain",
                "module.emv.oda.chain");
        map.put("Signatures",
                "module.emv.oda.signatures");
        map.put("CA public key modulus:",
                "module.emv.oda.caModulus");
        map.put("CA public key exponent:",
                "module.emv.oda.caExponent");
        map.put("Issuer certificate (90):",
                "module.emv.oda.issuerCertificate");
        map.put("Issuer key remainder (92):",
                "module.emv.oda.issuerRemainder");
        map.put("Issuer key exponent (9F32):",
                "module.emv.oda.issuerExponent");
        map.put("ICC certificate (9F46):",
                "module.emv.oda.iccCertificate");
        map.put("ICC key remainder (9F48):",
                "module.emv.oda.iccRemainder");
        map.put("ICC key exponent (9F47):",
                "module.emv.oda.iccExponent");
        map.put("Static data to be authenticated:",
                "module.emv.oda.staticData");
        map.put("Application PAN (optional):",
                "module.emv.oda.pan");
        map.put("Signed static data (93):",
                "module.emv.oda.ssad");
        map.put("Signed dynamic data (9F4B):",
                "module.emv.oda.sdad");
        map.put("DDOL data, or the Unpredictable Number for CDA:",
                "module.emv.oda.terminalData");
        map.put("Cryptogram Information Data (9F27):",
                "module.emv.oda.cid");
        map.put("Transaction data for the CDA hash:",
                "module.emv.oda.transactionData");
        map.put("Recover Keys",
                "module.emv.oda.recoverKeys");
        map.put("Verify SDA",
                "module.emv.oda.verifySda");
        map.put("Verify DDA",
                "module.emv.oda.verifyDda");
        map.put("Verify CDA",
                "module.emv.oda.verifyCda");
        map.put("🔬 EMV TLV Inspector", "module.emv.tlvTitle");
        map.put("BER-TLV hexadecimal:", "module.emv.tlvInput");
        map.put("Inspect EMV TLV", "module.emv.inspectTlv");
        map.put("CDOL/DDOL Builder", "module.emv.dolBuilder");
        map.put("Build DOL Data", "module.emv.buildDol");
        map.put("🔑 Session Key Derivation", "module.emv.sessionTitle");
        map.put("Derive ICC Master Key", "module.emv.deriveIcc");
        map.put("Derivation method:", "module.emv.iccMethod.label");
        map.put("IMK (Hex):", "module.emv.imk");
        map.put("PAN Seq:", "module.emv.panSeq");
        map.put("Derive Session Key (SK)", "module.emv.deriveSession");
        map.put("ATC (Hex):", "module.emv.atc");
        map.put("Derive Keys", "module.emv.deriveKeys");
        map.put("💳 ARQC Generation", "module.emv.arqcTitle");
        map.put("Session Key (Hex):", "module.emv.sessionKey");
        map.put("Terminal Data (Raw - Overrides fields below):", "module.emv.rawTerminal");
        map.put("Transaction Data (Individual Fields):", "module.emv.transactionFields");
        map.put("Amount:", "module.emv.amount");
        map.put("Amount Other:", "module.emv.amountOther");
        map.put("Currency:", "module.emv.currency");
        map.put("Country:", "module.emv.country");
        map.put("ATC (Info):", "module.emv.atcInfo");
        map.put("TVR:", "module.emv.tvr");
        map.put("Date (YYMMDD):", "module.emv.date");
        map.put("Type:", "module.emv.type");
        map.put("UN:", "module.emv.un");
        map.put("ICC Data:", "module.emv.iccData");
        map.put("Padding:", "module.emv.padding");
        map.put("Generate ARQC", "module.emv.generateArqc");
        map.put("🔄 ARQC Validation & ARPC", "module.emv.arpcTitle");
        map.put("ARQC (from card):", "module.emv.arqc");
        map.put("Response Code (ARC):", "module.emv.arc");
        map.put("CSU (Optional):", "module.emv.csu");
        map.put("Prop. Auth. Data (Opt):", "module.emv.propAuth");
        map.put("Method:", "module.emv.method");
        map.put("Generate ARPC", "module.emv.generateArpc");
        map.put("Verify ARQC (Sim)", "module.emv.verifyArqc");
        map.put("🎞 Track 2 Data", "module.emv.trackTitle");
        map.put("Discretionary Data:", "module.emv.discretionary");
        map.put("Encode Track 2", "module.emv.encodeTrack");
        map.put("Track 2 Hex / String:", "module.emv.trackInput");
        map.put("Decode Track 2", "module.emv.decodeTrack");
        return map;
    }

    public static Map<String, String> cmsInspector() {
        Map<String, String> map = common();
        map.put("🔍 Inspect / Validate CMS", "module.cms.title");
        map.put("CMS Source (Base64 / PEM / DER File):", "module.cms.source");
        map.put("Load CMS file...", "module.cms.loadFile");
        map.put("Or paste CMS bytes here...", "module.cms.inputPrompt");
        map.put("Detached Content (Optional, for detached signature verification):", "module.cms.detachedContent");
        map.put("Provide detached content", "module.cms.provideDetached");
        map.put("Load Content file...", "module.cms.loadContent");
        map.put("Truststore (Optional, for PKIX path validation):", "module.cms.truststore");
        map.put("Select Truststore...", "module.cms.selectTruststore");
        map.put("Password (not saved)", "module.cms.passwordPrompt");
        map.put("Validate revocation online (OCSP/CRL)", "module.cms.onlineRevocation");
        map.put("Inspect CMS", "module.cms.inspect");
        map.put("Export Report", "module.cms.export");
        map.put("Reset", "module.common.reset");
        map.put("Clear", "module.common.clear");
        map.put("Reset Defaults", "module.common.resetDefaults");
        map.put("No file selected", "module.cms.noFile");
        map.put("No truststore selected", "module.cms.noTruststore");
        return map;
    }

    public static Map<String, String> openPgp() {
        Map<String, String> map = common();
        map.put("OpenPGP / GPG Laboratory", "module.pgp.title");
        map.put("Check GnuPG…", "module.pgp.checkGpg");
        map.put("Run GnuPG Interop…", "module.pgp.runInterop");
        map.put("Optional external GnuPG not checked", "module.pgp.gpgNotChecked");
        map.put("Key Generation", "module.pgp.keyGeneration");
        map.put("Generate RSA Key Pair", "module.pgp.generateRsa");
        map.put("Public key (ASCII armor)", "module.pgp.publicArmor");
        map.put("Secret key (laboratory only)", "module.pgp.secretKey");
        map.put("Operations (Text / Armor)", "module.pgp.operations");
        map.put("Load input…", "module.pgp.loadInput");
        map.put("Text/ASCII armor only; 16 MiB limit", "module.pgp.inputHelp");
        map.put("Encrypt", "module.pgp.encrypt");
        map.put("Decrypt", "module.pgp.decrypt");
        map.put("Sign Detached", "module.pgp.signDetached");
        map.put("Sign Attached", "module.pgp.signAttached");
        map.put("Clear-sign", "module.pgp.clearSign");
        map.put("Verify Detached", "module.pgp.verifyDetached");
        map.put("Verify Attached", "module.pgp.verifyAttached");
        map.put("Verify Clear-sign", "module.pgp.verifyClearSign");
        map.put("Verify with GnuPG", "module.pgp.verifyGpg");
        map.put("Clear data", "module.pgp.clearData");
        map.put("Binary File Operations (max. 16 MiB)", "module.pgp.fileOperations");
        map.put("Encrypt File…", "module.pgp.encryptFile");
        map.put("Decrypt File…", "module.pgp.decryptFile");
        map.put("Sign File…", "module.pgp.signFile");
        map.put("Verify File…", "module.pgp.verifyFile");
        map.put("Detached signature (ASCII armor)", "module.pgp.detachedArmor");
        map.put("Load signature…", "module.pgp.loadSignature");
        map.put("Save signature…", "module.pgp.saveSignature");
        map.put("Inspect signature", "module.pgp.inspectSignature");
        map.put("Output / Result", "module.pgp.output");
        map.put("Save output…", "module.pgp.saveOutput");
        return map;
    }

    public static Map<String, String> pades() {
        Map<String, String> map = common();
        map.put("PDF Advanced Electronic Signatures (PAdES)", "module.pades.title");
        map.put("PAdES laboratory — local PKCS#12 signing key", "module.pades.help");
        map.put("Signs PDF incrementally as Baseline-B, or Baseline-T when timestamping is explicitly enabled. It never overwrites an output file. 64 MiB limit.", "module.pades.warning");
        map.put("Signs PDF incrementally as Baseline-B, Baseline-T, Baseline-LT, or real Baseline-LTA. It never overwrites an output file. 64 MiB limit.", "module.pades.warningLt");
        map.put("PAdES profile:", "module.pades.profile");
        map.put("Baseline-LT requires validated revocation evidence. Baseline-LTA additionally adds a DSS RFC 3161 archive timestamp over the LT evidence; TSA and local evidence (or explicit online validation) are mandatory. Network is disabled by default.", "module.pades.ltRequirements");
        map.put("Input PDF:", "module.pades.input");
        map.put("Choose PDF…", "module.pades.choosePdf");
        map.put("Output PDF:", "module.pades.output");
        map.put("Choose output…", "module.pades.chooseOutput");
        map.put("Signing Key Source:", "module.pades.keySource");
        map.put("Local PKCS#12", "module.pades.localKey");
        map.put("PKCS#11 Token", "module.pades.token");
        map.put("Choose key…", "module.pades.chooseKey");
        map.put("Load Token Keys", "module.pades.loadKeys");
        map.put("Add RFC 3161 signature timestamp (PAdES-T)", "module.pades.addTimestamp");
        map.put("Baseline-B", "module.pades.baselineB");
        map.put("Baseline-T", "module.pades.baselineT");
        map.put("Baseline-LT", "module.pades.baselineLt");
        map.put("Baseline-LTA", "module.pades.baselineLta");
        map.put("Add visible signature text", "module.pades.visibleText");
        map.put("Page", "module.pades.page");
        map.put("Width", "module.pades.width");
        map.put("Height", "module.pades.height");
        map.put("(PDF points; lower-left origin)", "module.pades.coordinatesHelp");
        map.put("Signed with CryptoCarver laboratory", "module.pades.visibleDefault");
        map.put("Validation Configuration (local truststore/CRL only)", "module.pades.validationConfig");
        map.put("Truststore:", "module.pades.truststore");
        map.put("Choose...", "module.pades.choose");
        map.put("CRL Evidence:", "module.pades.crlEvidence");
        map.put("Validate revocation online (OCSP/CRL)", "module.pades.onlineRevocation");
        map.put("Disabled by default; uses HTTP/HTTPS with bounded DSS timeouts and no redirects.", "module.pades.onlineRevocationHelp");
        map.put("Sign PDF", "module.pades.sign");
        map.put("Inspect Signatures", "module.pades.inspect");
        map.put("Validate PDF", "module.pades.validate");
        map.put("Save DSS Reports…", "module.pades.saveReports");
        map.put("PAdES result will appear here...", "module.pades.resultPrompt");
        return map;
    }

    public static Map<String, String> asic() {
        Map<String, String> map = common();
        map.put("ASiC Containers", "module.asic.title");
        map.put("ASiC-S and ASiC-E containers with CAdES or XAdES baseline profiles", "module.asic.help");
        map.put("Select a signature format and baseline level. T/LT/LTA require a TSA; LT/LTA also require local CRL/OCSP evidence or explicit online revocation.", "module.asic.warning");
        map.put("Input File:", "module.asic.input");
        map.put("Choose input…", "module.asic.chooseInput");
        map.put("Output File:", "module.asic.output");
        map.put("Choose output…", "module.asic.chooseOutput");
        map.put("Signing Key Source:", "module.asic.keySource");
        map.put("Local PKCS#12", "module.asic.localKey");
        map.put("PKCS#11 Token", "module.asic.token");
        map.put("Choose key…", "module.asic.chooseKey");
        map.put("Load Token Keys", "module.asic.loadKeys");
        map.put("Create ASiC-S", "module.asic.createS");
        map.put("Inspect / Verify", "module.asic.inspect");
        map.put("ASiC-E — multiple payloads plus a SHA-256 manifest", "module.asic.experimental");
        map.put("Signature format:", "module.asic.format");
        map.put("Baseline level:", "module.asic.level");
        map.put("TSA URL:", "module.asic.tsaUrl");
        map.put("Choose CRL/OCSP…", "module.asic.chooseRevocationFiles");
        map.put("Validate revocation online (OCSP/CRL) — disabled by default", "module.asic.onlineRevocation");
        map.put("Choose payloads…", "module.asic.choosePayloads");
        map.put("Create ASiC-E", "module.asic.createE");
        map.put("Choose truststore…", "module.asic.chooseTruststore");
        map.put("ASiC result will appear here...", "module.asic.resultPrompt");
        return map;
    }

    public static Map<String, String> cryptoEnvelopeInspector() {
        Map<String, String> map = common();
        map.put("🔎 Crypto Envelope Inspector", "module.envelope.title");
        map.put("Envelope (compact CCE1.… or JSON):", "module.envelope.source");
        map.put("Paste a Crypto Envelope here...", "module.envelope.inputPrompt");
        map.put("Inspect", "module.envelope.inspect");
        map.put("Header:", "module.envelope.header");
        map.put("Unwrap (needs the recipient's private key):", "module.envelope.unwrapSection");
        map.put("Profile:", "module.envelope.profile");
        map.put("Unwrap", "module.envelope.unwrap");
        map.put("Recovered key (hex):", "module.envelope.recoveredKey");
        map.put("Reset", "module.common.reset");
        map.put("Clear", "module.common.clear");
        map.put("Reset Defaults", "module.common.resetDefaults");
        return map;
    }
}
