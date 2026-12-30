# CryptoCarver Operations Catalog

This document is generated automatically from `OperationRegistry`. Do not edit manually.

## ASN1

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 📖 | Decode ASN.1 | `op_asn1_dec` | STABLE | LOW | `Decode ASN.1` | - |
| 🖋 | Encode ASN.1 | `op_asn1_enc` | STABLE | LOW | `Encode ASN.1` | - |

## Authentication

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| ✒ | Digital Signatures | `op_auth_sig` | STABLE | HIGH | `Digital Signatures` | RSA, ECDSA |
| 🛡 | Message Authentication Codes | `op_auth_mac` | STABLE | HIGH | `Message Authentication Codes` | HMAC, CMAC, MAC |

## COSE

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 📦 | COSE_Encrypt0 | `op_cose_encrypt0` | EXPERIMENTAL | HIGH | `COSE Encrypt0` | CBOR, RFC 9052, AES-GCM |
| 📦 | COSE_Mac0 | `op_cose_mac0` | EXPERIMENTAL | HIGH | `COSE MAC0` | CBOR, RFC 9052, HMAC |
| 📦 | COSE_Sign1 | `op_cose_sign1` | EXPERIMENTAL | HIGH | `COSE Sign1` | CBOR, RFC 9052 |

## Certificates

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 📦 | ASiC-S Containers | `op_asic_s` | EXPERIMENTAL | HIGH | `ASiC-S Containers` | ASiC, ASiC-S, CAdES |
| 🕵️ | CMS Inspector | `op_cms_inspector` | STABLE | LOW | `CMS Inspector` | PKCS7, CMS, SignedData, EnvelopedData |
| 🗃 | CMS/PKCS#7 Operations | `op_cert_cms` | STABLE | HIGH | `CMS/PKCS#7 Operations` | PKCS7, CMS |
| ⛔ | CRL Management | `op_cert_crl` | STABLE | HIGH | `CRL Management` | CRL, Revocation |
| 🔗 | Certificate Chain | `op_cert_chain` | STABLE | LOW | `Certificate Chain` | - |
| ⚖ | Compare Certificates | `op_cert_compare` | STABLE | LOW | `Compare Certificates` | - |
| 📜 | Generate Certificate | `op_cert_gen` | STABLE | HIGH | `Generate Certificate` | - |
| 🖋 | Issue Certificate from CSR | `op_cert_issue` | STABLE | HIGH | `Issue Certificate from CSR` | CSR |
| 📄 | PAdES PDF Signatures | `op_pades` | EXPERIMENTAL | HIGH | `PAdES PDF Signatures` | PDF, PAdES |
| 📖 | Parse Certificate | `op_cert_parse` | STABLE | LOW | `Parse Certificate` | - |
| ✅ | Validate Certificate | `op_cert_val` | STABLE | LOW | `Validate Certificate` | - |

## Cipher

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 🔑 | Asymmetric Ciphers | `op_asym_ciphers` | STABLE | HIGH | `Asymmetric Ciphers` | RSA |
| 📄 | File Cipher (Streaming) | `op_sym_file` | EXPERIMENTAL | HIGH | `File Cipher (Streaming)` | - |
| 🔢 | Format-Preserving Encryption | `op_fpe` | EXPERIMENTAL | HIGH | `Format-Preserving Encryption` | FF1, FF3-1, FPE |
| 🔐 | OpenPGP (GPG Compatible) | `op_openpgp` | EXPERIMENTAL | HIGH | `OpenPGP (GPG Compatible)` | GPG, PGP |
| 🔒 | Symmetric Ciphers | `op_sym_ciphers` | STABLE | HIGH | `Symmetric Ciphers` | AES, DES, 3DES |

## Generic

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| ⚙ | Batch Runner | `op_gen_batch` | STABLE | LOW | `Batch Runner` | - |
| 🔢 | Check Digits | `op_gen_check_digits` | STABLE | NONE | `Check Digits` | Luhn |
| 📋 | Clipboard Shelf | `op_gen_clipboard` | STABLE | LOW | `Clipboard Shelf` | Clipboard, Copy history, Shelf |
| ↔️ | Compressed Hex (2-row) | `op_gen_compressed_hex` | STABLE | NONE | `Compressed Hex (2-row)` | Host hex, Interleaved hex, Two-row hex |
| 🔎 | Crypto Envelope Inspector | `op_gen_envelope_inspector` | STABLE | LOW | `Crypto Envelope Inspector` | Envelope, CMS, JWE, crypto-agility |
| 📁 | File Conversion | `op_gen_file` | STABLE | NONE | `File Conversion` | - |
| 🧩 | Hashing | `op_gen_hash` | STABLE | NONE | `Hashing` | SHA, MD5 |
| 🛠 | Key & Certificate Format Workbench | `op_keys_format_workbench` | STABLE | HIGH | `Key & Certificate Format Workbench` | PEM, DER, JWK, PKCS12 |
| 🔄 | Manual Conversion | `op_gen_manual` | STABLE | NONE | `Manual Conversion` | Hex, Base64, EBCDIC |
| 🧮 | Modular Arithmetic | `op_gen_mod` | STABLE | NONE | `Modular Arithmetic` | - |
| 🧩 | Process Designer | `op_gen_process_designer` | EXPERIMENTAL | LOW | `Process Designer` | workflow, canvas, pipeline, drag and drop |
| 🎲 | Random Number Generator | `op_gen_random` | STABLE | NONE | `Random Number Generator` | - |
| 🆔 | UUID Generator | `aux_uuid` | STABLE | NONE | `UUID Generator` | UUID, GUID |

## History

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 📤 | Export History | `op_hist_export` | STABLE | NONE | `Export History` | - |
| 🕒 | Recent Operations | `op_hist_recent` | STABLE | NONE | `Recent Operations` | - |
| 💾 | Saved Sessions | `op_hist_saved` | STABLE | NONE | `Saved Sessions` | - |

## JOSE

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| ⚙ | JWA (Algorithms) | `op_jose_jwa` | STABLE | NONE | `JWA (Algorithms)` | - |
| 🔒 | JWE (Encrypted) | `op_jose_jwe` | STABLE | HIGH | `JWE (Encrypted)` | JWE, JWE Encryption, JWE Decryption |
| 🔑 | JWK (Keys) | `op_jose_jwk` | STABLE | HIGH | `JWK (Keys)` | JWKS |
| 🏷 | JWT (Signed) | `op_jose_jwt` | STABLE | HIGH | `JWT (Signed)` | JWS |
| 🔍 | Token Inspector | `op_jose_insp` | STABLE | LOW | `Token Inspector` | - |

## Keys

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 🎁 | AES Key Wrap | `op_keys_wrap` | STABLE | HIGH | `AES Key Wrap` | RFC 3394 |
| 🏷 | Atalla Key Block (AKB) | `op_keys_atalla_akb` | EXPERIMENTAL | HIGH | `Atalla Key Block (AKB)` | Atalla, AKB, Atalla Key Block |
| ⚖ | Compare Public / Private Key | `op_keys_compare` | STABLE | HIGH | `Compare Public / Private Key` | - |
| 🗝 | DSA Key Generation | `op_keys_dsa` | STABLE | HIGH | `DSA Key Generation` | - |
| 🗝 | ECDSA Key Generation | `op_keys_ecdsa` | STABLE | HIGH | `ECDSA Key Generation` | - |
| 🗝 | EdDSA Key Generation | `op_keys_eddsa` | STABLE | HIGH | `EdDSA Key Generation` | - |
| 🖥 | ICSF / CCA Batch Analysis | `op_keys_icsf_batch` | EXPERIMENTAL | LOW | `ICSF / CCA Batch Analysis` | ICSF, CCA, z/OS, batch, inventory, CKDS audit |
| ⇄ | ICSF / CCA Inventory Comparison | `op_keys_icsf_compare` | EXPERIMENTAL | LOW | `ICSF / CCA Inventory Comparison` | ICSF, CCA, inventory, diff, migration, compare, snapshot, before after |
| 🖥 | ICSF / CCA Key Export / Import | `op_keys_icsf_keywrap` | EXPERIMENTAL | HIGH | `ICSF / CCA Key Export / Import` | ICSF, CCA, z/OS, CSNBKEX, CSNBKIM, key export, key import, EXPORTER, IMPORTER, KEK |
| 🖥 | ICSF / CCA Key Token Analyzer | `op_keys_icsf_token` | EXPERIMENTAL | LOW | `ICSF / CCA Key Token Analyzer` | ICSF, CCA, z/OS, key token, CKDS, Control Vector |
| 🧬 | Key Derivation (KDF) | `op_keys_kdf` | STABLE | HIGH | `Key Derivation (KDF)` | HKDF, PBKDF2 |
| 🔑 | Key Generation | `op_keys_gen` | STABLE | HIGH | `Key Generation` | - |
| 🎛 | Key Lab | `op_keys_lab` | STABLE | HIGH | `Key Lab` | - |
| 🔎 | Key Material Inspector | `op_keys_material` | STABLE | LOW | `Key Material Inspector` | - |
| ✂ | Key Sharing (XOR Split/Combine) | `op_keys_share` | STABLE | HIGH | `Key Sharing (XOR Split/Combine)` | - |
| 🗄 | KeyStore Inspector | `op_keys_store` | STABLE | LOW | `KeyStore Inspector` | JKS, PKCS12 |
| 🔐 | PKCS#11 Token | `op_keys_pkcs11` | EXPERIMENTAL | HIGH | `PKCS#11 Token` | HSM, SunPKCS11, SoftHSM |
| 🔁 | RSA Key Exchange | `op_keys_kex_rsa` | STABLE | HIGH | `RSA Key Exchange` | RSA-OAEP, Key Transport, TR-34 |
| 🗝 | RSA Key Generation | `op_keys_rsa` | STABLE | HIGH | `RSA Key Generation` | - |
| 📦 | TR-31 Key Blocks | `op_keys_tr31` | STABLE | HIGH | `TR-31 Key Blocks` | TR-31, TR31 |
| 🔀 | TR-34 Key Distribution | `op_keys_tr34` | EXPERIMENTAL | HIGH | `TR-34 Key Distribution` | TR-34, Remote Key Loading, KDH, KRD |
| ✅ | Validation & KCV | `op_keys_val` | STABLE | HIGH | `Validation & KCV` | - |

## Payments

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 💳 | CVV Operations | `op_pay_cvv` | STABLE | HIGH | `CVV Operations` | CVV, CVC |
| 💳 | Clear PIN Blocks | `op_pay_clear_pin` | STABLE | HIGH | `Clear PIN Blocks` | - |
| 🔑 | DUKPT TDES / AES | `op_pay_dukpt` | STABLE | HIGH | `DUKPT TDES / AES` | DUKPT |
| 💳 | EMV Offline Data Authentication | `op_pay_emv_oda` | EXPERIMENTAL | HIGH | `EMV Offline Data Authentication` | ODA, SDA, DDA, CDA, SSAD, SDAD, issuer public key, ICC public key |
| 💳 | EMV Operations | `op_pay_emv_ops` | STABLE | HIGH | `EMV Operations` | - |
| 🔍 | EMV TLV Inspector | `op_pay_emv_tlv` | STABLE | LOW | `EMV TLV Inspector` | EMV |
| 🔒 | Encrypted PIN Blocks | `op_pay_enc_pin` | STABLE | HIGH | `Encrypted PIN Blocks` | - |
| 📨 | ISO 8583 Message Inspector | `op_pay_iso8583` | EXPERIMENTAL | HIGH | `ISO 8583 Message Inspector` | ISO8583, ISO 8583, ISO 8583 parser |
| 🔢 | PIN Generation | `op_pay_pin_gen` | STABLE | HIGH | `PIN Generation` | - |
| ⚿ | PIN Utilities (Offset & PVV) | `op_pay_pin_utils` | STABLE | HIGH | `PIN Utilities (Offset & PVV)` | PVV, Offset |
| 💳 | Thales Key Block | `op_pay_thales_key_block` | EXPERIMENTAL | LOW | `Thales Key Block` | Thales Key Block, key scheme S, key usage, optional header block |
| 💳 | Thales Variant LMK | `op_pay_thales_lmk` | EXPERIMENTAL | HIGH | `Thales Variant LMK` | Thales, payShield, LMK, variant, key type code, key scheme |
| 🖥 | payShield Host Command Bank | `op_pay_payshield_host_bank` | EXPERIMENTAL | HIGH | `payShield Host Command Bank` | HSM host frame, payShield command analyzer, Thales host protocol |

## Post-Quantum

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| ⚛ | KEM Educational Demo | `op_pqc_kem` | EXPERIMENTAL | HIGH | `KEM Educational Demo` | KEM, Encapsulation |
| ⏱ | PQC Benchmark | `op_pqc_bench` | EXPERIMENTAL | LOW | `PQC Benchmark` | benchmark, performance, speed, ML-KEM, ML-DSA, SLH-DSA |
| 🔮 | PQC Key Generation | `op_pqc_gen` | EXPERIMENTAL | HIGH | `PQC Key Generation` | ML-KEM, Kyber, ML-DSA, Dilithium |
| ✒ | PQC Sign/Verify | `op_pqc_sign` | EXPERIMENTAL | HIGH | `PQC Sign/Verify` | SLH-DSA, SPHINCS+ |

## Wallet

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 🪪 | AdES Validation | `op_wallet_ades` | EXPERIMENTAL | LOW | `AdES Validation` | AdES, TS 119 102-2, EN 319 102-1, validation report, baseline level |
| 🪪 | CBOR Inspector | `op_wallet_cbor` | EXPERIMENTAL | NONE | `CBOR Inspector` | CBOR, RFC 8949, diagnostic notation, tag 24 |
| 🪪 | SCA / OpenID4VP | `op_wallet_sca` | EXPERIMENTAL | HIGH | `SCA / OpenID4VP` | SCA, PSD2, TS12, dynamic linking, OpenID4VP, transaction data |
| 🪪 | SD-JWT VC | `op_wallet_sdjwt` | EXPERIMENTAL | HIGH | `SD-JWT VC` | SD-JWT, selective disclosure, EUDI, wallet, PID, key binding |
| 🪪 | Status List | `op_wallet_status_list` | EXPERIMENTAL | LOW | `Status List` | status list, revocation, EUDI, wallet |
| 🪪 | Trusted Entity List JSON | `op_wallet_trusted_entity_list_json` | EXPERIMENTAL | LOW | `Trusted Entity List JSON` | trusted entity list, LoTE, TS 119 602, JSON, eIDAS |
| 🪪 | Trusted List | `op_wallet_trusted_list` | EXPERIMENTAL | LOW | `Trusted List` | trusted list, LOTL, TSL, TS 119 612, eIDAS |
| 🪪 | eIDAS Certificate Profiles | `op_wallet_eidas_cert` | EXPERIMENTAL | LOW | `eIDAS Certificate Profiles` | qcStatements, QWAC, QSealC, PSD2, TS 119 412-6, TS 119 411-8 |
| 🪪 | mdoc / mDL | `op_wallet_mdoc` | EXPERIMENTAL | HIGH | `mdoc / mDL` | mdoc, mDL, 18013-5, MSO, EUDI, wallet |

## XML Security

| Icon | Title | ID | Status | Risk | Navigation Path | Aliases |
|------|-------|----|--------|------|-----------------|---------|
| 👤 | Add UsernameToken (WSS) | `op_wss_username_add` | EXPERIMENTAL | HIGH | `Add UsernameToken (WSS)` | WSS, SOAP, UsernameToken |
| 🔓 | Decrypt SOAP Body (WSS) | `op_wss_decrypt` | EXPERIMENTAL | HIGH | `Decrypt SOAP Body (WSS)` | WSS, SOAP, XML Encryption |
| 🔒 | Encrypt SOAP Body (WSS) | `op_wss_encrypt` | EXPERIMENTAL | LOW | `Encrypt SOAP Body (WSS)` | WSS, SOAP, XML Encryption |
| 🔍 | Inspect Signed XML | `op_xml_inspect` | STABLE | LOW | `Inspect Signed XML` | - |
| ⏱ | RFC 3161 Timestamp | `op_xml_tsa` | STABLE | LOW | `RFC 3161 Timestamp` | RFC 3161 |
| 🔐 | Sign SOAP (WSS) | `op_wss_sign` | EXPERIMENTAL | HIGH | `Sign SOAP (WSS)` | WSS, SOAP |
| 📝 | Sign XML (XAdES) | `op_xml_sign` | STABLE | HIGH | `Sign XML (XAdES)` | XAdES |
| ✅ | Verify SOAP (WSS) | `op_wss_verify` | EXPERIMENTAL | LOW | `Verify SOAP (WSS)` | WSS, SOAP |
| 🔎 | Verify UsernameToken (WSS) | `op_wss_username_verify` | EXPERIMENTAL | HIGH | `Verify UsernameToken (WSS)` | WSS, SOAP, UsernameToken |
| ✅ | Verify XML (XAdES) | `op_xml_verify` | STABLE | LOW | `Verify XML (XAdES)` | - |

## Process Designer — Phase 5B.2a (Key nodes)

The following declarative node types are available in Process Designer. They
delegate to tested crypto facades; secret parameters are transient and are
never persisted in `.cfprocess.json`.

| Family | Node types |
|---|---|
| Key checks and XOR sharing | `KCV`, `KEY_SPLIT_XOR`, `KEY_COMBINE_XOR`, `PARITY_ADJUST`, `PARITY_CHECK` |
| Key derivation | `KDF_HKDF`, `KDF_SP800_108`, `KDF_X963`, `KDF_SCRYPT`, `KDF_ARGON2` |
| AES key wrap | `AES_KEYWRAP_3394`, `AES_UNWRAP_3394`, `AES_KEYWRAP_5649`, `AES_UNWRAP_5649` |
| TR-31 and ICSF | `TR31_WRAP`, `TR31_UNWRAP`, `TR31_PARSE_HEADER`, `ICSF_TOKEN_PARSE` |
| Atalla AKB | `ATALLA_AKB_WRAP`, `ATALLA_AKB_UNWRAP`, `ATALLA_AKB_PARSE_HEADER` |
| SafeNet KM | `SAFENET_KM_ENCRYPT`, `SAFENET_KM_DECRYPT` |
| Futurex MFK | `FUTUREX_MFK_ENCRYPT`, `FUTUREX_MFK_DECRYPT` |
| Asymmetric material | `KEYPAIR_GENERATE`, `RSA_KEYPAIR_GENERATE` (compatibility alias), `KEY_MATERIAL_INSPECT` |

`ICSF_TOKEN_PARSE` is read-only. The current Process Designer transports XOR
shares as one lossless HEX bundle (`share:share:share`) because the 5B SPI
exposes one `FlowValue` output per node; `KEY_COMBINE_XOR` and `COMPONENT_SELECT` consume that bundle.

## Process Designer — Phase 5B.2b (Payment nodes)

Payment nodes delegate to the existing payment, DUKPT, EMV and TLV facades.
Sensitive payment material is transient and never persisted in `.cfprocess.json`.

| Family | Node types |
|---|---|
| PIN blocks | `PIN_BLOCK_ENCODE`, `PIN_BLOCK_DECODE`, `PIN_BLOCK_TRANSLATE` |
| CVV/PVV | `CVV_GENERATE`, `CVV_VERIFY`, `DCVV_GENERATE`, `DCVV_VERIFY`, `PVV_GENERATE`, `PVV_VERIFY`, `IBM3624_OFFSET` |
| DUKPT | `DUKPT_TDES_DERIVE`, `DUKPT_AES_DERIVE`, `DUKPT_PIN_CRYPT` |
| EMV | `EMV_ICC_MASTER_KEY`, `EMV_SESSION_KEY`, `EMV_ARQC_GENERATE`, `EMV_ARQC_VERIFY`, `EMV_ARPC`, `EMV_TLV_PARSE` |
| EMV secure messaging | `EMV_SM_CARD_KEY`, `EMV_SM_SESSION_KEY`, `EMV_SM_PIN`, `EMV_SM_MAC` |
| Visa HCE | `VISA_HCE_LUK`, `VISA_HCE_MSD`, `VISA_HCE_QVSDC` |
| Mastercard data storage | `MC_DS_PARTIAL_KEY`, `MC_DS_DIGEST`, `MC_DS_SUMMARY` |
| Track 2 | `TRACK2_ENCODE`, `TRACK2_PARSE` |
| EMV offline data authentication | `EMV_ODA_STATIC_DATA`, `EMV_ODA_RECOVER_ISSUER_KEY`, `EMV_ODA_RECOVER_ICC_KEY`, `EMV_ODA_VERIFY_SDA`, `EMV_ODA_VERIFY_DDA`, `EMV_ODA_VERIFY_CDA`, `EMV_ODA_SIGN_SSAD`, `EMV_ODA_SIGN_SDAD` |
| Thales variant LMK | `THALES_LMK_ENCRYPT`, `THALES_LMK_DECRYPT`, `THALES_LMK_DESCRIBE`, `THALES_LMK_LOOKUP`, `THALES_KCV` |
| Thales Key Block | `THALES_KEY_BLOCK_PARSE`, `THALES_KEY_BLOCK_HEADER` |
| payShield host frames | `HSM_HOST_COMPOSE`, `HSM_HOST_PARSE_COMMAND`, `HSM_HOST_PARSE_RESPONSE` |
| ISO 8583 | `ISO8583_PARSE`, `ISO8583_BUILD` |

`THALES_LMK_ENCRYPT` emits the cryptogram without its scheme tag, because a `HEX`
`FlowValue` cannot carry the leading letter. `THALES_LMK_DESCRIBE` prints the tagged
form a payShield would show, along with both variants and the byte each one lands on.

The Key Block nodes read and build the clear parts only. Chapter 8 of the payShield
manual gives the encryption and MAC algorithms but never says how their keys come
from the LMK, so nothing here decrypts key data.

The two certificate-signing operations of EMV Book 2 produce three data objects each
(the certificate, the public key remainder and the exponent), and a node emits one
`FlowValue`, so they live in the EMV module's bench rather than here. Everything that
yields a single value — the static data, the two signatures, and every verification
report — is a node.

ISO 8583 nodes are profile-driven laboratory tooling for the documented ISO 8583:1987 and :1993 field dictionaries. PAN, track data, PIN blocks and whole messages are transient and never persisted in `.cfprocess.json`.

`KEY_SPLIT_XOR` emits `HEX_COMPONENTS`, limited to equal-length components and at most five;
only `KEY_COMBINE_XOR.components` and `COMPONENT_SELECT.components` accept it.

## Process Designer — Phase 5B.3

| Family | Node types |
|---|---|
| JOSE | `JWS_SIGN`, `JWS_VERIFY`, `JWS_DETACHED_SIGN`, `JWS_DETACHED_VERIFY`, `JWE_ENCRYPT`, `JWE_DECRYPT`, `JWT_INSPECT` |
| COSE | `COSE_SIGN1`, `COSE_VERIFY1`, `COSE_MAC0`, `COSE_VERIFY_MAC0`, `COSE_ENCRYPT0`, `COSE_DECRYPT0` |
| CMS, XML and PDF | `CMS_SIGN`, `CMS_VERIFY`, `CMS_ENVELOPE`, `CMS_DEVELOPE`, `CADES_BES_SIGN`, `XMLDSIG_SIGN`, `XMLDSIG_VERIFY`, `PADES_SIGN`, `PADES_VERIFY` |
| OpenPGP | `OPENPGP_ENCRYPT`, `OPENPGP_DECRYPT`, `OPENPGP_SIGN`, `OPENPGP_VERIFY` |
| PQC | `PQC_KEYPAIR_GENERATE`, `PQC_SIGN`, `PQC_VERIFY`, `PQC_KEM_ENCAPSULATE`, `PQC_KEM_DECAPSULATE` |
| X.509 | `CERT_PARSE`, `CERT_SELF_SIGNED_GENERATE`, `CERT_VALIDATE` |

These nodes are local-only. Timestamped CAdES and PAdES T/LT/LTA remain excluded until a local timestamp-token input exists.

## Process Designer — Wallet / eIDAS

Nodes for the European Digital Identity Wallet's credential formats. They
delegate to the `SdJwtOperations`, `StatusListOperations` and `CborInspector`
facades. Private key material (`key`, `holderKey`) is a secret parameter and is
never persisted in `.cfprocess.json`; the verification side takes public keys
under distinct names (`issuerPublicKey`, `holderPublicKey`), so no parameter
name means a private key in one node and a public key in another.

| Family | Node types |
|---|---|
| SD-JWT (RFC 9901) and SD-JWT VC | `SDJWT_ISSUE`, `SDJWT_ISSUE_VC`, `SDJWT_PRESENT`, `SDJWT_VERIFY`, `SDJWT_INSPECT` |
| Token Status List | `STATUS_LIST_RESOLVE`, `STATUS_LIST_DESCRIBE` |
| CBOR (RFC 8949) | `CBOR_INSPECT`, `CBOR_TO_JSON`, `CBOR_FROM_JSON` |
| eIDAS certificate profiles | `EIDAS_CERT_INSPECT` |
| Trusted Lists (TS 119 612) | `TRUSTED_LIST_INSPECT`, `TRUSTED_LIST_VERIFY`, `TRUSTED_LIST_FIND_CERT` |
| Trusted Entity Lists JSON (TS 119 602) | `TRUSTED_ENTITY_LIST_JSON_INSPECT` |
| mdoc / mDL (ISO/IEC 18013-5) | `MDOC_ISSUE`, `MDOC_VERIFY`, `MDOC_INSPECT` |
| SCA with the wallet (TS12) and OpenID4VP | `SCA_TRANSACTION_DATA`, `SCA_VERIFY`, `OID4VP_INSPECT` |
| AdES validation (EN 319 102-1, report per TS 119 102-2) | `ADES_VALIDATE` |

These nodes are local-only: they manipulate artefacts supplied as text and never
fetch an issuer's metadata, a JWKS or a status list over the network.
`SDJWT_PRESENT` selects claims by name rather than by digest, because a node is
configured once and a claim's digest changes on every issuance — its salt is
fresh each time.
