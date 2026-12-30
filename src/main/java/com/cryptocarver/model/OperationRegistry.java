package com.cryptocarver.model;

import java.util.*;
import java.util.stream.Collectors;

public class OperationRegistry {

    private final Map<String, OperationDescriptor> operations = new LinkedHashMap<>();

    private static final OperationRegistry INSTANCE = new OperationRegistry();

    public static OperationRegistry getInstance() {
        return INSTANCE;
    }

    private OperationRegistry() {
        // Cipher -> Symmetric
        register(new OperationDescriptor("op_sym_ciphers", "Symmetric Ciphers", "Cipher", "Encrypt/Decrypt with symmetric keys", "🔒", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Symmetric Ciphers", Arrays.asList("AES", "DES", "3DES")));
        register(new OperationDescriptor("op_fpe", "Format-Preserving Encryption", "Cipher", "Encrypt/decrypt text while preserving its alphabet and length", "🔢", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "Format-Preserving Encryption", Arrays.asList("FF1", "FF3-1", "FPE")));
        register(new OperationDescriptor("op_sym_file", "File Cipher (Streaming)", "Cipher", "Encrypt/Decrypt files", "📄", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "File Cipher (Streaming)", Collections.emptyList()));
        register(new OperationDescriptor("op_openpgp", "OpenPGP (GPG Compatible)", "Cipher", "Encrypt/decrypt and sign ASCII-armored OpenPGP data", "🔐", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "OpenPGP (GPG Compatible)", Arrays.asList("GPG", "PGP")));
        // Cipher -> Asymmetric
        register(new OperationDescriptor("op_asym_ciphers", "Asymmetric Ciphers", "Cipher", "Encrypt/Decrypt with asymmetric keys", "🔑", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Asymmetric Ciphers", Arrays.asList("RSA")));

        // Generic
        register(new OperationDescriptor("op_gen_hash", "Hashing", "Generic", "Calculate hashes", "🧩", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Hashing", Arrays.asList("SHA", "MD5")));
        register(new OperationDescriptor("op_gen_manual", "Manual Conversion", "Generic", "Convert formats", "🔄", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Manual Conversion", Arrays.asList("Hex", "Base64", "EBCDIC")));
        register(new OperationDescriptor("op_gen_compressed_hex", "Compressed Hex (2-row)", "Generic", "Interleave or split two-row host hexadecimal", "↔️", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Compressed Hex (2-row)", Arrays.asList("Host hex", "Interleaved hex", "Two-row hex")));
        register(new OperationDescriptor("op_gen_batch", "Batch Runner", "Generic", "Run batch operations", "⚙", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Batch Runner", Collections.emptyList()));
        register(new OperationDescriptor("op_gen_process_designer", "Process Designer", "Generic", "Compose and execute safe data workflows", "🧩", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "Process Designer", Arrays.asList("workflow", "canvas", "pipeline", "drag and drop")));
        register(new OperationDescriptor("op_gen_file", "File Conversion", "Generic", "Convert file formats", "📁", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "File Conversion", Collections.emptyList()));
        register(new OperationDescriptor("op_gen_random", "Random Number Generator", "Generic", "Generate random bytes", "🎲", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Random Number Generator", Collections.emptyList()));
        register(new OperationDescriptor("aux_uuid", "UUID Generator", "Generic", "Generate random UUIDs (version 4)", "🆔", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "UUID Generator", Arrays.asList("UUID", "GUID")));
        register(new OperationDescriptor("op_gen_check_digits", "Check Digits", "Generic", "Calculate check digits", "🔢", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Check Digits", Arrays.asList("Luhn")));
        register(new OperationDescriptor("op_gen_mod", "Modular Arithmetic", "Generic", "Math operations", "🧮", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Modular Arithmetic", Collections.emptyList()));
        register(new OperationDescriptor("op_gen_clipboard", "Clipboard Shelf", "Generic", "Reuse copied session values across tools", "📋", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Clipboard Shelf", Arrays.asList("Clipboard", "Copy history", "Shelf")));

        // Wallet / eIDAS 2
        register(new OperationDescriptor("op_wallet_sdjwt", "SD-JWT VC", "Wallet", "Issue, present and verify SD-JWT VC credentials (RFC 9901)", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "SD-JWT VC", Arrays.asList("SD-JWT", "selective disclosure", "EUDI", "wallet", "PID", "key binding")));
        register(new OperationDescriptor("op_wallet_mdoc", "mdoc / mDL", "Wallet", "Issue and verify ISO/IEC 18013-5 mobile documents", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "mdoc / mDL", Arrays.asList("mdoc", "mDL", "18013-5", "MSO", "EUDI", "wallet")));
        register(new OperationDescriptor("op_wallet_status_list", "Status List", "Wallet", "Issue and resolve Token Status Lists", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "Status List", Arrays.asList("status list", "revocation", "EUDI", "wallet")));
        register(new OperationDescriptor("op_wallet_eidas_cert", "eIDAS Certificate Profiles", "Wallet", "Read a certificate against the eIDAS and wallet certificate profiles", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "eIDAS Certificate Profiles", Arrays.asList("qcStatements", "QWAC", "QSealC", "PSD2", "TS 119 412-6", "TS 119 411-8")));
        register(new OperationDescriptor("op_wallet_trusted_list", "Trusted List", "Wallet", "Read a TS 119 612 Trusted List and look a certificate up in it", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "Trusted List", Arrays.asList("trusted list", "LOTL", "TSL", "TS 119 612", "eIDAS")));
        register(new OperationDescriptor("op_wallet_trusted_entity_list_json", "Trusted Entity List JSON", "Wallet", "Read a TS 119 602 JSON List of Trusted Entities", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "Trusted Entity List JSON", Arrays.asList("trusted entity list", "LoTE", "TS 119 602", "JSON", "eIDAS")));
        register(new OperationDescriptor("op_wallet_cbor", "CBOR Inspector", "Wallet", "Browse CBOR as a tree or diagnostic notation, following tag 24", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.NONE, "CBOR Inspector", Arrays.asList("CBOR", "RFC 8949", "diagnostic notation", "tag 24")));

        register(new OperationDescriptor("op_wallet_sca", "SCA / OpenID4VP", "Wallet", "PSD2 dynamic linking with the wallet (TS12) and OpenID4VP request inspection", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "SCA / OpenID4VP", Arrays.asList("SCA", "PSD2", "TS12", "dynamic linking", "OpenID4VP", "transaction data")));
        register(new OperationDescriptor("op_wallet_ades", "AdES Validation", "Wallet", "Validate XAdES, PAdES, CAdES or ASiC and emit the ETSI TS 119 102-2 report", "\uD83E\uDEAA", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "AdES Validation", Arrays.asList("AdES", "TS 119 102-2", "EN 319 102-1", "validation report", "baseline level")));

        // Authentication
        register(new OperationDescriptor("op_auth_sig", "Digital Signatures", "Authentication", "Sign and verify", "✒", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Digital Signatures", Arrays.asList("RSA", "ECDSA")));
        register(new OperationDescriptor("op_auth_mac", "Message Authentication Codes", "Authentication", "Calculate MACs", "🛡", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Message Authentication Codes", Arrays.asList("HMAC", "CMAC", "MAC")));

        // Keys -> Symmetric
        register(new OperationDescriptor("op_keys_lab", "Key Lab", "Keys", "Secure inventory of keys with CRUD and KCV", "🎛", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Key Lab", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_gen", "Key Generation", "Keys", "Generate symmetric keys", "🔑", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Key Generation", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_val", "Validation & KCV", "Keys", "Validate keys", "✅", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Validation & KCV", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_share", "Key Sharing (XOR Split/Combine)", "Keys", "Split or combine keys", "✂", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Key Sharing (XOR Split/Combine)", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_kdf", "Key Derivation (KDF)", "Keys", "Derive keys", "🧬", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Key Derivation (KDF)", Arrays.asList("HKDF", "PBKDF2")));
        register(new OperationDescriptor("op_keys_wrap", "AES Key Wrap", "Keys", "Wrap keys", "🎁", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "AES Key Wrap", Arrays.asList("RFC 3394")));
        register(new OperationDescriptor("op_keys_tr31", "TR-31 Key Blocks", "Keys", "TR-31 operations", "📦", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "TR-31 Key Blocks", Arrays.asList("TR-31", "TR31")));
        register(new OperationDescriptor("op_keys_atalla_akb", "Atalla Key Block (AKB)", "Keys", "Build and unwrap Atalla key blocks and inspect their headers", "🏷", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "Atalla Key Block (AKB)", Arrays.asList("Atalla", "AKB", "Atalla Key Block")));
        register(new OperationDescriptor("op_keys_kex_rsa", "RSA Key Exchange", "Keys", "Wrap/unwrap a symmetric key under RSA (Raw OAEP, JWE or CMS)", "🔁", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "RSA Key Exchange", Arrays.asList("RSA-OAEP", "Key Transport", "TR-34")));
        register(new OperationDescriptor("op_keys_tr34", "TR-34 Key Distribution", "Keys", "Laboratory RSA remote key distribution (sign then envelope with CMS)", "🔀", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "TR-34 Key Distribution", Arrays.asList("TR-34", "Remote Key Loading", "KDH", "KRD")));

        // Keys -> Asymmetric
        register(new OperationDescriptor("op_keys_rsa", "RSA Key Generation", "Keys", "Generate RSA keys", "🗝", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "RSA Key Generation", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_ecdsa", "ECDSA Key Generation", "Keys", "Generate ECDSA keys", "🗝", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "ECDSA Key Generation", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_dsa", "DSA Key Generation", "Keys", "Generate DSA keys", "🗝", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "DSA Key Generation", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_eddsa", "EdDSA Key Generation", "Keys", "Generate EdDSA keys", "🗝", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "EdDSA Key Generation", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_compare", "Compare Public / Private Key", "Keys", "Compare key pairs", "⚖", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Compare Public / Private Key", Collections.emptyList()));

        // Keys -> Tools
        register(new OperationDescriptor("op_keys_material", "Key Material Inspector", "Keys", "Inspect key material", "🔎", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Key Material Inspector", Collections.emptyList()));
        register(new OperationDescriptor("op_keys_format_workbench", "Key & Certificate Format Workbench", "Generic", "Inspect and convert keys and certificates", "🛠", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Key & Certificate Format Workbench", Arrays.asList("PEM", "DER", "JWK", "PKCS12")));
        register(new OperationDescriptor("op_gen_envelope_inspector", "Crypto Envelope Inspector", "Generic", "Inspect and unwrap crypto-agile envelope containers", "🔎", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Crypto Envelope Inspector", Arrays.asList("Envelope", "CMS", "JWE", "crypto-agility")));
        register(new OperationDescriptor("op_keys_store", "KeyStore Inspector", "Keys", "Inspect KeyStore", "🗄", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "KeyStore Inspector", Arrays.asList("JKS", "PKCS12")));
        register(new OperationDescriptor("op_keys_pkcs11", "PKCS#11 Token", "Keys", "Connect and inspect a laboratory PKCS#11 token", "🔐", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "PKCS#11 Token", Arrays.asList("HSM", "SunPKCS11", "SoftHSM")));
        register(new OperationDescriptor("op_keys_icsf_token", "ICSF / CCA Key Token Analyzer", "Keys", "Analyse an IBM z/OS ICSF / CCA native key token", "🖥", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "ICSF / CCA Key Token Analyzer", Arrays.asList("ICSF", "CCA", "z/OS", "key token", "CKDS", "Control Vector")));
        register(new OperationDescriptor("op_keys_icsf_batch", "ICSF / CCA Batch Analysis", "Keys", "Inventory, statistics and audit findings over many ICSF / CCA key tokens", "🖥", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "ICSF / CCA Batch Analysis", Arrays.asList("ICSF", "CCA", "z/OS", "batch", "inventory", "CKDS audit")));
        register(new OperationDescriptor("op_keys_icsf_compare", "ICSF / CCA Inventory Comparison", "Keys", "Compare two saved ICSF / CCA inventory snapshots (before and after) to see what was added, removed or changed", "⇄", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "ICSF / CCA Inventory Comparison", Arrays.asList("ICSF", "CCA", "inventory", "diff", "migration", "compare", "snapshot", "before after")));
        register(new OperationDescriptor("op_keys_icsf_keywrap", "ICSF / CCA Key Export / Import", "Keys", "Reproduce CSNBKEX / CSNBKIM in the clear to compare a host key against what the receiver expects", "🖥", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "ICSF / CCA Key Export / Import", Arrays.asList("ICSF", "CCA", "z/OS", "CSNBKEX", "CSNBKIM", "key export", "key import", "EXPORTER", "IMPORTER", "KEK")));

        // Post-Quantum
        register(new OperationDescriptor("op_pqc_gen", "PQC Key Generation", "Post-Quantum", "Generate PQC keys", "🔮", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "PQC Key Generation", Arrays.asList("ML-KEM", "Kyber", "ML-DSA", "Dilithium")));
        register(new OperationDescriptor("op_pqc_sign", "PQC Sign/Verify", "Post-Quantum", "PQC signatures", "✒", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "PQC Sign/Verify", Arrays.asList("SLH-DSA", "SPHINCS+")));
        register(new OperationDescriptor("op_pqc_kem", "KEM Educational Demo", "Post-Quantum", "Agree on a shared secret with ML-KEM, step by step", "⚛", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "KEM Educational Demo", Arrays.asList("KEM", "Encapsulation")));
        register(new OperationDescriptor("op_pqc_bench", "PQC Benchmark", "Post-Quantum", "Measure how long the operations of a post-quantum algorithm take", "⏱", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "PQC Benchmark", Arrays.asList("benchmark", "performance", "speed", "ML-KEM", "ML-DSA", "SLH-DSA")));

        // XML Security
        register(new OperationDescriptor("op_xml_sign", "Sign XML (XAdES)", "XML Security", "Sign XML documents", "📝", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Sign XML (XAdES)", Arrays.asList("XAdES")));
        register(new OperationDescriptor("op_wss_sign", "Sign SOAP (WSS)", "XML Security", "Sign SOAP Body with WS-Security", "🔐", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "Sign SOAP (WSS)", Arrays.asList("WSS", "SOAP")));
        register(new OperationDescriptor("op_wss_username_add", "Add UsernameToken (WSS)", "XML Security", "Add PasswordText or PasswordDigest credentials to SOAP", "👤", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "Add UsernameToken (WSS)", Arrays.asList("WSS", "SOAP", "UsernameToken")));
        register(new OperationDescriptor("op_wss_encrypt", "Encrypt SOAP Body (WSS)", "XML Security", "Encrypt SOAP Body content with AES and RSA-OAEP", "🔒", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "Encrypt SOAP Body (WSS)", Arrays.asList("WSS", "SOAP", "XML Encryption")));
        register(new OperationDescriptor("op_wss_decrypt", "Decrypt SOAP Body (WSS)", "XML Security", "Decrypt WSS EncryptedData with a private key", "🔓", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "Decrypt SOAP Body (WSS)", Arrays.asList("WSS", "SOAP", "XML Encryption")));
        register(new OperationDescriptor("op_xml_inspect", "Inspect Signed XML", "XML Security", "Inspect XML signatures", "🔍", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Inspect Signed XML", Collections.emptyList()));
        register(new OperationDescriptor("op_xml_tsa", "RFC 3161 Timestamp", "XML Security", "Request timestamps", "⏱", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "RFC 3161 Timestamp", Arrays.asList("RFC 3161")));
        register(new OperationDescriptor("op_xml_verify", "Verify XML (XAdES)", "XML Security", "Verify XML signatures", "✅", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Verify XML (XAdES)", Collections.emptyList()));
        register(new OperationDescriptor("op_wss_verify", "Verify SOAP (WSS)", "XML Security", "Verify WS-Security SOAP Body signatures", "✅", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "Verify SOAP (WSS)", Arrays.asList("WSS", "SOAP")));
        register(new OperationDescriptor("op_wss_username_verify", "Verify UsernameToken (WSS)", "XML Security", "Verify UsernameToken credentials and freshness", "🔎", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "Verify UsernameToken (WSS)", Arrays.asList("WSS", "SOAP", "UsernameToken")));

        // Certificates
        register(new OperationDescriptor("op_cert_gen", "Generate Certificate", "Certificates", "Generate self-signed", "📜", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Generate Certificate", Collections.emptyList()));
        register(new OperationDescriptor("op_cert_issue", "Issue Certificate from CSR", "Certificates", "Issue certificates", "🖋", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Issue Certificate from CSR", Arrays.asList("CSR")));
        register(new OperationDescriptor("op_cert_parse", "Parse Certificate", "Certificates", "Parse certs", "📖", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Parse Certificate", Collections.emptyList()));
        register(new OperationDescriptor("op_cert_compare", "Compare Certificates", "Certificates", "Compare certs", "⚖", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Compare Certificates", Collections.emptyList()));
        register(new OperationDescriptor("op_cert_val", "Validate Certificate", "Certificates", "Validate certs", "✅", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Validate Certificate", Collections.emptyList()));
        register(new OperationDescriptor("op_cert_chain", "Certificate Chain", "Certificates", "Build chain", "🔗", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Certificate Chain", Collections.emptyList()));
        register(new OperationDescriptor("op_cert_crl", "CRL Management", "Certificates", "Generate a CRL and revoke certificates", "⛔", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "CRL Management", Arrays.asList("CRL", "Revocation")));
        register(new OperationDescriptor("op_pades", "PAdES PDF Signatures", "Certificates", "Sign and inspect PDFs with PAdES Baseline-B", "📄", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "PAdES PDF Signatures", Arrays.asList("PDF", "PAdES")));
        register(new OperationDescriptor("op_asic_s", "ASiC-S Containers", "Certificates", "Package one payload with a detached CAdES-BES signature", "📦", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "ASiC-S Containers", Arrays.asList("ASiC", "ASiC-S", "CAdES")));
        register(new OperationDescriptor("op_cert_cms", "CMS/PKCS#7 Operations", "Certificates", "CMS operations", "🗃", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "CMS/PKCS#7 Operations", Arrays.asList("PKCS7", "CMS")));
        register(new OperationDescriptor("op_cms_inspector", "CMS Inspector", "Certificates", "Inspect CMS/PKCS#7 structures", "🕵️", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "CMS Inspector", Arrays.asList("PKCS7", "CMS", "SignedData", "EnvelopedData")));

        // JOSE
        register(new OperationDescriptor("op_jose_jwt", "JWT (Signed)", "JOSE", "Signed JWTs", "🏷", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "JWT (Signed)", Arrays.asList("JWS")));
        // Keep execution-result names as navigation aliases so saved history can
        // reopen the JWE workspace instead of falling through to the legacy
        // placeholder view.
        register(new OperationDescriptor("op_jose_jwe", "JWE (Encrypted)", "JOSE", "Encrypted JWTs", "🔒", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "JWE (Encrypted)", Arrays.asList("JWE", "JWE Encryption", "JWE Decryption")));
        register(new OperationDescriptor("op_jose_jwk", "JWK (Keys)", "JOSE", "JWK keys", "🔑", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "JWK (Keys)", Arrays.asList("JWKS")));
        register(new OperationDescriptor("op_jose_jwa", "JWA (Algorithms)", "JOSE", "JWA algorithms", "⚙", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "JWA (Algorithms)", Collections.emptyList()));
        register(new OperationDescriptor("op_jose_insp", "Token Inspector", "JOSE", "Inspect tokens", "🔍", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Token Inspector", Collections.emptyList()));

        // COSE (RFC 9052/9053)
        register(new OperationDescriptor("op_cose_sign1", "COSE_Sign1", "COSE", "Single-signer CBOR message signing (RFC 9052)", "📦", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "COSE Sign1", Arrays.asList("CBOR", "RFC 9052")));
        register(new OperationDescriptor("op_cose_mac0", "COSE_Mac0", "COSE", "Symmetric-key CBOR message authentication (RFC 9052)", "📦", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "COSE MAC0", Arrays.asList("CBOR", "RFC 9052", "HMAC")));
        register(new OperationDescriptor("op_cose_encrypt0", "COSE_Encrypt0", "COSE", "Single-key CBOR message encryption (RFC 9052)", "📦", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "COSE Encrypt0", Arrays.asList("CBOR", "RFC 9052", "AES-GCM")));

        // Payments
        register(new OperationDescriptor("op_pay_clear_pin", "Clear PIN Blocks", "Payments", "Clear PIN blocks", "💳", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Clear PIN Blocks", Collections.emptyList()));
        register(new OperationDescriptor("op_pay_enc_pin", "Encrypted PIN Blocks", "Payments", "Encrypted PIN blocks", "🔒", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "Encrypted PIN Blocks", Collections.emptyList()));
        register(new OperationDescriptor("op_pay_pin_gen", "PIN Generation", "Payments", "Generate PINs", "🔢", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "PIN Generation", Collections.emptyList()));
        register(new OperationDescriptor("op_pay_pin_utils", "PIN Utilities (Offset & PVV)", "Payments", "Calculate the IBM 3624 offset and the Visa PVV", "⚿", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "PIN Utilities (Offset & PVV)", Arrays.asList("PVV", "Offset")));
        register(new OperationDescriptor("op_pay_cvv", "CVV Operations", "Payments", "CVV operations", "💳", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "CVV Operations", Arrays.asList("CVV", "CVC")));
        register(new OperationDescriptor("op_pay_dukpt", "DUKPT TDES / AES", "Payments", "DUKPT operations", "🔑", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "DUKPT TDES / AES", Arrays.asList("DUKPT")));
        register(new OperationDescriptor("op_pay_emv_tlv", "EMV TLV Inspector", "Payments", "Inspect EMV TLV", "🔍", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "EMV TLV Inspector", Arrays.asList("EMV")));
        register(new OperationDescriptor("op_pay_emv_ops", "EMV Operations", "Payments", "EMV operations", "💳", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.HIGH, "EMV Operations", Collections.emptyList()));
        register(new OperationDescriptor("op_pay_emv_oda", "EMV Offline Data Authentication", "Payments", "Recover the EMV certificate chain and verify SDA, DDA and CDA", "💳", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "EMV Offline Data Authentication", Arrays.asList("ODA", "SDA", "DDA", "CDA", "SSAD", "SDAD", "issuer public key", "ICC public key")));
        register(new OperationDescriptor("op_pay_thales_lmk", "Thales Variant LMK", "Payments", "Wrap and unwrap keys under a Thales payShield variant LMK", "💳", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "Thales Variant LMK", Arrays.asList("Thales", "payShield", "LMK", "variant", "key type code", "key scheme")));
        register(new OperationDescriptor("op_pay_thales_key_block", "Thales Key Block", "Payments", "Read a Thales Key Block and check its header against chapter 8", "💳", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.LOW, "Thales Key Block", Arrays.asList("Thales Key Block", "key scheme S", "key usage", "optional header block")));
        register(new OperationDescriptor("op_pay_payshield_host_bank", "payShield Host Command Bank", "Payments", "Compose and inspect payShield host command and response frames without opening a network connection", "🖥", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "payShield Host Command Bank", Arrays.asList("HSM host frame", "payShield command analyzer", "Thales host protocol")));
        register(new OperationDescriptor("op_pay_iso8583", "ISO 8583 Message Inspector", "Payments", "Parse and build ISO 8583:1987/:1993 laboratory messages", "📨", OperationDescriptor.Status.EXPERIMENTAL, OperationDescriptor.SecretRisk.HIGH, "ISO 8583 Message Inspector", Arrays.asList("ISO8583", "ISO 8583", "ISO 8583 parser")));

        // ASN1
        register(new OperationDescriptor("op_asn1_dec", "Decode ASN.1", "ASN1", "Decode ASN.1", "📖", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Decode ASN.1", Collections.emptyList()));
        register(new OperationDescriptor("op_asn1_enc", "Encode ASN.1", "ASN1", "Encode ASN.1", "🖋", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.LOW, "Encode ASN.1", Collections.emptyList()));

        // History
        register(new OperationDescriptor("op_hist_recent", "Recent Operations", "History", "View recent operations", "🕒", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Recent Operations", Collections.emptyList()));
        register(new OperationDescriptor("op_hist_saved", "Saved Sessions", "History", "View saved sessions", "💾", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Saved Sessions", Collections.emptyList()));
        register(new OperationDescriptor("op_hist_export", "Export History", "History", "Export operations history", "📤", OperationDescriptor.Status.STABLE, OperationDescriptor.SecretRisk.NONE, "Export History", Collections.emptyList()));
    }

    public void register(OperationDescriptor desc) {
        if (operations.containsKey(desc.getId())) {
            throw new IllegalArgumentException("Operation ID already registered: " + desc.getId());
        }
        operations.put(desc.getId(), desc);
    }

    public List<OperationDescriptor> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(operations.values()));
    }

    public Optional<OperationDescriptor> getById(String id) {
        return Optional.ofNullable(operations.get(id));
    }

    public Optional<OperationDescriptor> getByNavigationPath(String path) {
        return operations.values().stream().filter(op -> op.getNavigationPath().equals(path)).findFirst();
    }

    /**
     * Resolves a user-facing navigation value without making callers duplicate
     * title, path and alias matching. Exact matching is intentional: search is
     * available separately and routing must never guess a cryptographic tool.
     */
    public Optional<OperationDescriptor> resolveNavigation(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        String candidate = value.trim();
        return operations.values().stream()
                .filter(op -> op.getId().equalsIgnoreCase(candidate)
                        || op.getTitle().equalsIgnoreCase(candidate)
                        || op.getNavigationPath().equalsIgnoreCase(candidate)
                        || op.getAliases().stream().anyMatch(alias -> alias.equalsIgnoreCase(candidate)))
                .findFirst();
    }

    public List<OperationDescriptor> search(String query) {
        if (query == null || query.isBlank()) {
            return getAll();
        }
        return operations.values().stream()
                .filter(op -> {
                    List<String> keywords = new ArrayList<>(op.getAliases());
                    keywords.addAll(OperationSearchTerms.forOperation(op.getId()));
                    keywords.add(op.getId());
                    keywords.add(OperationTexts.title(op));
                    return CommandSearchEngine.matches(query, op.getTitle(), op.getCategory(), op.getSubtitle(), keywords);
                })
                .collect(Collectors.toUnmodifiableList());
    }

    public String toMarkdownCatalog() {
        StringBuilder sb = new StringBuilder();
        sb.append("# CryptoCarver Operations Catalog\n\n");
        sb.append("This document is generated automatically from `OperationRegistry`. Do not edit manually.\n\n");

        Map<String, List<OperationDescriptor>> byCategory = getAll().stream()
                .collect(Collectors.groupingBy(OperationDescriptor::getCategory));

        List<String> sortedCategories = byCategory.keySet().stream().sorted().collect(Collectors.toList());

        for (String category : sortedCategories) {
            sb.append("## ").append(category).append("\n\n");
            sb.append("| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |\n");
            sb.append("|------|-------|----|--------|------|-----------------|---------|\n");

            List<OperationDescriptor> ops = byCategory.get(category).stream()
                    .sorted(Comparator.comparing(OperationDescriptor::getTitle))
                    .collect(Collectors.toList());

            for (OperationDescriptor op : ops) {
                String aliases = op.getAliases().isEmpty() ? "-" : String.join(", ", op.getAliases());
                sb.append(String.format("| %s | %s | `%s` | %s | %s | `%s` | %s |\n",
                        op.getIcon(),
                        op.getTitle(),
                        op.getId(),
                        op.getStatus(),
                        op.getSecretRisk(),
                        op.getNavigationPath(),
                        aliases));
            }
            sb.append("\n");
        }

        sb.append("## Process Designer — Phase 5B.2a (Key nodes)\n\n");
        sb.append("The following declarative node types are available in Process Designer. They\n");
        sb.append("delegate to tested crypto facades; secret parameters are transient and are\n");
        sb.append("never persisted in `.cfprocess.json`.\n\n");
        sb.append("| Family | Node types |\n");
        sb.append("|---|---|\n");
        sb.append("| Key checks and XOR sharing | `KCV`, `KEY_SPLIT_XOR`, `KEY_COMBINE_XOR`, `PARITY_ADJUST`, `PARITY_CHECK` |\n");
        sb.append("| Key derivation | `KDF_HKDF`, `KDF_SP800_108`, `KDF_X963`, `KDF_SCRYPT`, `KDF_ARGON2` |\n");
        sb.append("| AES key wrap | `AES_KEYWRAP_3394`, `AES_UNWRAP_3394`, `AES_KEYWRAP_5649`, `AES_UNWRAP_5649` |\n");
        sb.append("| TR-31 and ICSF | `TR31_WRAP`, `TR31_UNWRAP`, `TR31_PARSE_HEADER`, `ICSF_TOKEN_PARSE` |\n");
        sb.append("| Atalla AKB | `ATALLA_AKB_WRAP`, `ATALLA_AKB_UNWRAP`, `ATALLA_AKB_PARSE_HEADER` |\n");
        sb.append("| SafeNet KM | `SAFENET_KM_ENCRYPT`, `SAFENET_KM_DECRYPT` |\n");
        sb.append("| Futurex MFK | `FUTUREX_MFK_ENCRYPT`, `FUTUREX_MFK_DECRYPT` |\n");
        sb.append("| Asymmetric material | `KEYPAIR_GENERATE`, `RSA_KEYPAIR_GENERATE` (compatibility alias), `KEY_MATERIAL_INSPECT` |\n\n");
        sb.append("`ICSF_TOKEN_PARSE` is read-only. The current Process Designer transports XOR\n");
        sb.append("shares as one lossless HEX bundle (`share:share:share`) because the 5B SPI\n");
        sb.append("exposes one `FlowValue` output per node; `KEY_COMBINE_XOR` and `COMPONENT_SELECT` consume that bundle.\n");
        sb.append("\n## Process Designer — Phase 5B.2b (Payment nodes)\n\n");
        sb.append("Payment nodes delegate to the existing payment, DUKPT, EMV and TLV facades.\n");
        sb.append("Sensitive payment material is transient and never persisted in `.cfprocess.json`.\n\n");
        sb.append("| Family | Node types |\n|---|---|\n");
        sb.append("| PIN blocks | `PIN_BLOCK_ENCODE`, `PIN_BLOCK_DECODE`, `PIN_BLOCK_TRANSLATE` |\n");
        sb.append("| CVV/PVV | `CVV_GENERATE`, `CVV_VERIFY`, `DCVV_GENERATE`, `DCVV_VERIFY`, `PVV_GENERATE`, `PVV_VERIFY`, `IBM3624_OFFSET` |\n");
        sb.append("| DUKPT | `DUKPT_TDES_DERIVE`, `DUKPT_AES_DERIVE`, `DUKPT_PIN_CRYPT` |\n");
        sb.append("| EMV | `EMV_ICC_MASTER_KEY`, `EMV_SESSION_KEY`, `EMV_ARQC_GENERATE`, `EMV_ARQC_VERIFY`, `EMV_ARPC`, `EMV_TLV_PARSE` |\n");
        sb.append("| EMV secure messaging | `EMV_SM_CARD_KEY`, `EMV_SM_SESSION_KEY`, `EMV_SM_PIN`, `EMV_SM_MAC` |\n");
        sb.append("| Visa HCE | `VISA_HCE_LUK`, `VISA_HCE_MSD`, `VISA_HCE_QVSDC` |\n");
        sb.append("| Mastercard data storage | `MC_DS_PARTIAL_KEY`, `MC_DS_DIGEST`, `MC_DS_SUMMARY` |\n");
        sb.append("| Track 2 | `TRACK2_ENCODE`, `TRACK2_PARSE` |\n");
        sb.append("| EMV offline data authentication | `EMV_ODA_STATIC_DATA`, `EMV_ODA_RECOVER_ISSUER_KEY`, `EMV_ODA_RECOVER_ICC_KEY`, `EMV_ODA_VERIFY_SDA`, `EMV_ODA_VERIFY_DDA`, `EMV_ODA_VERIFY_CDA`, `EMV_ODA_SIGN_SSAD`, `EMV_ODA_SIGN_SDAD` |\n");
        sb.append("| Thales variant LMK | `THALES_LMK_ENCRYPT`, `THALES_LMK_DECRYPT`, `THALES_LMK_DESCRIBE`, `THALES_LMK_LOOKUP`, `THALES_KCV` |\n");
        sb.append("| Thales Key Block | `THALES_KEY_BLOCK_PARSE`, `THALES_KEY_BLOCK_HEADER` |\n");
        sb.append("| payShield host frames | `HSM_HOST_COMPOSE`, `HSM_HOST_PARSE_COMMAND`, `HSM_HOST_PARSE_RESPONSE` |\n");
        sb.append("| ISO 8583 | `ISO8583_PARSE`, `ISO8583_BUILD` |\n\n");
        sb.append("`THALES_LMK_ENCRYPT` emits the cryptogram without its scheme tag, because a `HEX`\n");
        sb.append("`FlowValue` cannot carry the leading letter. `THALES_LMK_DESCRIBE` prints the tagged\n");
        sb.append("form a payShield would show, along with both variants and the byte each one lands on.\n\n");
        sb.append("The Key Block nodes read and build the clear parts only. Chapter 8 of the payShield\n");
        sb.append("manual gives the encryption and MAC algorithms but never says how their keys come\n");
        sb.append("from the LMK, so nothing here decrypts key data.\n\n");
        sb.append("The two certificate-signing operations of EMV Book 2 produce three data objects each\n");
        sb.append("(the certificate, the public key remainder and the exponent), and a node emits one\n");
        sb.append("`FlowValue`, so they live in the EMV module's bench rather than here. Everything that\n");
        sb.append("yields a single value — the static data, the two signatures, and every verification\n");
        sb.append("report — is a node.\n\n");
        sb.append("ISO 8583 nodes are profile-driven laboratory tooling for the documented ISO 8583:1987 and :1993 field dictionaries. ");
        sb.append("PAN, track data, PIN blocks and whole messages are transient and never persisted in `.cfprocess.json`.\n\n");
        sb.append("`KEY_SPLIT_XOR` emits `HEX_COMPONENTS`, limited to equal-length components and at most five;\n");
        sb.append("only `KEY_COMBINE_XOR.components` and `COMPONENT_SELECT.components` accept it.\n");
        sb.append("\n## Process Designer — Phase 5B.3\n\n");
        sb.append("| Family | Node types |\n|---|---|\n");
        sb.append("| JOSE | `JWS_SIGN`, `JWS_VERIFY`, `JWS_DETACHED_SIGN`, `JWS_DETACHED_VERIFY`, `JWE_ENCRYPT`, `JWE_DECRYPT`, `JWT_INSPECT` |\n");
        sb.append("| COSE | `COSE_SIGN1`, `COSE_VERIFY1`, `COSE_MAC0`, `COSE_VERIFY_MAC0`, `COSE_ENCRYPT0`, `COSE_DECRYPT0` |\n");
        sb.append("| CMS, XML and PDF | `CMS_SIGN`, `CMS_VERIFY`, `CMS_ENVELOPE`, `CMS_DEVELOPE`, `CADES_BES_SIGN`, `XMLDSIG_SIGN`, `XMLDSIG_VERIFY`, `PADES_SIGN`, `PADES_VERIFY` |\n");
        sb.append("| OpenPGP | `OPENPGP_ENCRYPT`, `OPENPGP_DECRYPT`, `OPENPGP_SIGN`, `OPENPGP_VERIFY` |\n");
        sb.append("| PQC | `PQC_KEYPAIR_GENERATE`, `PQC_SIGN`, `PQC_VERIFY`, `PQC_KEM_ENCAPSULATE`, `PQC_KEM_DECAPSULATE` |\n");
        sb.append("| X.509 | `CERT_PARSE`, `CERT_SELF_SIGNED_GENERATE`, `CERT_VALIDATE` |\n\n");
        sb.append("These nodes are local-only. Timestamped CAdES and PAdES T/LT/LTA remain excluded until a local timestamp-token input exists.\n");
        sb.append("\n## Process Designer — Wallet / eIDAS\n\n");
        sb.append("Nodes for the European Digital Identity Wallet's credential formats. They\n");
        sb.append("delegate to the `SdJwtOperations`, `StatusListOperations` and `CborInspector`\n");
        sb.append("facades. Private key material (`key`, `holderKey`) is a secret parameter and is\n");
        sb.append("never persisted in `.cfprocess.json`; the verification side takes public keys\n");
        sb.append("under distinct names (`issuerPublicKey`, `holderPublicKey`), so no parameter\n");
        sb.append("name means a private key in one node and a public key in another.\n\n");
        sb.append("| Family | Node types |\n|---|---|\n");
        sb.append("| SD-JWT (RFC 9901) and SD-JWT VC | `SDJWT_ISSUE`, `SDJWT_ISSUE_VC`, `SDJWT_PRESENT`, `SDJWT_VERIFY`, `SDJWT_INSPECT` |\n");
        sb.append("| Token Status List | `STATUS_LIST_RESOLVE`, `STATUS_LIST_DESCRIBE` |\n");
        sb.append("| CBOR (RFC 8949) | `CBOR_INSPECT`, `CBOR_TO_JSON`, `CBOR_FROM_JSON` |\n");
        sb.append("| eIDAS certificate profiles | `EIDAS_CERT_INSPECT` |\n");
        sb.append("| Trusted Lists (TS 119 612) | `TRUSTED_LIST_INSPECT`, `TRUSTED_LIST_VERIFY`, `TRUSTED_LIST_FIND_CERT` |\n");
        sb.append("| Trusted Entity Lists JSON (TS 119 602) | `TRUSTED_ENTITY_LIST_JSON_INSPECT` |\n");
        sb.append("| mdoc / mDL (ISO/IEC 18013-5) | `MDOC_ISSUE`, `MDOC_VERIFY`, `MDOC_INSPECT` |\n");
        sb.append("| SCA with the wallet (TS12) and OpenID4VP | `SCA_TRANSACTION_DATA`, `SCA_VERIFY`, `OID4VP_INSPECT` |\n");
        sb.append("| AdES validation (EN 319 102-1, report per TS 119 102-2) | `ADES_VALIDATE` |\n\n");
        sb.append("These nodes are local-only: they manipulate artefacts supplied as text and never\n");
        sb.append("fetch an issuer's metadata, a JWKS or a status list over the network.\n");
        sb.append("`SDJWT_PRESENT` selects claims by name rather than by digest, because a node is\n");
        sb.append("configured once and a claim's digest changes on every issuance — its salt is\n");
        sb.append("fresh each time.\n");
        return sb.toString();
    }
}
